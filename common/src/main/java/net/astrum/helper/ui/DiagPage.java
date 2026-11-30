package net.astrum.helper.ui;

import net.astrum.helper.Helper;
import net.astrum.helper.compat.Screens;
import net.astrum.helper.config.Settings;
import net.astrum.helper.core.diag.Check;
import net.astrum.helper.core.diag.Diagnosis;
import net.astrum.helper.core.diag.Finding;
import net.astrum.helper.core.kb.Issue;
import net.astrum.helper.core.report.Outbox;
import net.astrum.helper.render.Canvas;
import net.astrum.helper.render.Colors;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/** Разбор проблемы: слева проверки, справа — что случилось и что сделать, внизу — отчёт. */
public final class DiagPage extends Page {

    private record Area(float x0, float y0, float x1, float y1, Runnable action) {
    }

    private final Diagnosis d;
    private final Runnable close;
    private final List<Area> areas = new ArrayList<>();
    private final Button done;
    private final Button recheck;
    private final Button send;
    private final Button look;
    private final Button settings;
    private float scroll, scrollTarget, contentH, viewY0, viewY1, splitX;
    private String message = "";
    private int messageColor = Theme.TEXT2;
    private Outbox.State sent = Outbox.State.IDLE;
    private String code = "";
    private boolean showMore;
    private String toast = "";
    private float toastTime;
    private float appear;
    private final Check2 fullBox = new Check2("Полная информация (не анонимно)",
            "Добавит ник, UUID, IP, лаунчер, клавиши, файлы модов и запрещённые моды, если они есть. Чат и пароли не уходят никогда.");
    private final Check2 autoBox = new Check2("Отправлять сразу, без вопроса", "При следующих проблемах отчёт уйдёт сам. Отключается здесь же или в настройках.");

    /** Переключатель с подписью. */
    private static final class Check2 {
        final String label;
        final String hint;
        float x0, y0, x1, y1, anim = -1;

        Check2(String label, String hint) {
            this.label = label;
            this.hint = hint;
        }

        float width() {
            return 24 + Theme.width(Theme.ui(label)) * 0.85f;
        }

        boolean render(Canvas c, float x, float y, boolean on, int color, double mx, double my, float dt) {
            x0 = x;
            y0 = y;
            x1 = x + width();
            y1 = y + 12;
            if (anim < 0) anim = on ? 1 : 0;
            anim += ((on ? 1 : 0) - anim) * Math.min(1f, dt * 14f);
            boolean over = Theme.in(mx, my, x0, y0 - 1, x1, y1 + 1);
            Theme.rrect(c, x, y + 1, x + 18, y + 11, 5, Theme.mix(Theme.SWITCH_OFF, color, anim));
            Theme.circle(c, x + 5 + anim * 8, y + 6, 4, 0xFFFFFFFF);
            Theme.scaled(c, Theme.ui(label), x + 23, y + 2.2f, 0.85f, over || on ? Theme.TEXT : 0xFFC7C7CC);
            return over;
        }

        boolean hit(double mx, double my) {
            return Theme.in(mx, my, x0, y0 - 1, x1, y1 + 1);
        }
    }

    public DiagPage(Diagnosis d, Runnable close) {
        this.d = d;
        this.close = close;
        done = new Button("Закрыть", Theme.BLUE, -1, close);
        recheck = new Button("Проверить снова", 0, Icons.RESET, () -> {
            Diagnosis again = new Diagnosis(d.problem, Helper.platform().env());
            Helper.platform().setScreen(Screens.diagnosis(null, again));
            again.start();
        });
        send = new Button("Отправить отчёт", Theme.GREEN, Icons.SEND, () -> {
            // Пока идут проверки, эта же кнопка отменяет отправку.
            if (d.sendWhenDone) d.sendWhenDone = false;
            else send();
        });
        look = new Button("Что внутри?", 0, Icons.EYE, () -> Helper.platform().setScreen(Screens.report(Helper.platform().screen(), d)));
        settings = new Button("Настройки", 0, Icons.GEAR, () -> Helper.platform().setScreen(Screens.settings(Helper.platform().screen())));
    }

    private void send() {
        if (sent == Outbox.State.SENDING || sent == Outbox.State.SENT) return;
        sent = Outbox.State.SENDING;
        message = "Отправляю…";
        messageColor = Theme.TEXT2;
        Helper.report(d, true, null, r -> {
            sent = r.state();
            code = r.code();
            switch (r.state()) {
                case SENT -> {
                    message = "Отправлено. Код отчёта: " + r.code() + " — назовите его в тикете";
                    messageColor = Theme.GREEN;
                    Sounds.play("success");
                }
                case QUEUED -> {
                    message = r.message();
                    messageColor = Theme.ORANGE;
                }
                default -> {
                    message = r.message() == null ? "Не отправилось" : r.message();
                    messageColor = Theme.RED;
                    Sounds.play("error");
                }
            }
        });
    }

    /** Ход отправки для автопроверок. */
    public String sendState() {
        return sent + ":" + code;
    }

    @Override
    protected void draw(Canvas c, double mx, double my, float dt) {
        areas.clear();
        if (d.sendWhenDone) {
            if (!canReport()) {
                d.sendWhenDone = false;
                message = "Отчёты выключены: Настройки → Отчёты → «Отправлять»";
                messageColor = Theme.RED;
            } else if (d.done()) {
                d.sendWhenDone = false;
                send();
            }
        }
        appear += (1 - appear) * Math.min(1f, dt * 12f);
        scroll += (scrollTarget - scroll) * Math.min(1f, dt * 16f);
        c.fill(0, 0, width, height, 0xF20B0B0D);
        splitX = Math.max(150, Math.min(230, width * 0.34f));
        left(c, mx, my, dt);
        right(c, mx, my, dt);
        bottom(c, mx, my, dt);
        if (toastTime > 0) {
            toastTime -= dt;
            float a = Math.min(1, toastTime * 3);
            Component t = Theme.ui(toast);
            float tw = Theme.width(t) + 22, tx = (splitX + width) / 2f - tw / 2f;
            Theme.rrect(c, tx, 8, tx + tw, 26, 9, Colors.alpha(0xF82C2C2E, a));
            Theme.text(c, t, tx + 11, 13, Colors.alpha(Theme.TEXT, a));
        }
    }

    private void left(Canvas c, double mx, double my, float dt) {
        c.fill(0, 0, (int) splitX, height, Theme.SIDEBAR);
        c.fill((int) splitX - 1, 0, (int) splitX, height, Theme.SEPARATOR);
        Theme.rrect(c, 10, 9, 28, 27, 5.5f, 0xFFFF7A1A);
        Theme.icon(c, Icons.STAR, 19, 18, 11, 0xFFFFFFFF);
        Theme.text(c, Theme.bold("Astrum Helper"), 34, 9.5f, Theme.TEXT);
        Theme.small(c, Theme.ui(d.done() ? "Проверка закончена" : "Проверяю…"), 34, 20, Theme.TEXT2);
        float p = d.progress();
        Theme.rrect(c, 10, 34, splitX - 11, 36, 1, 0xFF2E2E31);
        Theme.rrect(c, 10, 34, 10 + (splitX - 21) * p, 36, 1, d.done() ? Theme.GREEN : Theme.BLUE);
        List<Check> checks = d.checks();
        float y = 42, row = Math.max(10.5f, Math.min(28, (height - 42 - 34) / (float) Math.max(1, checks.size())));
        // В маленьком окне на проверку остаётся одна строка: итог пишем сразу за названием.
        boolean compact = row < 19;
        for (Check k : checks) {
            int color = switch (k.status()) {
                case OK -> Theme.GREEN;
                case INFO -> Theme.BLUE;
                case WARN -> Theme.ORANGE;
                case FAIL -> Theme.RED;
                case SKIP, WAIT -> 0xFF48484A;
                case RUN -> Theme.BLUE;
            };
            float cx = 19, cy = y + row / 2f;
            if (k.status() == Check.Status.RUN) {
                for (int i = 0; i < 8; i++) {
                    double a = Math.PI * 2 * i / 8;
                    float f = ((time * 1.4f - i / 8f) % 1f + 1f) % 1f;
                    Theme.circle(c, cx + (float) Math.cos(a) * 5f, cy + (float) Math.sin(a) * 5f, 1.2f, Colors.alpha(Theme.BLUE, 0.25f + 0.75f * (1 - f)));
                }
            } else {
                Theme.circle(c, cx, cy, compact ? 5 : 6.5f, color);
                int ic = switch (k.status()) {
                    case OK -> Icons.CHECK;
                    case WARN -> Icons.WARN;
                    case FAIL -> Icons.CROSS;
                    case INFO -> Icons.INFO;
                    default -> -1;
                };
                if (ic >= 0) Theme.icon(c, ic, cx, cy, (ic == Icons.WARN ? 8 : 7) * (compact ? 0.8f : 1), 0xFFFFFFFF);
            }
            boolean hover = Theme.in(mx, my, 0, y, splitX, y + row);
            if (compact) {
                boolean bad = k.status() == Check.Status.FAIL || k.status() == Check.Status.WARN;
                String line = bad || hover ? k.title + ": " + k.summary() : k.title;
                c.push();
                c.translate(28, cy - 3.8f);
                c.scale(0.85f);
                Theme.line(c, Theme.ui(line), 0, 0, (splitX - 34) / 0.85f, k.status() == Check.Status.FAIL ? Theme.RED : k.status() == Check.Status.WARN ? Theme.ORANGE : Theme.TEXT, hover, time);
                c.pop();
                y += row;
                continue;
            }
            Theme.fit(c, Theme.ui(k.title), 31, cy - 8.2f, splitX - 42, Theme.TEXT, hover, time, 0);
            String s = k.summary();
            if (!s.isEmpty()) {
                c.push();
                c.translate(31, cy + 1.2f);
                c.scale(0.8f);
                Theme.line(c, Theme.ui(s), 0, 0, (splitX - 42) / 0.8f, k.status() == Check.Status.FAIL ? Theme.RED : k.status() == Check.Status.WARN ? Theme.ORANGE : Theme.TEXT2, hover, time);
                c.pop();
            }
            y += row;
        }
        settings.at(10, height - 26, splitX - 21, 18).render(c, mx, my, dt);
    }

    private void right(Canvas c, double mx, double my, float dt) {
        float x0 = splitX + 12, x1 = width - 12;
        viewY0 = 0;
        viewY1 = height - 46 - (canReport() ? boxesH() : 0);
        c.scissor((int) splitX, 0, width, (int) viewY1);
        float y = 10 - scroll;
        float start = y;
        List<Finding> fs = d.findings();
        if (fs.isEmpty()) {
            float cy = viewY1 / 2f - 10;
            Theme.icon(c, d.done() ? Icons.CHECK : Icons.SEARCH, (x0 + x1) / 2f, cy - 14, 26, d.done() ? Theme.GREEN : Theme.TEXT3);
            Theme.centered(c, Theme.bold(d.done() ? "Причину не видно" : "Ищу причину…"), (x0 + x1) / 2f, cy + 8, Theme.TEXT);
            String hint = d.done() ? "Все проверки прошли. Отправьте отчёт — мы посмотрим сами." : "Это займёт несколько секунд";
            Component t = Theme.ui(hint);
            Theme.small(c, t, (x0 + x1) / 2f - Theme.width(t) * 0.4f, cy + 22, Theme.TEXT2);
        } else {
            y = card(c, fs.get(0), x0, x1, y, true, mx, my);
            if (fs.size() > 1) {
                y += 8;
                String label = showMore ? "Скрыть остальное" : "Ещё замечено: " + (fs.size() - 1);
                Component t = Theme.ui(label);
                float w = Theme.width(t) * 0.85f;
                boolean over = Theme.in(mx, my, x0, y, x0 + w + 18, y + 14) && my < viewY1;
                Theme.scaled(c, t, x0 + 2, y + 3, 0.85f, over ? Theme.TEXT : Theme.BLUE);
                Theme.icon(c, showMore ? Icons.UP : Icons.DOWN, x0 + w + 9, y + 7, 8, over ? Theme.TEXT : Theme.BLUE);
                areas.add(new Area(x0, y, x0 + w + 18, y + 14, () -> {
                    showMore = !showMore;
                    Sounds.play("click");
                }));
                y += 18;
                if (showMore) {
                    for (int i = 1; i < fs.size(); i++) y = card(c, fs.get(i), x0, x1, y, false, mx, my) + 6;
                }
            }
            if (!d.problem.reason.isEmpty() && d.problem.kind.category != net.astrum.helper.core.diag.Kind.Category.MANUAL
                    && d.problem.kind.category != net.astrum.helper.core.diag.Kind.Category.MODS) {
                y += 6;
                Theme.small(c, Theme.ui("СООБЩЕНИЕ ИГРЫ"), x0 + 2, y, Theme.TEXT3);
                y += 10;
                for (String l : Theme.wrap(d.problem.reason.replaceAll("§.", ""), (int) ((x1 - x0 - 4) / 0.8f), 4)) {
                    Theme.small(c, Theme.ui(l), x0 + 2, y, Theme.TEXT2);
                    y += 9.5f;
                }
            }
        }
        contentH = y - start + 14;
        c.endScissor();
        float max = maxScroll();
        scrollTarget = Math.max(0, Math.min(max, scrollTarget));
        if (max > 0) {
            float h = viewY1, barH = Math.max(18, h * h / contentH), by = (h - barH) * (scroll / max);
            Theme.rrect(c, width - 5, by + 3, width - 3, by + barH - 3, 1, 0x50FFFFFF);
        }
    }

    private boolean canReport() {
        return d.problem.kind.reportable && Settings.get().reports.mode != Settings.ReportMode.OFF;
    }

    /** В узком окне галочки встают друг под другом. */
    private boolean boxesInRow() {
        return width - splitX - 24 >= fullBox.width() + autoBox.width() + 16;
    }

    private float boxesH() {
        return boxesInRow() ? 16 : 30;
    }

    private float maxScroll() {
        return Math.max(0, contentH - viewY1);
    }

    private int color(Issue.Level l) {
        return switch (l) {
            case ERROR -> Theme.RED;
            case WARN -> Theme.ORANGE;
            case INFO -> Theme.BLUE;
        };
    }

    private float card(Canvas c, Finding f, float x0, float x1, float y, boolean main, double mx, double my) {
        float pad = 11, tx = x0 + pad, tw = x1 - x0 - pad * 2;
        float titleK = main ? 1.2f : 1f;
        List<String> title = Theme.wrapBold(f.title, (int) ((tw - (main ? 22 : 18)) / titleK), 3);
        List<String> text = f.text.isEmpty() ? List.of() : Theme.wrap(f.text, (int) (tw / 0.9f), 10);
        List<List<String>> steps = new ArrayList<>();
        float stepsH = 0;
        for (Issue.Step s : f.steps) {
            boolean act = action(s.action()) != null;
            List<String> l = Theme.wrap(s.text(), (int) ((tw - 18 - (act ? buttonW(s) + 8 : 0)) / 0.9f), 8);
            steps.add(l);
            stepsH += Math.max(act ? 17 : 14, l.size() * 10 + 6);
        }
        float h = pad + title.size() * 11 * titleK + 3 + text.size() * 10 + (text.isEmpty() ? 0 : 4) + (steps.isEmpty() ? 0 : 14 + stepsH) + pad - 4;
        int col = color(f.level);
        Theme.rrect(c, x0, y, x1, y + h, 11, Theme.CARD);
        Theme.rrect(c, x0, y + 8, x0 + 2.5f, y + h - 8, 1.2f, col);
        float ty = y + pad;
        Theme.circle(c, tx + 6, ty + 5 * titleK, main ? 7.5f : 6, col);
        Theme.icon(c, f.level == Issue.Level.INFO ? Icons.INFO : Icons.WARN, tx + 6, ty + 5 * titleK, main ? 9 : 7, 0xFFFFFFFF);
        for (String l : title) {
            Theme.scaled(c, Theme.bold(l), tx + (main ? 20 : 17), ty, titleK, Theme.TEXT);
            ty += 11 * titleK;
        }
        ty += 3;
        for (String l : text) {
            Theme.scaled(c, Theme.ui(l), tx, ty, 0.9f, 0xFFC7C7CC);
            ty += 10;
        }
        if (!text.isEmpty()) ty += 4;
        if (!steps.isEmpty()) {
            Theme.small(c, Theme.ui("ЧТО СДЕЛАТЬ"), tx, ty + 1, Theme.TEXT3);
            ty += 14;
            for (int i = 0; i < steps.size(); i++) {
                Issue.Step s = f.steps.get(i);
                List<String> l = steps.get(i);
                Runnable act = action(s.action());
                float rowH = Math.max(act != null ? 17 : 14, l.size() * 10 + 6);
                Theme.circle(c, tx + 6, ty + 6, 6, 0xFF2E2E31);
                Component num = Theme.bold(String.valueOf(i + 1));
                Theme.scaled(c, num, tx + 6 - Theme.width(num) * 0.375f, ty + 2.8f, 0.75f, Theme.TEXT);
                float ly = ty + (l.size() == 1 ? 1.5f : 1);
                for (String x : l) {
                    Theme.scaled(c, Theme.ui(x), tx + 18, ly, 0.9f, Theme.TEXT);
                    ly += 10;
                }
                if (act != null) {
                    float bw = buttonW(s), bx = tx + tw - bw, by = ty - 1;
                    boolean over = Theme.in(mx, my, bx, by, bx + bw, by + 14) && my < viewY1;
                    boolean primary = primary(s.action());
                    Theme.rrect(c, bx, by, bx + bw, by + 14, 6, primary ? (over ? 0xFF409CFF : Theme.BLUE) : over ? 0xFF48484A : 0xFF343437);
                    Component t = Theme.ui(label(s.action()));
                    Theme.scaled(c, t, bx + bw / 2f - Theme.width(t) * 0.4f, by + 3.6f, 0.8f, 0xFFFFFFFF);
                    if (by + 14 < viewY1 + 4) areas.add(new Area(bx, by, bx + bw, by + 14, () -> {
                        Sounds.play("click");
                        act.run();
                    }));
                }
                ty += rowH;
            }
        }
        return y + h;
    }

    private float buttonW(Issue.Step s) {
        return Theme.width(Theme.ui(label(s.action()))) * 0.8f + 14;
    }

    private static boolean primary(String a) {
        return a.equals("reconnect") || a.equals("pack_enable") || a.startsWith("connect:");
    }

    private static String label(String a) {
        if (a == null) return "";
        int i = a.indexOf(':');
        return switch (i > 0 ? a.substring(0, i) : a) {
            case "reconnect" -> "Зайти снова";
            case "connect" -> "Зайти напрямую";
            case "pack_enable" -> "Включить пак";
            case "pack_clear" -> "Очистить";
            case "flush_dns" -> "Скопировать";
            case "open_mods" -> "Папка модов";
            case "open_packs" -> "Открыть паки";
            case "open_packs_folder" -> "Папка паков";
            case "open_url" -> "Открыть";
            case "copy" -> "Скопировать";
            default -> "";
        };
    }

    /** Действия из базы — только из этого списка, ссылки — только на наши сайты. */
    private Runnable action(String a) {
        if (a == null) return null;
        int i = a.indexOf(':');
        String name = i > 0 ? a.substring(0, i) : a, arg = i > 0 ? a.substring(i + 1) : "";
        return switch (name) {
            case "reconnect" -> () -> {
                if (!Helper.platform().reconnect()) toast("Зайдите на сервер из списка серверов");
            };
            case "connect" -> net.astrum.helper.core.kb.Kb.get().astrum(arg) ? () -> Helper.platform().connect(arg) : null;
            case "pack_enable" -> () -> {
                if (Helper.platform().enablePack()) {
                    if (!Helper.platform().reconnect()) toast("Пак включён — зайдите на сервер снова");
                } else toast("Не нашёл сервер в списке: включите вручную");
            };
            case "pack_clear" -> () -> toast(Helper.platform().clearPackCache() ? "Кэш паков очищен" : "Выйдите с сервера и повторите");
            case "flush_dns" -> () -> {
                Helper.platform().copy("ipconfig /flushdns");
                toast("Скопировано: ipconfig /flushdns");
            };
            case "open_mods" -> () -> Helper.platform().openPath(Helper.platform().modsDir());
            case "open_packs" -> () -> Helper.platform().openPackScreen();
            case "open_packs_folder" -> () -> Helper.platform().openPath(Helper.platform().gameDir().resolve("resourcepacks"));
            case "open_url" -> net.astrum.helper.core.kb.Kb.get().linkAllowed(arg) ? () -> Helper.platform().openUrl(arg) : null;
            case "copy" -> () -> {
                Helper.platform().copy(arg);
                toast("Скопировано: " + arg);
            };
            default -> null;
        };
    }

    private void toast(String s) {
        toast = s;
        toastTime = 2.5f;
    }

    private void bottom(Canvas c, double mx, double my, float dt) {
        float y0 = viewY1;
        c.fill((int) splitX, (int) y0, width, height, 0xFF101012);
        c.fill((int) splitX, (int) y0, width, (int) y0 + 1, Theme.SEPARATOR);
        float x0 = splitX + 12, x1 = width - 12, by = height - 25;
        float dw = Math.max(58, done.width());
        done.at(x1 - dw, by, dw, 18).render(c, mx, my, dt);
        Settings.Reports rep = Settings.get().reports;
        boolean off = rep.mode == Settings.ReportMode.OFF;
        String hint = "";
        if (canReport()) {
            float cy = y0 + 18;
            if (fullBox.render(c, x0, cy, rep.full, Theme.ORANGE, mx, my, dt)) hint = fullBox.hint;
            boolean row = boxesInRow();
            if (autoBox.render(c, row ? x0 + fullBox.width() + 16 : x0, row ? cy : cy + 14, rep.mode == Settings.ReportMode.AUTO, Theme.GREEN, mx, my, dt)) hint = autoBox.hint;
        }
        boolean can = !off && d.problem.kind.reportable && sent != Outbox.State.SENDING && sent != Outbox.State.SENT;
        send.enabled = can && (d.done() || d.sendWhenDone);
        send.color = d.sendWhenDone ? 0 : Theme.GREEN;
        send.label = d.sendWhenDone ? "Не отправлять" : sent == Outbox.State.SENT ? "Отправлено" : sent == Outbox.State.SENDING ? "Отправляю…" : "Отправить отчёт";
        float sw = send.width(), lw = look.width(), rw = recheck.width();
        float x = x0;
        if (d.problem.kind.reportable && !off) {
            send.at(x, by, sw, 18).render(c, mx, my, dt);
            x += sw + 5;
            look.at(x, by, lw, 18).render(c, mx, my, dt);
            x += lw + 5;
        }
        if (x + rw < x1 - dw - 5) recheck.at(x, by, rw, 18).render(c, mx, my, dt);
        else recheck.at(-100, -100, 1, 1);
        String note = !hint.isEmpty() ? hint : d.sendWhenDone ? "Закончу проверку и отправлю " + (rep.full ? "НЕ анонимный" : "анонимный") + " отчёт." : !message.isEmpty() ? message : off ? "Отчёты выключены в настройках"
                : !d.problem.kind.reportable ? "Отчёт не нужен: причина понятна и без него"
                : rep.full ? "Отчёт НЕ анонимный: с ником, UUID и IP. Без чата и паролей." : "Отчёт анонимный: без ника, IP, чата и паролей.";
        List<String> l = Theme.wrap(note, (int) ((x1 - x0) / 0.8f), 1);
        Theme.small(c, Theme.ui(l.get(0)), x0, y0 + 7, !hint.isEmpty() ? Theme.TEXT : !message.isEmpty() ? messageColor : rep.full && !off ? Theme.ORANGE : Theme.TEXT2);
    }

    @Override
    public boolean mouseDown(double mx, double my, int button, boolean shift) {
        if (done.click(mx, my) || settings.click(mx, my)) return true;
        if (my >= viewY1) {
            Settings.Reports rep = Settings.get().reports;
            if (canReport() && fullBox.hit(mx, my)) {
                rep.full = !rep.full;
                Sounds.play(rep.full ? "toggle_on" : "toggle_off");
                Settings.save();
                return true;
            }
            if (canReport() && autoBox.hit(mx, my)) {
                rep.mode = rep.mode == Settings.ReportMode.AUTO ? Settings.ReportMode.ASK : Settings.ReportMode.AUTO;
                Sounds.play(rep.mode == Settings.ReportMode.AUTO ? "toggle_on" : "toggle_off");
                Settings.save();
                return true;
            }
            return send.click(mx, my) || look.click(mx, my) || recheck.click(mx, my);
        }
        for (Area a : new ArrayList<>(areas)) {
            if (Theme.in(mx, my, a.x0, a.y0, a.x1, a.y1)) {
                a.action.run();
                return true;
            }
        }
        return true;
    }

    @Override
    public boolean scroll(double mx, double my, double v) {
        scrollTarget = (float) Math.max(0, Math.min(maxScroll(), scrollTarget - v * 26));
        return true;
    }
}
