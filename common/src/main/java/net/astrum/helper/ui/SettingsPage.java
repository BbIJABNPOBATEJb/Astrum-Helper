package net.astrum.helper.ui;

import net.astrum.helper.Helper;
import net.astrum.helper.compat.Keybinds;
import net.astrum.helper.compat.Keys;
import net.astrum.helper.config.HudConfig;
import net.astrum.helper.config.HudPresets;
import net.astrum.helper.config.Settings;
import net.astrum.helper.core.kb.Kb;
import net.astrum.helper.core.kb.KbSync;
import net.astrum.helper.core.report.Outbox;
import net.astrum.helper.hud.Hud;
import net.astrum.helper.hud.Metric;
import net.astrum.helper.hud.Metrics;
import net.astrum.helper.render.Canvas;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Function;

/** Настройки мода. Вид — как в Fancy Health: вкладки, строки, живой предпросмотр справа. */
public final class SettingsPage extends Page implements Rows.Host {

    public enum Tab {
        PRESETS("Виды HUD", Icons.STAR, 0xFFFF9F0A), LOOK("Оформление", Icons.PALETTE, 0xFFBF5AF2), METRICS("Показатели", Icons.LIST, 0xFF30D158),
        GRAPH("График", Icons.GRAPH, 0xFF64D2FF), HELPER("Помощник", Icons.BELL, 0xFF0A84FF), REPORTS("Отчёты", Icons.SEND, 0xFFFF375F);

        final String title;
        final int icon;
        final int color;

        Tab(String title, int icon, int color) {
            this.title = title;
            this.icon = icon;
            this.color = color;
        }
    }

    private static Tab lastTab = Tab.PRESETS;
    private static final Map<Tab, Float> SCROLLS = new EnumMap<>(Tab.class);

    private final Runnable close;
    private final Map<Tab, List<Rows.Row>> tabs = new EnumMap<>(Tab.class);
    private final Rows.Toggle hudSwitch = new Rows.Toggle("HUD на экране", s -> s.hud.visible, (s, v) -> s.hud.visible = v);
    /** Размер вынесен ещё и на вкладку предпросмотра: его ищут чаще всего. */
    private final Rows.Slider sizeRow = new Rows.Slider("Размер", 0.4f, 3f, 0.05f, "×", s -> s.hud.scale, (s, v) -> s.hud.scale = v) {
        @Override
        protected float controlWidth() {
            return w < 150 ? w - 20 : Math.max(74, w - 48 - Theme.width(Theme.ui(key)));
        }

        @Override
        protected float resetX() {
            return w < 150 ? x + w + 100 : super.resetX();
        }

        @Override
        protected void label(Canvas c, Rows.Ctx ctx) {
            if (w >= 150) super.label(c, ctx);
        }
    };
    private final Button done;
    private final Button check;
    private final Button send;
    private Tab tab = lastTab;
    private float sideW, listX0, listX1, listY0, listY1;
    private float scroll, scrollTarget, tabHl = -1, hlAlpha, hlX0, hlY0, hlX1, hlY1, resetHover;
    private Rows.Row active, editing, lastHover;
    private ColorPopup popup;
    private boolean dirty, draggingBar, resetMark;
    private Settings defaults;
    private String defaultsBase;
    private boolean draggingHud;
    private double grabX, grabY;
    private float pvX, pvY, pvScale;

    public SettingsPage(Runnable close) {
        this.close = close;
        done = new Button("Закрыть", Theme.BLUE, -1, close);
        send = new Button("Отправить отчёт", 0xFFE0702A, Icons.SEND, () -> Helper.openManual(true));
        check = new Button("Проверить игру", Theme.GREEN, Icons.SHIELD, Helper::openManual);
        for (Tab t : Tab.values()) tabs.put(t, build(t));
        scroll = scrollTarget = SCROLLS.getOrDefault(tab, 0f);
    }

    public void tab(Tab t) {
        if (t == tab) return;
        stopEditing(true);
        SCROLLS.put(tab, scrollTarget);
        tab = lastTab = t;
        scroll = scrollTarget = SCROLLS.getOrDefault(t, 0f);
        popup = null;
        lastHover = null;
        Sounds.play("tab");
        save();
    }

    private static Rows.Row header(String s) {
        return new Rows.Header(s);
    }

    private static Rows.Row toggle(String name, Function<Settings, Boolean> get, BiConsumer<Settings, Boolean> set, String desc) {
        return new Rows.Toggle(name, get, set).desc(desc);
    }

    private static Rows.Row slider(String name, float min, float max, float step, String suffix, Function<Settings, Float> get, BiConsumer<Settings, Float> set, String desc) {
        return new Rows.Slider(name, min, max, step, suffix, get, set).desc(desc);
    }

    private static Rows.Row color(String name, Function<Settings, Integer> get, BiConsumer<Settings, Integer> set, String desc) {
        return new Rows.ColorRow(name, get, set).desc(desc);
    }

    private List<Rows.Row> build(Tab t) {
        List<Rows.Row> r = new ArrayList<>();
        switch (t) {
            case PRESETS -> {
                r.add(header("Готовые виды"));
                for (String id : HudPresets.ids()) r.add(new PresetRow(HudPresets.preset(id)));
            }
            case LOOK -> {
                r.add(header("Раскладка"));
                r.add(new Rows.Cycle<>("Вид", HudConfig.Layout.values(), s -> s.hud.layout, (s, v) -> s.hud.layout = v).desc("Как расположены показатели."));
                r.add(new Rows.Cycle<>("Место", HudConfig.Anchor.values(), s -> s.hud.anchor, (s, v) -> s.hud.anchor = v).desc("Угол экрана. В предпросмотре справа HUD можно просто перетащить."));
                r.add(slider("Отступ по X", -300, 300, 1, "", s -> s.hud.offsetX, (s, v) -> s.hud.offsetX = v, "Расстояние от края по горизонтали."));
                r.add(slider("Отступ по Y", -300, 300, 1, "", s -> s.hud.offsetY, (s, v) -> s.hud.offsetY = v, "Расстояние от края по вертикали."));
                r.add(slider("Размер", 0.4f, 3f, 0.05f, "×", s -> s.hud.scale, (s, v) -> s.hud.scale = v, "Масштаб всего HUD."));
                r.add(slider("Отступы внутри", 0, 20, 0.5f, "", s -> s.hud.padding, (s, v) -> s.hud.padding = v, "Поля карточки."));
                r.add(slider("Между строками", 0, 8, 0.5f, "", s -> s.hud.rowGap, (s, v) -> s.hud.rowGap = v, "Расстояние между строками."));
                r.add(slider("Скругление", 0, 20, 1, "", s -> s.hud.radius, (s, v) -> s.hud.radius = v, "Скругление углов."));
                r.add(header("Текст"));
                r.add(new Rows.Cycle<>("Шрифт", HudConfig.FontKind.values(), s -> s.hud.font, (s, v) -> s.hud.font = v).desc("Гладкий шрифт или обычный шрифт Minecraft."));
                r.add(toggle("Тень", s -> s.hud.textShadow, (s, v) -> s.hud.textShadow = v, "Тень под текстом — читается без фона."));
                r.add(toggle("Единицы", s -> s.hud.units, (s, v) -> s.hud.units = v, "мс, %, °C и другие подписи после чисел."));
                r.add(toggle("Красить по значению", s -> s.hud.colorByValue, (s, v) -> s.hud.colorByValue = v, "Плохие числа желтеют и краснеют."));
                r.add(header("Цвета"));
                r.add(color("Фон", s -> s.hud.background, (s, v) -> s.hud.background = v, "Цвет и прозрачность фона."));
                r.add(color("Рамка", s -> s.hud.border, (s, v) -> s.hud.border = v, "Тонкая рамка вокруг."));
                r.add(color("Подписи", s -> s.hud.labelColor, (s, v) -> s.hud.labelColor = v, "Названия и единицы."));
                r.add(color("Числа", s -> s.hud.valueColor, (s, v) -> s.hud.valueColor = v, "Обычный цвет значений."));
                r.add(color("Кадры", s -> s.hud.fpsColor, (s, v) -> s.hud.fpsColor = v, "FPS и график."));
                r.add(color("CPU", s -> s.hud.cpuColor, (s, v) -> s.hud.cpuColor = v, "Группа процессора."));
                r.add(color("GPU", s -> s.hud.gpuColor, (s, v) -> s.hud.gpuColor = v, "Группа видеокарты."));
                r.add(color("Память", s -> s.hud.memColor, (s, v) -> s.hud.memColor = v, "Группа памяти."));
                r.add(color("Сеть", s -> s.hud.netColor, (s, v) -> s.hud.netColor = v, "Группа сети."));
                r.add(color("Хорошо", s -> s.hud.goodColor, (s, v) -> s.hud.goodColor = v, "Цвет хороших значений."));
                r.add(color("Так себе", s -> s.hud.warnColor, (s, v) -> s.hud.warnColor = v, "Цвет средних значений."));
                r.add(color("Плохо", s -> s.hud.badColor, (s, v) -> s.hud.badColor = v, "Цвет плохих значений."));
                r.add(header("Когда показывать"));
                r.add(toggle("В меню и экранах", s -> s.hud.inMenus, (s, v) -> s.hud.inMenus = v, "Показывать и в главном меню, инвентаре, настройках — как F3."));
                r.add(toggle("Прятать по F1", s -> s.hud.hideWithF1, (s, v) -> s.hud.hideWithF1 = v, "Вместе с остальным интерфейсом."));
            }
            case METRICS -> {
                r.add(header("Обновление"));
                r.add(slider("Обновлять раз в", 100, 2000, 50, " мс", s -> s.hud.updateMs, (s, v) -> s.hud.updateMs = v, "Как часто меняются числа. График обновляется каждый кадр."));
                r.add(slider("Окно для 1% low", 3, 60, 1, " с", s -> s.hud.lowWindow, (s, v) -> s.hud.lowWindow = v, "За сколько последних секунд считать медленные кадры."));
                Metric.Group g = null;
                for (Metric m : Metric.values()) {
                    if (m.group != g) {
                        g = m.group;
                        r.add(new MetricHeader(g.title));
                    }
                    r.add(new MetricRow(m));
                }
            }
            case GRAPH -> {
                r.add(header("График времени кадра"));
                r.add(toggle("Показывать", s -> s.hud.graph, (s, v) -> s.hud.graph = v, "Ровная линия — игра плавная, пики — подвисания."));
                r.add(new Rows.Cycle<>("Вариант", HudConfig.GraphMotion.values(), s -> s.hud.graphMotion, (s, v) -> s.hud.graphMotion = v)
                        .desc("Лента едет ровно. По кадрам — как Afterburner. Развёртка стоит на месте, бежит только метка."));
                r.add(toggle("Заливка под линией", s -> s.hud.graphStyle == HudConfig.GraphStyle.AREA, (s, v) -> s.hud.graphStyle = v ? HudConfig.GraphStyle.AREA : HudConfig.GraphStyle.LINE,
                        "Для ленты и развёртки.").needs("Вариант: лента или развёртка", s -> s.hud.graphMotion == HudConfig.GraphMotion.FLOW || s.hud.graphMotion == HudConfig.GraphMotion.SWEEP,
                        s -> s.hud.graphMotion = HudConfig.GraphMotion.FLOW));
                r.add(slider("Ширина", 40, 300, 1, "", s -> s.hud.graphWidth, (s, v) -> s.hud.graphWidth = v, "Ширина графика."));
                r.add(slider("Высота", 10, 100, 1, "", s -> s.hud.graphHeight, (s, v) -> s.hud.graphHeight = v, "Высота графика."));
                r.add(slider("Длина", 1, 20, 0.5f, " с", s -> s.hud.graphSeconds, (s, v) -> s.hud.graphSeconds = v, "Сколько секунд помещается (кроме варианта «По кадрам»)."));
                r.add(slider("Верх", 0, 200, 1, " мс", s -> s.hud.graphMax, (s, v) -> s.hud.graphMax = v, "Верхняя граница; 0 — подбирается сама."));
                r.add(toggle("Линии 60 и 30 FPS", s -> s.hud.graphTarget, (s, v) -> s.hud.graphTarget = v, "Отметки 16,7 и 33,3 мс."));
                r.add(header("Плитки"));
                r.add(toggle("Графики в плитках", s -> s.hud.sparklines, (s, v) -> s.hud.sparklines = v, "Маленькие графики под числами в виде «Плитки»."));
            }
            case HELPER -> {
                r.add(header("Уведомления"));
                r.add(toggle("Показывать уведомления", s -> s.helper.notices, (s, v) -> s.helper.notices = v, "Вопрос в углу, когда на Astrum что-то пошло не так."));
                r.add(toggle("Подключение", s -> s.helper.connection, (s, v) -> s.helper.connection = v, "Таймауты, обрывы, отказ в подключении.").needs("Показывать уведомления", s -> s.helper.notices, s -> s.helper.notices = true));
                r.add(toggle("Ресурспак", s -> s.helper.pack, (s, v) -> s.helper.pack = v, "Не скачался, выключен, перекрыт другим паком.").needs("Показывать уведомления", s -> s.helper.notices, s -> s.helper.notices = true));
                r.add(toggle("Сервер молчит", s -> s.helper.lag, (s, v) -> s.helper.lag = v, "Если от сервера ничего нет дольше 9 секунд.").needs("Показывать уведомления", s -> s.helper.notices, s -> s.helper.notices = true));
                r.add(toggle("Вылеты", s -> s.helper.crash, (s, v) -> s.helper.crash = v, "Если прошлый запуск кончился вылетом на Astrum.").needs("Показывать уведомления", s -> s.helper.notices, s -> s.helper.notices = true));
                r.add(toggle("Проблемные моды", s -> s.helper.mods, (s, v) -> s.helper.mods = v, "Если известно, что один из ваших модов что-то ломает.").needs("Показывать уведомления", s -> s.helper.notices, s -> s.helper.notices = true));
                r.add(new Rows.Button("Вернуть скрытые предупреждения", Theme.BLUE, () -> Settings.get().helper.hiddenIssues.clear()).desc("Снова показывать то, про что вы просили не напоминать."));
                r.add(header("Звук"));
                r.add(toggle("Звуки", s -> s.helper.sounds, (s, v) -> s.helper.sounds = v, "Звуки уведомлений, экранов мода и показа HUD."));
                r.add(slider("Громкость", 0, 1, 0.05f, "", s -> s.helper.volume, (s, v) -> s.helper.volume = v, "Громкость звуков мода."));
                r.add(header("База решений"));
                r.add(new Rows.Button("Обновить базу", Theme.BLUE, () -> Helper.background(KbSync::refresh)).desc("База известных проблем сама обновляется с сервера Astrum раз в полчаса."));
            }
            case REPORTS -> {
                r.add(header("Отчёты о проблемах"));
                r.add(new Rows.Cycle<>("Отправлять", Settings.ReportMode.values(), s -> s.reports.mode, (s, v) -> s.reports.mode = v)
                        .desc("Спрашивать — только по кнопке. Сразу — сам при каждой проблеме. Никогда — отчёты выключены."));
                r.add(toggle("Полная информация (не анонимно)", s -> s.reports.full, (s, v) -> s.reports.full = v,
                        "Добавить ник, UUID, IP, лаунчер, клавиши и файлы модов. По умолчанию выключено."));
                r.add(toggle("Сообщать серверу о моде", s -> s.reports.hello, (s, v) -> s.reports.hello = v,
                        "При входе на Astrum сервер узнаёт, что мод установлен, его версию и включена ли «полная информация»."));
                r.add(new Rows.Note("Всегда: что сломалось и ошибка, результаты проверок, версии игры, Java и модов, что меняют ваши паки и моды, настройки графики, мыши и звука, компьютер (видеокарта, процессор, память, система), состояние ресурспака, предупреждения из лога.", 0xFFC7C7CC));
                r.add(new Rows.Note("Только с «полной информацией»: ник, UUID, IP, лаунчер и вид аккаунта, имя компьютера и пользователя Windows, объём дисков, клавиши, файлы модов с датами, запрещённые на сервере моды, если есть, последние вылеты и подробный лог. Хранится 60 дней.", Theme.ORANGE));
                r.add(new Rows.Note("Никогда: токены входа, пароли, чат, чужие ники, адреса других серверов, список программ (ищутся только VPN и zapret).", 0xFFC7C7CC));
                r.add(new Rows.Button("Страница мода", Theme.BLUE, () -> Helper.platform().openUrl(Helper.PAGE)).desc("Описание, исходный код и новые версии на GitHub."));
                r.add(new Rows.Button("Удалить неотправленные отчёты", Theme.RED, () -> Helper.background(Outbox::clear)).desc("Отчёты, которые ждут связи с приёмником."));
            }
        }
        return r;
    }

    // ---------- строки, которых нет среди обычных

    private final class PresetRow extends Rows.Row {
        private final HudPresets.Preset preset;
        private final HudConfig look;

        PresetRow(HudPresets.Preset p) {
            super(p.id());
            preset = p;
            look = HudPresets.create(p.id());
            height = 54;
            desc = p.hint();
        }

        @Override
        public void render(Canvas c, Rows.Host host, Rows.Ctx ctx) {
            boolean on = preset.id().equals(Settings.get().hud.base);
            float bx0 = x + 6, by0 = y + 5, bx1 = x + Math.min(120, w * 0.5f), by1 = y + height - 5;
            Theme.rrect(c, bx0, by0, bx1, by1, 6, 0xFF3C5A7C);
            Theme.rrect(c, bx0, (by0 + by1) / 2f + 8, bx1, by1, 6, 0xFF4C6B35);
            c.scissor((int) bx0, (int) by0, (int) bx1, (int) by1);
            // Карточка HUD целиком вписывается в окошко образца.
            c.push();
            float[] hs = Hud.size(look, Metrics.get());
            float k = Math.min(0.5f, Math.min((bx1 - bx0 - 6) / Math.max(1, hs[0]), (by1 - by0 - 4) / Math.max(1, hs[1])));
            c.translate(bx0, by0);
            c.scale(k);
            float sw = (bx1 - bx0) / k, sh = (by1 - by0) / k;
            HudConfig.Anchor keep = look.anchor;
            float ox = look.offsetX, oy = look.offsetY;
            look.anchor = HudConfig.Anchor.CENTER;
            look.offsetX = look.offsetY = 0;
            Hud.render(c, look, Metrics.get(), sw, sh);
            look.anchor = keep;
            look.offsetX = ox;
            look.offsetY = oy;
            c.pop();
            c.endScissor();
            float tx = bx1 + 10;
            Theme.text(c, Theme.bold(preset.name()), tx, y + 12, on ? Theme.BLUE : Theme.TEXT);
            int i = 0;
            for (String l : Theme.wrap(preset.hint(), (int) ((x + w - tx - 26) / 0.8f), 2)) Theme.small(c, Theme.ui(l), tx, y + 24 + 9 * i++, Theme.TEXT2);
            if (on) {
                Theme.circle(c, x + w - 16, y + height / 2f, 7, Theme.BLUE);
                Theme.icon(c, Icons.CHECK, x + w - 16, y + height / 2f, 8, 0xFFFFFFFF);
            }
        }

        @Override
        public boolean click(Rows.Host host, double mx, double my, int button, boolean shift) {
            boolean visible = Settings.get().hud.visible;
            HudConfig n = HudPresets.create(preset.id());
            n.visible = visible;
            Settings.get().hud = n;
            Sounds.play("success");
            host.changed(this);
            return true;
        }
    }

    /** Заголовок группы показателей: что делают стрелки и переключатель справа. */
    private static final class MetricHeader extends Rows.Header {

        MetricHeader(String key) {
            super(key);
        }

        @Override
        public void render(Canvas c, Rows.Host host, Rows.Ctx ctx) {
            super.render(c, host, ctx);
            caption(c, "место", x + w - 59);
            caption(c, "показ", x + w - 23);
        }

        private void caption(Canvas c, String t, float cx) {
            Component k = Theme.ui(t);
            Theme.scaled(c, k, cx - Theme.width(k) * 0.35f, y + 13.5f, 0.7f, Theme.TEXT2);
        }
    }

    private final class MetricRow extends Rows.Toggle {
        private final Metric metric;
        private final long[] pressed = new long[2];
        private boolean blocked;

        MetricRow(Metric m) {
            super(m.label, s -> s.hud.has(m), (s, v) -> s.hud.set(m, v));
            metric = m;
        }

        @Override
        public String descKey() {
            HudConfig c = Settings.get().hud;
            if (!c.has(metric)) return metric.hint + ".";
            return metric.hint + ". Стрелки меняют место на HUD, сейчас " + (place(c) + 1) + " из " + lane(c).size() + ".";
        }

        private List<Metric> lane(HudConfig c) {
            return c.layout == HudConfig.Layout.AFTERBURNER ? c.metrics : c.lane(metric);
        }

        private int place(HudConfig c) {
            return lane(c).indexOf(metric);
        }

        @Override
        protected float controlWidth() {
            return Settings.get().hud.has(metric) ? w < 200 ? 76 : 108 : 60;
        }

        private float arrowX(int i) {
            return x + w - 71 + i * 24;
        }

        private boolean overArrow(double mx, double my, int i) {
            return Theme.in(mx, my, arrowX(i) - 8, y, arrowX(i) + 8, y + height);
        }

        @Override
        protected void control(Canvas c, Rows.Host host, Rows.Ctx ctx) {
            super.control(c, host, ctx);
            HudConfig cfg = Settings.get().hud;
            if (!cfg.has(metric)) return;
            if (w >= 200) {
                Metric.Value v = metric.read(Metrics.get());
                Component t = Theme.ui(v.text() + (v.unit().isEmpty() ? "" : " " + v.unit()));
                Theme.small(c, t, x + w - 83 - Theme.width(t) * 0.8f, y + height / 2f - 3.5f, Theme.TEXT2);
            }
            float cy = y + height / 2f;
            Component n = Theme.ui(String.valueOf(place(cfg) + 1));
            Theme.scaled(c, n, arrowX(0) + 12 - Theme.width(n) * 0.39f, cy - 3.4f, 0.78f, Theme.TEXT2);
            for (int i = 0; i < 2; i++) {
                int dir = i == 0 ? -1 : 1;
                boolean can = cfg.canMove(metric, dir), over = ctx.hovered && overArrow(ctx.mx, ctx.my, i);
                float t = pressed[i] == 0 ? 9 : (System.nanoTime() - pressed[i]) / 1e9f, dx = 0, dy = 0, red = 0;
                if (t < 0.5f && blocked) {
                    // Упёрлись: стрелка дёргается о стенку и краснеет.
                    dy = dir * 2.2f * (float) (Math.exp(-t * 11) * Math.cos(t * 34));
                    red = 1 - t / 0.5f;
                } else if (t < 0.35f) {
                    dy = dir * 3f * (float) (Math.exp(-t * 12) * Math.sin(Math.min(1, t / 0.06f) * Math.PI / 2));
                }
                float ax = arrowX(i) + dx, ay = cy + dy;
                int bg = Theme.mix(over ? 0xFF58585C : ctx.hovered ? 0xFF3E3E42 : 0xFF2E2E31, Theme.RED, red * 0.8f);
                Theme.circle(c, ax, ay, 6.5f, bg);
                Theme.icon(c, i == 0 ? Icons.UP : Icons.DOWN, ax, ay, 7, red > 0.1f ? 0xFFFFFFFF : !can ? Theme.TEXT3 : over ? Theme.TEXT : Theme.TEXT2);
                if (over) tip(tipText(cfg, dir, can), arrowX(i), y + 3);
            }
        }

        private String tipText(HudConfig c, int dir, boolean can) {
            boolean card = c.layout == HudConfig.Layout.CARD;
            if (card && metric == Metric.FPS) return "FPS всегда наверху карточки";
            if (!can) return dir < 0 ? "Дальше некуда: уже первый" : "Дальше некуда: уже последний";
            return dir < 0 ? card ? "Выше на HUD" : "Раньше на HUD" : card ? "Ниже на HUD" : "Позже на HUD";
        }

        @Override
        protected boolean clickControl(Rows.Host host, double mx, double my, int button, boolean shift) {
            HudConfig cfg = Settings.get().hud;
            if (cfg.has(metric)) {
                for (int i = 0; i < 2; i++) {
                    if (!overArrow(mx, my, i)) continue;
                    int dir = i == 0 ? -1 : 1;
                    pressed[i] = System.nanoTime();
                    pressed[1 - i] = 0;
                    blocked = !cfg.move(metric, dir);
                    if (blocked) {
                        Hud.bump(metric, dir);
                        Sounds.play("bump", dir < 0 ? 1.1f : 0.95f);
                    } else {
                        Hud.moved(metric);
                        Sounds.play("click", dir < 0 ? 1.15f : 0.9f);
                        host.changed(this);
                    }
                    return true;
                }
            }
            return super.clickControl(host, mx, my, button, shift);
        }
    }

    private String tipText;
    private float tipX, tipY;

    /** Подпись рядом с курсором; рисуется поверх всего в конце кадра. */
    private void tip(String text, float cx, float y) {
        tipText = text;
        tipX = cx;
        tipY = y;
    }

    private void drawTip(Canvas c) {
        if (tipText == null) return;
        Component t = Theme.ui(tipText);
        float tw = Theme.width(t) * 0.85f + 12, x0 = Math.max(4, Math.min(width - tw - 4, tipX - tw / 2)), y0 = Math.max(2, tipY - 16);
        c.front();
        Theme.shadow(c, x0, y0, x0 + tw, y0 + 14, 5, 0x90);
        Theme.rrect(c, x0, y0, x0 + tw, y0 + 14, 5, 0xFF3A3A3D);
        Theme.scaled(c, t, x0 + 6, y0 + 3.4f, 0.85f, Theme.TEXT);
        tipText = null;
    }

    // ---------- Host

    @Override
    public void changed(Rows.Row row) {
        Hud.invalidate();
        if (row.inactive(Settings.get()) && row.activate != null) row.activate.accept(Settings.get());
        dirty = true;
        if (row.key != null && row.key.equals("Отправлять") && Settings.get().reports.mode == Settings.ReportMode.OFF) Helper.background(Outbox::clear);
    }

    @Override
    public void openColor(Rows.ColorRow row, float x, float y) {
        float px = Math.min(x - ColorPopup.W, width - ColorPopup.W - 6), py = y + 2;
        if (py + ColorPopup.H > height - 6) py = y - 24 - ColorPopup.H;
        popup = new ColorPopup(row, this, Math.max(6, px), Math.max(6, py));
    }

    @Override
    public Settings defaults() {
        String base = Settings.get().hud.base;
        if (defaults == null || !base.equals(defaultsBase)) {
            defaults = new Settings();
            defaults.hud = HudPresets.create(base);
            defaultsBase = base;
        }
        defaults.hud.visible = Settings.get().hud.visible;
        return defaults;
    }

    private void save() {
        if (!dirty) return;
        dirty = false;
        Settings.save();
    }

    @Override
    public void closed() {
        SCROLLS.put(tab, scrollTarget);
        stopEditing(true);
        syncInput();
        dirty = true;
        save();
        Hud.invalidate();
        Hud.suppressed = false;
    }

    private boolean textInput;

    /** С 26.1 игра присылает набранные символы, только если попросить. */
    private void syncInput() {
        boolean want = editing != null;
        if (want == textInput) return;
        textInput = want;
        net.astrum.helper.compat.Mc.textInput(this, want);
    }

    private void stopEditing(boolean commit) {
        if (editing != null) {
            editing.stopEditing(this, commit);
            editing = null;
        }
    }

    @Override
    public boolean typing() {
        return editing != null;
    }

    // ---------- рисование

    @Override
    public void resize(int w, int h) {
        super.resize(w, h);
        sideW = Math.max(112, Math.min(130, w / 5.2f));
        float rest = w - sideW, listW = Math.max(200, Math.min(300, rest * 0.52f));
        if (rest - listW < 150) listW = Math.max(176, rest - 150);
        listX0 = sideW;
        listX1 = sideW + listW;
        listY0 = 34;
        listY1 = h - 30;
        popup = null;
    }

    private float contentHeight() {
        float h = 10;
        for (Rows.Row r : tabs.get(tab)) h += r.height;
        return h + 8;
    }

    private float maxScroll() {
        return Math.max(0, contentHeight() - (listY1 - listY0));
    }

    @Override
    protected void draw(Canvas c, double mouseX, double mouseY, float dt) {
        syncInput();
        Hud.suppressed = true;
        Metrics.keepAlive();
        double mx = popup != null && popup.contains(mouseX, mouseY) ? -1000 : mouseX, my = mouseY;
        scrollTarget = Math.max(0, Math.min(maxScroll(), scrollTarget));
        scroll += (scrollTarget - scroll) * Math.min(1f, dt * 16f);
        sidebar(c, mx, my, dt);
        c.fill((int) listX0, 0, (int) listX1, height, Theme.PANEL);
        Theme.scaled(c, Theme.bold(tab.title), listX0 + 12, 11, 1.25f, Theme.TEXT);
        c.scissor((int) listX0, (int) listY0, (int) listX1, (int) listY1);
        float y = listY0 + 4 - scroll, rx = listX0 + 8, rw = listX1 - listX0 - 20;
        List<Rows.Row> rows = tabs.get(tab);
        for (Rows.Row r : rows) {
            r.x = rx;
            r.y = y;
            r.w = rw;
            if (r instanceof Rows.Note n) n.layout(rw);
            y += r.height;
        }
        for (int i = 0; i < rows.size(); i++) {
            Rows.Row r = rows.get(i);
            if (!r.card()) continue;
            int j = i;
            while (j + 1 < rows.size() && rows.get(j + 1).card()) j++;
            Rows.Row last = rows.get(j);
            Theme.rrect(c, rx, r.y, rx + rw, last.y + last.height, 10, Theme.CARD);
            for (int k = i; k < j; k++) {
                Rows.Row a = rows.get(k);
                c.fill((int) (rx + 12), (int) (a.y + a.height), (int) (rx + rw), (int) (a.y + a.height) + 1, Theme.SEPARATOR);
            }
            i = j;
        }
        Rows.Row hovered = null;
        for (Rows.Row r : rows) {
            if (r.card() && r.descKey() != null && Theme.in(mx, my, r.x, Math.max(r.y, listY0), r.x + r.w, Math.min(r.y + r.height, listY1))) hovered = r;
        }
        if (hovered != lastHover) {
            if (hovered != null && popup == null) Sounds.play("hover");
            lastHover = hovered;
        }
        Rows.Row hl = active != null && active != sizeRow ? active : hovered;
        if (hl != null) {
            float k = Math.min(1f, dt * 20f);
            if (hlAlpha <= 0.01f) {
                hlX0 = hl.x + 2;
                hlY0 = hl.y + 1;
                hlX1 = hl.x + hl.w - 2;
                hlY1 = hl.y + hl.height - 1;
            }
            hlX0 += (hl.x + 2 - hlX0) * k;
            hlY0 += (hl.y + 1 - hlY0) * k;
            hlX1 += (hl.x + hl.w - 2 - hlX1) * k;
            hlY1 += (hl.y + hl.height - 1 - hlY1) * k;
            hlAlpha = Math.min(1f, hlAlpha + dt * 8f);
        } else {
            hlAlpha = Math.max(0f, hlAlpha - dt * 6f);
        }
        if (hlAlpha > 0.01f) Theme.rrect(c, hlX0, hlY0, hlX1, hlY1, 8, (int) (hlAlpha * 0x14) << 24 | 0xFFFFFF);
        for (Rows.Row r : rows) {
            if (r.y + r.height < listY0 || r.y > listY1) continue;
            r.render(c, this, new Rows.Ctx(mx, my, dt, time, r == hovered || r == active, resetMark));
        }
        c.endScissor();
        float max = maxScroll();
        if (max > 0) {
            float trackH = listY1 - listY0, barH = Math.max(18, trackH * (trackH / contentHeight())), barY = listY0 + (trackH - barH) * (scroll / max);
            boolean over = mx >= listX1 - 8 && mx < listX1;
            Theme.rrect(c, listX1 - (over || draggingBar ? 6 : 5), barY + 2, listX1 - 3, barY + barH - 2, 1.5f, over || draggingBar ? 0xA0FFFFFF : 0x50FFFFFF);
        }
        c.fill((int) listX0, (int) listY1, (int) listX1, height, 0xF8080809);
        c.fill((int) listX0, (int) listY1, (int) listX1, (int) listY1 + 1, Theme.SEPARATOR);
        Rows.Row info = active != null && active != sizeRow ? active : hovered;
        String desc = info == null || info.descKey() == null || info.descKey().isEmpty() ? "Стрелка справа от названия возвращает значение выбранного вида. ПКМ по числу — ввод с клавиатуры." : info.descKey();
        int descColor = info == null ? Theme.TEXT3 : Theme.TEXT2;
        if (info != null && info.inactive(Settings.get())) {
            desc = "Сейчас выключено: нужно «" + info.parentKey + "». " + desc;
            descColor = Theme.ORANGE;
        }
        List<String> lines = Theme.wrap(desc, (int) ((listX1 - listX0 - 20) / 0.8f), 2);
        for (int i = 0; i < lines.size(); i++) Theme.small(c, Theme.ui(lines.get(i)), listX0 + 10, listY1 + 5 + i * 10, descColor);
        preview(c, mx, my, dt);
        if (popup != null) popup.render(c, mouseX, mouseY, dt);
        else drawTip(c);
        tipText = null;
    }

    private float tabStep() {
        return Math.max(13, Math.min(23, (height - 66 - 94) / (float) Tab.values().length));
    }

    private void sidebar(Canvas c, double mx, double my, float dt) {
        c.fill(0, 0, (int) sideW, height, Theme.SIDEBAR);
        c.fill((int) sideW - 1, 0, (int) sideW, height, Theme.SEPARATOR);
        Theme.text(c, Theme.bold("Astrum Helper"), 10, 9, Theme.TEXT);
        Theme.small(c, Theme.ui("версия " + Helper.platform().modVersion()), 10, 20, Theme.TEXT2);
        Theme.rrect(c, 6, 33, sideW - 6, 55, 9, Theme.CARD);
        hudSwitch.x = 4;
        hudSwitch.y = 33;
        hudSwitch.w = sideW - 8;
        hudSwitch.render(c, this, new Rows.Ctx(mx, my, dt, time, Theme.in(mx, my, 6, 33, sideW - 6, 55), false));
        float step = tabStep(), ty = 66, target = ty + tab.ordinal() * step;
        tabHl = tabHl < 0 ? target : tabHl + (target - tabHl) * Math.min(1f, dt * 18f);
        Theme.rrect(c, 6, tabHl, sideW - 6, tabHl + step - 2, 8, Theme.BLUE);
        for (Tab t : Tab.values()) {
            boolean sel = t == tab;
            float h = step - 2, mid = ty + h / 2f;
            boolean hover = Theme.in(mx, my, 6, ty, sideW - 6, ty + h);
            if (hover && !sel) Theme.rrect(c, 6, ty, sideW - 6, ty + h, 8, 0x14FFFFFF);
            float chip = Math.min(6.5f, h / 2f - 0.5f);
            Theme.rrect(c, 17.5f - chip, mid - chip, 17.5f + chip, mid + chip, 4, sel ? 0x40FFFFFF : t.color);
            Theme.icon(c, t.icon, 17.5f, mid, chip * 1.38f, 0xFFFFFFFF);
            Theme.fit(c, Theme.ui(t.title), 30, mid - 4, sideW - 42, sel ? 0xFFFFFFFF : Theme.TEXT, hover, time, 0);
            ty += step;
        }
        boolean hudTab = tab != Tab.HELPER && tab != Tab.REPORTS;
        boolean overReset = hudTab && Theme.in(mx, my, 8, height - 88, sideW - 8, height - 74);
        resetMark = overReset;
        resetHover += ((overReset ? 1 : 0) - resetHover) * Math.min(1f, dt * 14f);
        if (hudTab) {
            if (resetHover > 0.02f) Theme.rrect(c, 8, height - 88, sideW - 8, height - 74, 7, (int) (resetHover * 0x26) << 24 | 0xFF453A);
            Component t = Theme.ui("Сбросить вид");
            Theme.scaled(c, t, sideW / 2f - Theme.width(t) * 0.45f, height - 85, 0.9f, Theme.RED);
        }
        send.at(8, height - 70, sideW - 16, 18).render(c, mx, my, dt);
        check.at(8, height - 48, sideW - 16, 18).render(c, mx, my, dt);
        done.at(8, height - 26, sideW - 16, 18).render(c, mx, my, dt);
    }

    private void preview(Canvas c, double mx, double my, float dt) {
        float x0 = listX1, x1 = width;
        c.fill((int) x0, 0, (int) x1, height, 0xF2101014);
        if (tab == Tab.HELPER || tab == Tab.REPORTS) {
            info(c, x0 + 16, x1 - 16);
            return;
        }
        Theme.small(c, Theme.ui(x1 - x0 < 174 ? "РАЗМЕР HUD" : "ПРЕДПРОСМОТР"), x0 + 14, 13, Theme.TEXT3);
        Component hint = Theme.ui(x1 - x0 > 250 ? "мышью — место, колесом — размер" : "HUD можно перетащить");
        if (x1 - x0 > 200) Theme.small(c, hint, x1 - 14 - Theme.width(hint) * 0.8f, 13, Theme.TEXT3);
        Theme.rrect(c, x0 + 12, 23, x1 - 12, 45, 9, Theme.CARD);
        sizeRow.x = x0 + 12;
        sizeRow.y = 23;
        sizeRow.w = x1 - x0 - 24;
        sizeRow.render(c, this, new Rows.Ctx(mx, my, dt, time, Theme.in(mx, my, x0 + 12, 23, x1 - 12, 45) || active == sizeRow, false));
        // Мини-экран с пропорциями окна игры.
        float aw = x1 - x0 - 24, ah = height - 24 - 70;
        pvScale = Math.min(aw / width, ah / height);
        float pw = width * pvScale, ph = height * pvScale;
        pvX = x0 + (x1 - x0 - pw) / 2f;
        pvY = 52;
        sky(c, pvX, pvY, pw, ph);
        HudConfig cfg = Settings.get().hud;
        c.scissor((int) pvX, (int) pvY, (int) Math.ceil(pvX + pw), (int) Math.ceil(pvY + ph));
        c.push();
        c.translate(pvX, pvY);
        c.scale(pvScale);
        Hud.render(c, cfg, Metrics.get(), width, height);
        c.pop();
        c.endScissor();
        float[] r = Hud.rect();
        float hx0 = pvX + r[0] * pvScale, hy0 = pvY + r[1] * pvScale, hx1 = pvX + r[2] * pvScale, hy1 = pvY + r[3] * pvScale;
        if (draggingHud || Theme.in(mx, my, hx0 - 2, hy0 - 2, hx1 + 2, hy1 + 2)) {
            frame(c, hx0 - 2, hy0 - 2, hx1 + 2, hy1 + 2, draggingHud ? Theme.BLUE : 0x90FFFFFF);
        }
        // Крупный план под мини-экраном: мелкий HUD в масштабе окна плохо видно.
        float zy = pvY + ph + 10, zh = height - zy - 12;
        if (zh > 40) {
            Theme.rrect(c, x0 + 12, zy, x1 - 12, zy + zh, 9, 0xFF2B3B4F);
            c.scissor((int) x0 + 12, (int) zy, (int) x1 - 12, (int) (zy + zh));
            float hw = r[2] - r[0], hh = r[3] - r[1];
            float k = Math.min(2f, Math.min((x1 - x0 - 44) / Math.max(1, hw), (zh - 16) / Math.max(1, hh)));
            HudConfig.Anchor keep = cfg.anchor;
            float ox = cfg.offsetX, oy = cfg.offsetY;
            cfg.anchor = HudConfig.Anchor.CENTER;
            cfg.offsetX = cfg.offsetY = 0;
            c.push();
            c.translate(x0 + 12, zy);
            c.scale(k);
            Hud.render(c, cfg, Metrics.get(), (x1 - x0 - 24) / k, zh / k);
            c.pop();
            cfg.anchor = keep;
            cfg.offsetX = ox;
            cfg.offsetY = oy;
            c.endScissor();
        }
        lastRect = r;
    }

    private float[] lastRect = new float[4];

    private static void frame(Canvas c, float x0, float y0, float x1, float y1, int color) {
        Theme.rrect(c, x0, y0, x1, y0 + 0.75f, 0, color);
        Theme.rrect(c, x0, y1 - 0.75f, x1, y1, 0, color);
        Theme.rrect(c, x0, y0, x0 + 0.75f, y1, 0, color);
        Theme.rrect(c, x1 - 0.75f, y0, x1, y1, 0, color);
    }

    private static void sky(Canvas c, float x, float y, float w, float h) {
        c.gradient((int) x, (int) y, (int) (x + w), (int) (y + h * 0.62f), 0xFF5B8FD6, 0xFFB5D4F2);
        c.gradient((int) x, (int) (y + h * 0.62f), (int) (x + w), (int) (y + h), 0xFF6A9A44, 0xFF3E6228);
        Theme.rrect(c, x + w * 0.5f - 46 * (w / 480f), y + h - 12, x + w * 0.5f + 46 * (w / 480f), y + h - 3, 1, 0x80000000);
    }

    private void info(Canvas c, float x0, float x1) {
        infoScroll += (infoTarget - infoScroll) * 0.3f;
        float y = 14 - infoScroll, w = x1 - x0;
        List<String[]> blocks = new ArrayList<>();
        if (tab == Tab.HELPER) {
            blocks.add(new String[]{"Как это работает", "Мод следит только за серверами Astrum. Если подключение или ресурспак ломается, в углу появится вопрос. Нажмите «Да» — мод сам всё проверит и скажет, что сделать."});
            blocks.add(new String[]{"Клавиши", "HUD — " + Keybinds.hudName() + ", помощник — " + Keybinds.helperName() + ". Работают всегда: в игре, в меню, в инвентаре. Поменять можно в Настройки → Управление → Astrum Helper."});
            long at = KbSync.checkedAt();
            blocks.add(new String[]{"База решений", "Версия " + Kb.get().revision() + ", правил: " + Kb.get().issues().size() + (at == 0 ? ". С сервером ещё не связывались." : ". Сверена " + Math.max(0, (System.currentTimeMillis() - at) / 60000) + " мин назад.")});
        } else {
            blocks.add(new String[]{"Зачем отчёты", "Бот поддержки не видит ваш компьютер, а отчёт показывает, что именно сломалось. По ним мы чиним сервер, пак и мод — для всех сразу."});
            blocks.add(new String[]{"Код отчёта", "После отправки появится код из шести букв. Назовите его в тикете — и вас не будут просить описывать всё заново."});
            blocks.add(new String[]{"Проверьте сами", "В окне разбора есть кнопка «Что внутри?» — она показывает отчёт целиком до отправки."});
            int q = Outbox.queued();
            if (q > 0) blocks.add(new String[]{"Ждут отправки: " + q, "Уйдут сами, когда появится связь с приёмником."});
        }
        for (String[] b : blocks) {
            List<String> l = Theme.wrap(b[1], (int) ((w - 22) / 0.88f), 12);
            float h = 24 + l.size() * 10 + 7;
            Theme.rrect(c, x0, y, x1, y + h, 10, Theme.CARD);
            Theme.text(c, Theme.bold(b[0]), x0 + 11, y + 9, Theme.TEXT);
            float ty = y + 22;
            for (String s : l) {
                Theme.scaled(c, Theme.ui(s), x0 + 11, ty, 0.88f, 0xFFC7C7CC);
                ty += 10;
            }
            y += h + 8;
        }
        infoMax = Math.max(0, y + infoScroll - height);
        infoTarget = Math.max(0, Math.min(infoMax, infoTarget));
    }

    private float infoScroll, infoTarget, infoMax;

    // ---------- ввод

    @Override
    public boolean mouseDown(double mx, double my, int button, boolean shift) {
        if (editing != null) {
            boolean inside = Theme.in(mx, my, editing.x, editing.y, editing.x + editing.w, editing.y + editing.height);
            if (!inside || button != 1) stopEditing(true);
            if (!inside) return true;
        }
        if (popup != null) {
            if (popup.click(mx, my)) return true;
            popup = null;
            return true;
        }
        if (mx < sideW) {
            if (Theme.in(mx, my, 6, 33, sideW - 6, 55)) {
                hudSwitch.click(this, hudSwitch.x + hudSwitch.w - 12, my, 0, false);
                return true;
            }
            float ty = 66, step = tabStep();
            for (Tab t : Tab.values()) {
                if (my >= ty && my < ty + step - 2) {
                    tab(t);
                    return true;
                }
                ty += step;
            }
            if (resetMark && Theme.in(mx, my, 8, height - 88, sideW - 8, height - 74)) {
                boolean visible = Settings.get().hud.visible;
                Settings.get().hud = HudPresets.create(Settings.get().hud.base);
                Settings.get().hud.visible = visible;
                dirty = true;
                Sounds.play("reset");
                return true;
            }
            return send.click(mx, my) || check.click(mx, my) || done.click(mx, my) || true;
        }
        if (mx < listX1) {
            if (my < listY0 || my >= listY1) return true;
            if (mx >= listX1 - 8 && maxScroll() > 0) {
                draggingBar = true;
                return mouseDrag(mx, my);
            }
            for (Rows.Row r : tabs.get(tab)) {
                if (!Theme.in(mx, my, r.x, r.y, r.x + r.w, r.y + r.height)) continue;
                if (r.click(this, mx, my, button, shift)) {
                    active = r;
                    if (r.editing()) editing = r;
                }
                return true;
            }
            return true;
        }
        if (tab != Tab.HELPER && tab != Tab.REPORTS) {
            if (Theme.in(mx, my, sizeRow.x, sizeRow.y, sizeRow.x + sizeRow.w, sizeRow.y + sizeRow.height)) {
                if (sizeRow.click(this, mx, my, button, shift)) {
                    active = sizeRow;
                    if (sizeRow.editing()) editing = sizeRow;
                }
                return true;
            }
            float[] r = lastRect;
            float hx0 = pvX + r[0] * pvScale, hy0 = pvY + r[1] * pvScale, hx1 = pvX + r[2] * pvScale, hy1 = pvY + r[3] * pvScale;
            if (Theme.in(mx, my, hx0 - 3, hy0 - 3, hx1 + 3, hy1 + 3)) {
                draggingHud = true;
                grabX = (mx - hx0) / pvScale;
                grabY = (my - hy0) / pvScale;
                Sounds.play("click");
            }
        }
        return true;
    }

    @Override
    public boolean mouseDrag(double mx, double my) {
        if (popup != null) {
            popup.drag(mx, my);
            return true;
        }
        if (draggingBar) {
            float track = listY1 - listY0;
            scrollTarget = (float) Math.max(0, Math.min(maxScroll(), (my - listY0) / track * contentHeight() - track / 2));
            return true;
        }
        if (draggingHud) {
            dragHud(mx, my);
            return true;
        }
        if (active != null) active.drag(this, mx, my);
        return true;
    }

    /** Ближайший угол или край становится точкой привязки, остаток — отступом; у краёв HUD прилипает. */
    private void dragHud(double mx, double my) {
        HudConfig cfg = Settings.get().hud;
        float w = lastRect[2] - lastRect[0], h = lastRect[3] - lastRect[1];
        float x = (float) Math.max(0, Math.min(width - w, (mx - pvX) / pvScale - grabX));
        float y = (float) Math.max(0, Math.min(height - h, (my - pvY) / pvScale - grabY));
        float cx = (x + w / 2) / width, cy = (y + h / 2) / height;
        int col = cx < 0.36f ? 0 : cx > 0.64f ? 2 : 1, row = cy < 0.36f ? 0 : cy > 0.64f ? 2 : 1;
        HudConfig.Anchor a = HudConfig.Anchor.values()[row * 3 + col];
        float ax = a.fx() * (width - w), ay = a.fy() * (height - h);
        float ox = a.fx() == 1 ? ax - x : x - ax, oy = a.fy() == 1 ? ay - y : y - ay;
        if (Math.abs(ox) < 4) ox = 0;
        if (Math.abs(oy) < 4) oy = 0;
        cfg.anchor = a;
        cfg.offsetX = Math.round(ox);
        cfg.offsetY = Math.round(oy);
        dirty = true;
    }

    @Override
    public boolean mouseUp(double mx, double my, int button) {
        if (popup != null) popup.release();
        if (active != null) active.release();
        active = null;
        draggingBar = draggingHud = false;
        return true;
    }

    @Override
    public boolean scroll(double mx, double my, double v) {
        if (popup != null && popup.contains(mx, my)) return true;
        if (mx > listX1) {
            if (tab == Tab.HELPER || tab == Tab.REPORTS) infoTarget -= (float) (v * 26);
            else resize(v > 0 ? 1 : -1);
            return true;
        }
        scrollTarget = (float) Math.max(0, Math.min(maxScroll(), scrollTarget - v * 26));
        return true;
    }

    /** Колесо над предпросмотром меняет размер HUD. */
    private void resize(int dir) {
        HudConfig h = Settings.get().hud;
        float v = Math.max(0.4f, Math.min(3f, Math.round((h.scale + dir * 0.05f) * 20) / 20f));
        if (Math.abs(v - h.scale) < 0.001f) {
            Sounds.play("bump");
            return;
        }
        h.scale = v;
        Sounds.play("tick", 0.8f + v * 0.25f);
        changed(sizeRow);
    }

    @Override
    public boolean key(int key, boolean ctrl, boolean shift) {
        if (editing != null) {
            if (ctrl && key == Keys.A) editing.selectAll();
            else if (ctrl && key == Keys.C) Helper.platform().copy(editing.editText());
            else editing.keyPressed(this, key);
            if (!editing.editing()) editing = null;
            return true;
        }
        if (popup != null && key == Keys.ESCAPE) {
            popup = null;
            return true;
        }
        if (key == Keys.TAB) {
            Tab[] all = Tab.values();
            tab(all[(tab.ordinal() + (shift ? all.length - 1 : 1)) % all.length]);
            return true;
        }
        return false;
    }

    @Override
    public boolean chr(int cp) {
        return editing != null && editing.charTyped(this, cp);
    }
}
