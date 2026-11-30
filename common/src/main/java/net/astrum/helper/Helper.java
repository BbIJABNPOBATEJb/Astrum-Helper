package net.astrum.helper;

import com.google.gson.JsonObject;
import net.astrum.helper.compat.Screens;
import net.astrum.helper.config.Settings;
import net.astrum.helper.core.diag.Diagnosis;
import net.astrum.helper.core.diag.Env;
import net.astrum.helper.core.diag.Kind;
import net.astrum.helper.core.diag.Problem;
import net.astrum.helper.core.kb.Facts;
import net.astrum.helper.core.kb.Issue;
import net.astrum.helper.core.kb.Kb;
import net.astrum.helper.core.kb.KbSync;
import net.astrum.helper.core.log.LogCapture;
import net.astrum.helper.core.report.Endpoint;
import net.astrum.helper.core.report.Outbox;
import net.astrum.helper.core.report.Report;
import net.astrum.helper.hud.Metrics;
import net.astrum.helper.mc.ConnectionWatch;
import net.astrum.helper.mc.CrashWatch;
import net.astrum.helper.mc.PackWatch;
import net.astrum.helper.mc.StuckWatch;
import net.astrum.helper.ui.Notice;
import net.astrum.helper.ui.Notices;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Set;
import java.util.HashSet;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/** Точка сборки: настройки, слежение, уведомления, разбор, отчёты. */
public final class Helper {

    public static final String PAGE = "https://github.com/BbIJABNPOBATEJb/Astrum-Helper";

    public static final String ID = "astrumhelper";

    private static Platform platform;
    private static final ScheduledExecutorService BACKGROUND = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "AstrumHelper-фон");
        t.setDaemon(true);
        return t;
    });
    private static final Deque<Runnable> TASKS = new ArrayDeque<>();
    private static final List<Problem> LATER = new ArrayList<>();
    private static final Set<String> SHOWN_ISSUES = new HashSet<>();
    private static Diagnosis last;
    private static boolean started;
    private static long startAt;

    private Helper() {
    }

    public static void init(Platform p) {
        platform = p;
        LogCapture.install();
        Settings.init(p.configDir());
        Endpoint.init();
        KbSync.init(Settings.dir(), () -> onMain(Helper::knownIssues));
        PackWatch.init();
        CrashWatch.init(Settings.dir());
        StuckWatch.init(Settings.dir());
        Outbox.init(Settings.dir());
        // База обновляется вскоре после запуска и дальше раз в полчаса.
        BACKGROUND.schedule(KbSync::refresh, 4, TimeUnit.SECONDS);
        BACKGROUND.scheduleWithFixedDelay(KbSync::refresh, 30, 30, TimeUnit.MINUTES);
        BACKGROUND.scheduleWithFixedDelay(() -> {
            // Отчёты выключены — неотправленные больше не нужны.
            if (Settings.get().reports.mode == Settings.ReportMode.OFF) Outbox.clear();
            else if (Outbox.queued() > 0) Outbox.flush();
        }, 12, 600, TimeUnit.SECONDS);
    }

    public static Platform platform() {
        return platform;
    }

    public static void background(Runnable r) {
        BACKGROUND.execute(() -> {
            try {
                r.run();
            } catch (Throwable t) {
                System.err.println("[AstrumHelper] " + t);
            }
        });
    }

    /** Выполнить в потоке игры на ближайшем тике. */
    public static void onMain(Runnable r) {
        synchronized (TASKS) {
            TASKS.add(r);
        }
    }

    public static void later(Problem p) {
        LATER.add(p);
    }

    /** Каждый тик клиента, в том числе в меню. */
    public static void tick(boolean paused) {
        while (true) {
            Runnable r;
            synchronized (TASKS) {
                r = TASKS.poll();
            }
            if (r == null) break;
            r.run();
        }
        if (!started && platform.screen() != null && platform.overlayFree()) {
            started = true;
            startAt = System.currentTimeMillis();
        }
        if (started && startAt > 0 && System.currentTimeMillis() - startAt > 2500) {
            startAt = 0;
            for (Problem p : LATER) onProblem(p);
            LATER.clear();
            knownIssues();
        }
        if (started) StuckWatch.tick(platform.overlayFree());
        ConnectionWatch.tick(paused);
        PackWatch.tick();
        Metrics.tick();
        Notices.tick();
    }

    public static void onJoinedAstrum() {
        onMain(() -> {
            CrashWatch.onAstrum(true);
            issues(Issue.Notify.JOIN);
        });
    }

    public static void onLeft() {
        onMain(() -> CrashWatch.onAstrum(false));
    }

    private static void knownIssues() {
        if (started && startAt == 0) issues(Issue.Notify.STARTUP);
    }

    /** Предупреждает о том, что точно известно: сломанный мод, плохая версия и т. п. */
    private static void issues(Issue.Notify when) {
        if (!Settings.get().helper.notices || !Settings.get().helper.mods) return;
        Facts f = new Diagnosis(new Problem(Kind.KNOWN), platform.env()).facts();
        f.values.remove("kind");
        for (Issue i : Kb.get().issues()) {
            if (i.notify != when || SHOWN_ISSUES.contains(i.id) || Settings.get().helper.hiddenIssues.contains(i.id) || !i.matches(f)) continue;
            SHOWN_ISSUES.add(i.id);
            Problem p = new Problem(Kind.KNOWN).phase(ConnectionWatch.phase()).reason("", i.title);
            p.issueId = i.id;
            if (ConnectionWatch.onAstrum()) p.host(ConnectionWatch.host(), ConnectionWatch.port());
            Notices.show(new Notice(Kind.Category.MODS, i.title, short_(i.text), "Подробнее", "Больше не напоминать",
                    () -> open(p), () -> {
                Settings.get().helper.hiddenIssues.add(i.id);
                Settings.save();
            }));
        }
    }

    private static String short_(String s) {
        int dot = s.indexOf(". ");
        String r = dot > 0 ? s.substring(0, dot + 1) : s;
        return r.length() > 110 ? r.substring(0, 108) + "…" : r;
    }

    /** Случилась проблема на Astrum: уведомить и, если игрок разрешил, отправить отчёт. */
    public static void onProblem(Problem p) {
        onMain(() -> {
            Settings s = Settings.get();
            Diagnosis d = new Diagnosis(p, platform.env());
            boolean auto = s.reports.mode == Settings.ReportMode.AUTO && p.kind.reportable;
            boolean wanted = switch (p.kind.category) {
                case CONNECTION -> s.helper.connection;
                case PACK -> s.helper.pack;
                case CRASH -> s.helper.crash;
                case LAG -> s.helper.lag;
                case MODS -> s.helper.mods;
                case MANUAL -> true;
            };
            if (s.helper.notices && wanted) {
                Notices.show(new Notice(p.kind.category, title(p), subtitle(p), "Да", "Больше не спрашивать", () -> open(d), () -> {
                    switch (p.kind.category) {
                        case CONNECTION -> s.helper.connection = false;
                        case PACK -> s.helper.pack = false;
                        case CRASH -> s.helper.crash = false;
                        case LAG -> s.helper.lag = false;
                        default -> s.helper.notices = false;
                    }
                    Settings.save();
                }));
            }
            if (auto) {
                d.start();
                d.onDone(() -> report(d, false, null, r -> {
                }));
            }
        });
    }

    private static String title(Problem p) {
        return switch (p.kind.category) {
            case CONNECTION -> switch (p.kind) {
                case RESTART -> "Сервер перезапускается?";
                case BANNED, KICKED -> "Вас отключил сервер?";
                case MOD_BLOCKED -> "Сервер не пустил из-за мода?";
                default -> "Проблема с подключением?";
            };
            case PACK -> p.kind == Kind.PACK_STUCK ? "Игра зависала?" : "Проблема с ресурспаком?";
            case LAG -> "Сервер не отвечает?";
            case CRASH -> "В прошлый раз игра вылетела";
            case MODS -> "Найден проблемный мод";
            case MANUAL -> "Проверить игру?";
        };
    }

    private static String subtitle(Problem p) {
        return switch (p.kind) {
            case DNS -> "Игра не нашла адрес сервера.";
            case CONNECT_TIMEOUT -> "Сервер не ответил вовремя.";
            case CONNECT_REFUSED -> "В подключении отказано.";
            case CONNECT_UNREACHABLE -> "Нет дороги до сервера.";
            case CONNECT_BLOCKED -> "Соединение запрещено на компьютере.";
            case CONNECT_RESET, RESET, CLOSED -> "Соединение оборвалось.";
            case CONNECT_OTHER -> "Подключиться не получилось.";
            case TIMEOUT -> "Связь с сервером пропала.";
            case DECODE -> p.outgoing() != null ? "Игра не смогла отправить пакет." : "Игра не поняла данные сервера.";
            case VERSION -> "Не подходит версия игры.";
            case AUTH -> "Не прошла проверка аккаунта.";
            case MOD_BLOCKED -> "Сервер не принял один из модов.";
            case RESTART -> "Это не у вас — покажу, что делать.";
            case BANNED, KICKED -> "Покажу причину и что делать.";
            case LAG -> "Уже 9 секунд нет данных.";
            case PACK_REQUIRED, PACK_DECLINED -> "Без него не видно HUD и откатов.";
            case PACK_DOWNLOAD -> "Он не скачался.";
            case PACK_URL -> "Ссылка не открылась.";
            case PACK_RELOAD -> "Он не включился.";
            case PACK_REMOVED -> "Он выключился.";
            case PACK_OVERRIDDEN -> "Его перекрыл другой пак.";
            case PACK_SLOW -> "Качается слишком долго.";
            case PACK_STUCK -> p.reason + ".";
            case CRASH -> "Разобраться, почему?";
            case KNOWN, MANUAL -> "";
        };
    }

    public static Diagnosis last() {
        return last;
    }

    public static void open(Problem p) {
        open(new Diagnosis(p, platform.env()));
    }

    public static void open(Diagnosis d) {
        last = d;
        d.start();
        platform.setScreen(Screens.diagnosis(platform.screen(), d));
    }

    /** Полная проверка по кнопке или клавише. */
    public static void openManual() {
        openManual(false);
    }

    /** @param send отправить отчёт сразу, как закончатся проверки: игрок сам нажал «Отправить отчёт» */
    public static void openManual(boolean send) {
        Problem p = new Problem(Kind.MANUAL).phase(ConnectionWatch.phase()).reason("", "Проверка по просьбе игрока");
        if (ConnectionWatch.lastWasAstrum()) p.host(ConnectionWatch.host(), ConnectionWatch.port());
        else p.host(Kb.get().mainHost(), 25565);
        if (ConnectionWatch.onAstrum()) PackWatch.inspect();
        Env env = platform.env();
        Diagnosis d = new Diagnosis(p, env);
        d.sendWhenDone = send;
        open(d);
    }

    public static JsonObject preview(Diagnosis d, String code) {
        return Report.build(d, code, true, null, Settings.get().reports.full);
    }

    /** Отправляет отчёт; настоящая отправка бывает только отсюда. */
    public static void report(Diagnosis d, boolean manual, String note, Consumer<Outbox.Result> done) {
        boolean full = Settings.get().reports.full;
        background(() -> Outbox.send(Report.build(d, Outbox.newCode(), manual, note, full), r -> onMain(() -> done.accept(r))));
    }
}
