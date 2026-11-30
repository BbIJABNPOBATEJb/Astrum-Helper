package net.astrum.helper.mc;

import net.astrum.helper.Helper;
import net.astrum.helper.core.diag.Kind;
import net.astrum.helper.core.diag.PackState;
import net.astrum.helper.core.diag.Problem;
import net.astrum.helper.core.kb.Kb;
import net.astrum.helper.core.log.LogCapture;
import net.astrum.helper.core.log.Stacks;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** Следит за серверным ресурспаком: предложен, качается, включён, сломался, перекрыт. */
public final class PackWatch {

    private static PackState state = new PackState();
    private static UUID main;
    private static Throwable lastError;
    private static long failedAt;
    private static PackState.Status failed;
    private static long checkAt;
    private static boolean slowTold;
    private static boolean overriddenTold;
    private static boolean removedTold;
    private static boolean failTold;

    private PackWatch() {
    }

    public static PackState state() {
        return state;
    }

    static void newConnection() {
        state = new PackState();
        main = null;
        failedAt = 0;
        lastError = null;
        slowTold = overriddenTold = removedTold = failTold = false;
    }

    public static void init() {
        LogCapture.listen(e -> {
            String m = e.message();
            if (m.startsWith("Caught error loading resourcepacks") || m.startsWith("Failed to download ") || m.startsWith("Failed to open pack")
                    || m.startsWith("Invalid pack metadata") || m.startsWith("HTTP response error")) {
                state.reloadError = m.startsWith("Caught") && e.thrown() != null ? Stacks.brief(e.thrown())
                        : m + (e.thrown() == null ? "" : " — " + Stacks.brief(e.thrown()));
                if (e.thrown() != null) lastError = e.thrown();
                state.note("ошибка: " + (state.reloadError.length() > 200 ? state.reloadError.substring(0, 200) : state.reloadError));
            }
        });
    }

    /** Сервер прислал пак. Проверочные паки (проба модов) отличаем по адресу: они нас не касаются. */
    public static void pushed(UUID id, String url, String hash, boolean required, String serverSetting) {
        if (!ConnectionWatch.onAstrum()) return;
        boolean known = main != null && main.equals(id);
        if (!known && main != null && !looksMain(url)) {
            state.note("прислан дополнительный пак");
            return;
        }
        main = id;
        failedAt = 0;
        failed = null;
        state.attempts++;
        state.status = PackState.Status.OFFERED;
        state.url = url;
        state.hash = hash == null ? "" : hash;
        state.required = required;
        state.serverSetting = serverSetting;
        state.offeredAt = System.currentTimeMillis();
        state.acceptedAt = state.downloadedAt = state.finishedAt = 0;
        state.note("предложен" + (required ? " (обязательный)" : "") + ", настройка: " + serverSetting);
    }

    private static boolean looksMain(String url) {
        String u = url == null ? "" : url.toLowerCase(Locale.ROOT);
        return u.contains("resourcepack") || u.contains("/rp/");
    }

    /** Ответ игры серверу про пак. */
    public static void action(UUID id, String action) {
        if (main == null || !main.equals(id)) return;
        long now = System.currentTimeMillis();
        state.note(action.toLowerCase(Locale.ROOT));
        switch (action) {
            case "ACCEPTED" -> {
                state.status = PackState.Status.ACCEPTED;
                state.acceptedAt = now;
            }
            case "DOWNLOADED" -> {
                state.status = PackState.Status.DOWNLOADED;
                state.downloadedAt = now;
            }
            case "SUCCESSFULLY_LOADED" -> {
                state.status = PackState.Status.APPLIED;
                state.finishedAt = now;
                checkAt = now + 3000;
            }
            case "DECLINED" -> fail(PackState.Status.DECLINED, now);
            case "FAILED_DOWNLOAD" -> fail(PackState.Status.FAILED_DOWNLOAD, now);
            case "INVALID_URL" -> fail(PackState.Status.INVALID_URL, now);
            case "FAILED_RELOAD" -> fail(PackState.Status.FAILED_RELOAD, now);
            case "DISCARDED" -> state.status = PackState.Status.DISCARDED;
            default -> {
            }
        }
    }

    private static void fail(PackState.Status s, long now) {
        state.status = s;
        state.finishedAt = now;
        failed = s;
        // Прокси сразу пробует запасную ссылку: ждём, не пришлёт ли он пак ещё раз.
        failedAt = now;
    }

    public static void popped(UUID id) {
        if (id == null || id.equals(main)) {
            if (state.status == PackState.Status.APPLIED) state.status = PackState.Status.REMOVED;
            state.note("снят сервером");
        }
    }

    public static void tick() {
        if (!ConnectionWatch.onAstrum()) return;
        long now = System.currentTimeMillis();
        if (failedAt > 0 && now - failedAt > (failed == PackState.Status.DECLINED ? 800 : 5000) && !failTold) {
            failTold = true;
            failedAt = 0;
            Helper.onProblem(problem(switch (failed) {
                case DECLINED -> Kind.PACK_DECLINED;
                case INVALID_URL -> Kind.PACK_URL;
                case FAILED_RELOAD -> Kind.PACK_RELOAD;
                default -> Kind.PACK_DOWNLOAD;
            }));
        }
        if (state.status == PackState.Status.ACCEPTED && !slowTold && state.downloadMs() > 45_000) {
            slowTold = true;
            Helper.onProblem(problem(Kind.PACK_SLOW));
        }
        if (state.status == PackState.Status.APPLIED && now > checkAt && Helper.platform().overlayFree()) {
            checkAt = now + 10_000;
            inspect();
            if (!state.selected && !removedTold) {
                removedTold = true;
                Helper.onProblem(problem(Kind.PACK_REMOVED));
            } else if (state.selected && !state.sentinelProblems().isEmpty() && !overriddenTold) {
                overriddenTold = true;
                Helper.onProblem(problem(Kind.PACK_OVERRIDDEN));
            }
        }
    }

    /** Смотрит, включён ли пак и не заменил ли его файлы другой. */
    public static void inspect() {
        List<String> selected = Helper.platform().selectedPacks();
        int at = -1;
        for (int i = 0; i < selected.size(); i++) if (selected.get(i).startsWith("server/")) at = i;
        state.selected = at >= 0;
        state.above = at >= 0 ? new ArrayList<>(selected.subList(at + 1, selected.size())) : List.of();
        List<String> problems = new ArrayList<>();
        List<String> sentinels = Kb.get().sentinels(Helper.platform().minecraftVersion());
        if (at >= 0) {
            for (String id : sentinels) {
                String source = Helper.platform().resourceSource(id);
                if (source == null) problems.add(id + " — нет");
                else if (!source.startsWith("server/")) problems.add(id + " ← " + source);
            }
        }
        state.sentinels(sentinels.size(), problems);
    }

    private static Problem problem(Kind k) {
        Problem p = new Problem(k).host(ConnectionWatch.host(), ConnectionWatch.port()).phase(ConnectionWatch.phase()).error(lastError);
        p.reason("", switch (k) {
            case PACK_DECLINED -> "Ресурспак отклонён";
            case PACK_URL -> "Ссылка на ресурспак не открылась";
            case PACK_RELOAD -> "Ресурспак не включился";
            case PACK_DOWNLOAD -> "Ресурспак не скачался";
            case PACK_SLOW -> "Ресурспак качается дольше 45 секунд";
            case PACK_REMOVED -> "Ресурспак выключился";
            case PACK_OVERRIDDEN -> "Файлы ресурспака заменил другой пак";
            default -> "";
        });
        return p;
    }
}
