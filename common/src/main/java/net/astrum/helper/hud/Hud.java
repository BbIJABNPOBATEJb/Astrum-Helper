package net.astrum.helper.hud;

import net.astrum.helper.Helper;
import net.astrum.helper.config.HudConfig;
import net.astrum.helper.config.Settings;
import net.astrum.helper.render.Canvas;
import net.astrum.helper.render.Colors;
import net.astrum.helper.ui.Sounds;
import net.astrum.helper.ui.Theme;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Рисует HUD производительности. Один и тот же код — в игре и в предпросмотре настроек. */
public final class Hud {

    /** Где HUD нарисован последний раз (в координатах экрана, куда рисовали). */
    private static float rx0, ry0, rx1, ry1;
    public static boolean suppressed;

    private Hud() {
    }

    public static void toggle() {
        HudConfig c = Settings.get().hud;
        c.visible = !c.visible;
        Sounds.play(c.visible ? "hud_on" : "hud_off");
        Settings.save();
    }

    // ---------- переезд показателей в предпросмотре

    private static final class Slot {
        private float x, y;
        private long at;
    }

    private static final Map<Object, Slot> SLOTS = new HashMap<>();
    private static HudConfig slotsFor;
    private static HudConfig.Layout slotsLayout;
    private static long slotsAt;
    private static Metric lit, bumped;
    private static int bumpDir;
    private static long litAt, bumpAt;

    /** Показатель только что сдвинули: подсветить, чтобы было видно какой. */
    public static void moved(Metric m) {
        lit = m;
        litAt = System.nanoTime();
        bumped = null;
    }

    /** Двигать дальше некуда: показатель упирается в край и отскакивает. */
    public static void bump(Metric m, int dir) {
        lit = bumped = m;
        litAt = bumpAt = System.nanoTime();
        bumpDir = dir;
    }

    /** 0…1…0 — насколько показатель сейчас вдавлен в край. */
    public static float bumpForce(Metric m) {
        if (m != bumped) return 0;
        float t = (System.nanoTime() - bumpAt) / 1e9f;
        if (t > 0.42f) return 0;
        return t < 0.07f ? t / 0.07f : (float) (Math.exp(-(t - 0.07f) * 13) * Math.cos((t - 0.07f) * 26));
    }

    public static int bumpDirection() {
        return bumpDir;
    }

    public static void renderOverlay(Canvas c, boolean inMenu) {
        HudConfig cfg = Settings.get().hud;
        if (!cfg.visible || suppressed || inMenu && !cfg.inMenus || cfg.hideWithF1 && !inMenu && Helper.platform().hudHidden()) return;
        Metrics m = Metrics.get();
        if (cachedSize == null || cachedRevision != m.revision || cachedFor != cfg || System.currentTimeMillis() - cachedAt > 2500) {
            cachedSize = content(new Draw(cfg, m), cfg);
            cachedRevision = m.revision;
            cachedFor = cfg;
            cachedAt = System.currentTimeMillis();
        }
        render(c, cfg, m, c.width(), c.height(), cachedSize);
    }

    private static float[] cachedSize;
    private static int cachedRevision;
    private static HudConfig cachedFor;
    private static long cachedAt;

    /** Настройки поменялись: размер нужно пересчитать. */
    public static void invalidate() {
        cachedSize = null;
    }

    public static float[] rect() {
        return new float[]{rx0, ry0, rx1, ry1};
    }

    private static float[] content(Draw d, HudConfig cfg) {
        return switch (cfg.layout) {
            case CARD -> d.card(null);
            case AFTERBURNER -> d.afterburner(null);
            case LINE -> d.line(null);
            case TILES -> d.tiles(null);
        };
    }

    /** Размер HUD вместе с полями. */
    public static float[] size(HudConfig cfg, Metrics m) {
        float[] s = content(new Draw(cfg, m), cfg);
        return new float[]{(s[0] + cfg.padding * 2) * cfg.scale, (s[1] + cfg.padding * 2) * cfg.scale};
    }

    public static void render(Canvas c, HudConfig cfg, Metrics m, float screenW, float screenH) {
        render(c, cfg, m, screenW, screenH, content(new Draw(cfg, m), cfg));
    }

    private static void render(Canvas c, HudConfig cfg, Metrics m, float screenW, float screenH, float[] size) {
        if (cfg.metrics.isEmpty() && !cfg.graph) return;
        Draw d = new Draw(cfg, m);
        float p = cfg.padding;
        float w = (size[0] + p * 2) * cfg.scale, h = (size[1] + p * 2) * cfg.scale;
        float fx = cfg.anchor.fx(), fy = cfg.anchor.fy();
        float x = fx * (screenW - w) + (fx == 1 ? -cfg.offsetX : cfg.offsetX);
        float y = fy * (screenH - h) + (fy == 1 ? -cfg.offsetY : cfg.offsetY);
        x = Math.max(0, Math.min(screenW - w, x));
        y = Math.max(0, Math.min(screenH - h, y));
        rx0 = x;
        ry0 = y;
        rx1 = x + w;
        ry1 = y + h;
        c.push();
        c.translate(Theme.snap(x), Theme.snap(y));
        c.scale(cfg.scale);
        float bw = size[0] + p * 2, bh = size[1] + p * 2;
        if (cfg.layout != HudConfig.Layout.TILES) {
            if ((cfg.border >>> 24) != 0) Theme.rrect(c, -0.5f, -0.5f, bw + 0.5f, bh + 0.5f, cfg.radius + 0.5f, cfg.border);
            Theme.rrect(c, 0, 0, bw, bh, cfg.radius, cfg.background);
        }
        c.translate(p, p);
        switch (cfg.layout) {
            case CARD -> d.card(c);
            case AFTERBURNER -> d.afterburner(c);
            case LINE -> d.line(c);
            case TILES -> d.tiles(c);
        }
        c.pop();
    }

    private record Wide(String text, long until) {
    }

    /** Ширины текстов по шрифтам; после смены паков шрифт мог поменяться, поэтому время от времени забываются. */
    @SuppressWarnings("unchecked")
    private static final Map<String, Float>[] WIDTHS = new Map[HudConfig.FontKind.values().length * 2];
    private static long widthsAt;

    static {
        for (int i = 0; i < WIDTHS.length; i++) WIDTHS[i] = new HashMap<>();
    }

    private static void freshWidths() {
        long now = System.currentTimeMillis();
        if (now - widthsAt < 5000) return;
        widthsAt = now;
        for (Map<String, Float> m : WIDTHS) m.clear();
    }

    private static final Map<Metric, Wide> WIDE = new EnumMap<>(Metric.class);

    private static final class Draw {

        private final HudConfig cfg;
        private final Metrics m;
        private final Font font = Theme.font();
        private final boolean live;

        Draw(HudConfig cfg, Metrics m) {
            this.cfg = cfg;
            this.m = m;
            freshWidths();
            live = suppressed && cfg == Settings.get().hud;
        }

        /** Где показатель сейчас: после смены порядка он плавно едет на новое место. */
        private float[] place(Object key, float x, float y) {
            if (!live) return new float[]{x, y};
            long now = System.nanoTime();
            if (slotsFor != cfg || slotsLayout != cfg.layout || now - slotsAt > 600_000_000L) {
                SLOTS.clear();
                slotsFor = cfg;
                slotsLayout = cfg.layout;
            }
            slotsAt = now;
            Slot s = SLOTS.get(key);
            if (s == null) {
                SLOTS.put(key, s = new Slot());
                s.x = x;
                s.y = y;
            } else {
                float k = 1 - (float) Math.exp(-Math.min(0.1f, (now - s.at) / 1e9f) * 13);
                s.x += (x - s.x) * k;
                s.y += (y - s.y) * k;
            }
            s.at = now;
            float f = key instanceof Metric mt ? bumpForce(mt) * bumpDir * 4 : 0;
            boolean side = cfg.layout == HudConfig.Layout.LINE || cfg.layout == HudConfig.Layout.TILES;
            return new float[]{s.x + (side ? f : 0), s.y + (side ? 0 : f)};
        }

        /** Подсветка сдвинутого показателя и «стенка», в которую он упёрся. */
        private void mark(Canvas c, Metric mt, float x0, float y0, float x1, float y1) {
            if (!live || mt != lit) return;
            float a = 1 - (System.nanoTime() - litAt) / 1.1e9f;
            if (a <= 0) return;
            int col = mt == bumped ? cfg.badColor : mt.group.color(cfg);
            Theme.rrect(c, x0 - 2.5f, y0 - 1.2f, x1 + 2.5f, y1 + 0.8f, 3, Colors.alpha(col, 0.30f * Math.min(1, a * 1.6f)));
            if (mt != bumped) return;
            // Стенка стоит на месте, показатель в неё въезжает и отскакивает.
            float wall = Math.min(1, a * 1.8f), f = bumpForce(mt) * bumpDir * 4;
            if (cfg.layout == HudConfig.Layout.LINE || cfg.layout == HudConfig.Layout.TILES) {
                float x = bumpDir < 0 ? x0 - f - 7.5f : x1 - f + 6.5f;
                Theme.rrect(c, x, y0 - 2, x + 1, y1 + 2, 0.5f, Colors.alpha(cfg.badColor, wall));
            } else {
                float y = bumpDir < 0 ? y0 - f - 6.2f : y1 - f + 4.9f;
                Theme.rrect(c, x0 - 2, y, x1 + 2, y + 1, 0.5f, Colors.alpha(cfg.badColor, wall));
            }
        }

        private Component comp(String s, boolean bold) {
            return switch (cfg.font) {
                case INTER -> bold ? Theme.bold(s) : Theme.ui(s);
                case BOLD -> Theme.bold(s);
                case MINECRAFT -> net.astrum.helper.compat.Mc.literal(s);
            };
        }

        private float width(String s, boolean bold, float k) {
            if (s.isEmpty()) return 0;
            Map<String, Float> cache = WIDTHS[cfg.font.ordinal() * 2 + (bold ? 1 : 0)];
            Float w = cache.get(s);
            if (w == null) {
                if (cache.size() > 800) cache.clear();
                cache.put(s, w = (float) font.width(comp(s, bold)));
            }
            return w * k;
        }

        private void text(Canvas c, String s, float x, float y, float k, int color, boolean bold) {
            c.push();
            c.translate(x, y);
            c.scale(k);
            c.text(font, comp(s, bold), 0, 0, color, cfg.textShadow);
            c.pop();
        }

        private static String zeros(String s) {
            StringBuilder sb = new StringBuilder();
            for (char ch : s.toCharArray()) sb.append(Character.isDigit(ch) ? '0' : ch);
            return sb.toString();
        }

        /**
         * Место под число. HUD не должен дёргаться, когда знаков становится больше или меньше: место постоянное,
         * а если число всё-таки не влезло, то расширяется сразу, а сужается только через полминуты.
         */
        private float room(Metric mt, boolean wide, float k) {
            float base = width(mt.room(m, wide), true, k);
            String now = zeros(m.value(mt).text());
            float need = width(now, true, k);
            Wide w = WIDE.get(mt);
            long t = System.currentTimeMillis();
            if (need > base && (w == null || t > w.until || now.length() >= w.text.length())) WIDE.put(mt, w = new Wide(now, t + 30_000));
            if (w != null && t <= w.until) base = Math.max(base, width(w.text, true, k));
            return Math.max(base, need);
        }

        private String unit(Metric mt) {
            return cfg.units ? mt.unit() : "";
        }

        private float unitRoom(Metric mt, float gap, float k) {
            String u = unit(mt);
            return u.isEmpty() ? 0 : gap + width(u, false, k);
        }

        private int color(Metric.Value v, Metric mt) {
            if (!cfg.colorByValue || v.bad() < 0) return cfg.valueColor;
            if (v.bad() <= 0.001f) return mt == Metric.FPS || mt == Metric.PING ? cfg.goodColor : cfg.valueColor;
            return v.bad() < 0.5f ? Colors.mix(cfg.valueColor, cfg.warnColor, v.bad() * 2) : Colors.mix(cfg.warnColor, cfg.badColor, (v.bad() - 0.5f) * 2);
        }

        // ---------- карточка

        float[] card(Canvas c) {
            float y = 0, w = cfg.graph ? cfg.graphWidth : 60;
            boolean head = cfg.has(Metric.FPS);
            List<Metric> rows = new ArrayList<>(), small = new ArrayList<>();
            for (Metric x : cfg.metrics) {
                if (head && x == Metric.FPS) continue;
                (head && HudConfig.small(x) ? small : rows).add(x);
            }
            float lw = 0, vw = 0;
            for (Metric r : rows) {
                lw = Math.max(lw, width(r.label, false, 0.9f));
                vw = Math.max(vw, room(r, true, 0.9f) + unitRoom(r, 2.5f, 0.7f));
            }
            w = Math.max(w, lw + vw + 16);
            float fpsW = 0, sLabel = 0, sValue = 0, sUnit = 0;
            if (head) {
                fpsW = room(Metric.FPS, false, 2f);
                for (Metric s : small) {
                    sLabel = Math.max(sLabel, width(s.label, false, 0.7f));
                    sValue = Math.max(sValue, room(s, false, 0.8f));
                    sUnit = Math.max(sUnit, unitRoom(s, 2, 0.62f));
                }
                w = Math.max(w, fpsW + 3 + width("FPS", false, 0.75f) + (small.isEmpty() ? 0 : sLabel + 4 + sValue + sUnit + 12));
            }
            if (head) {
                if (c != null) {
                    Metric.Value v = m.value(Metric.FPS);
                    float[] at = place(Metric.FPS, 0, 0);
                    mark(c, Metric.FPS, at[0], at[1], at[0] + fpsW + 3 + width("FPS", false, 0.75f), at[1] + 15);
                    text(c, v.text(), at[0] + fpsW - width(v.text(), true, 2f), at[1] - 1, 2f, cfg.colorByValue && v.bad() > 0.02f ? color(v, Metric.FPS) : cfg.fpsColor, true);
                    text(c, "FPS", at[0] + fpsW + 3, at[1] + 8.5f, 0.75f, cfg.labelColor, false);
                    float sy = small.size() == 1 ? 8 : small.size() == 2 ? 1.5f : -1.5f;
                    for (Metric s : small) {
                        Metric.Value sv = m.value(s);
                        float[] p = place(s, w, sy);
                        float ux = p[0] - sUnit, vx = ux - sValue;
                        mark(c, s, vx - 4 - sLabel, p[1], p[0], p[1] + 7);
                        if (!unit(s).isEmpty()) text(c, unit(s), ux + 2, p[1] + 1.4f, 0.62f, cfg.labelColor, false);
                        text(c, sv.text(), ux - width(sv.text(), true, 0.8f), p[1], 0.8f, color(sv, s), true);
                        text(c, s.label, vx - 4 - width(s.label, false, 0.7f), p[1] + 0.8f, 0.7f, cfg.labelColor, false);
                        sy += 8f;
                    }
                }
                y += small.size() >= 3 ? 23 : 18;
            }
            if (cfg.graph) {
                if (c != null) graph(c, 0, y + 1, w, cfg.graphHeight);
                y += cfg.graphHeight + 5;
            }
            float row = 9 + cfg.rowGap;
            for (Metric r : rows) {
                if (c != null) {
                    Metric.Value v = m.value(r);
                    float[] p = place(r, 0, y);
                    float ry = p[1], right = w - unitRoom(r, 2.5f, 0.7f);
                    mark(c, r, 0, ry, w, ry + 9);
                    Theme.rrect(c, 0, ry + 2.2f, 2, ry + 7.2f, 1, r.group.color(cfg));
                    text(c, r.label, 5, ry + 0.4f, 0.9f, cfg.labelColor, false);
                    if (!unit(r).isEmpty()) text(c, unit(r), right + 2.5f, ry + 1.8f, 0.7f, cfg.labelColor, false);
                    text(c, v.text(), right - width(v.text(), true, 0.9f), ry + 0.4f, 0.9f, color(v, r), true);
                }
                y += row;
            }
            return new float[]{w, Math.max(0, y - (rows.isEmpty() ? 4 : cfg.rowGap))};
        }

        // ---------- как MSI Afterburner

        float[] afterburner(Canvas c) {
            Map<Metric.Group, List<Metric>> groups = new LinkedHashMap<>();
            for (Metric x : cfg.metrics) groups.computeIfAbsent(x.group, k -> new ArrayList<>()).add(x);
            float labelW = 0;
            for (Metric.Group g : groups.keySet()) labelW = Math.max(labelW, width(title(g), true, 1f));
            labelW += 7;
            List<Float> cols = new ArrayList<>();
            for (List<Metric> list : groups.values()) {
                for (int i = 0; i < list.size(); i++) {
                    float w = cellWidth(list.get(i));
                    if (i < cols.size()) cols.set(i, Math.max(cols.get(i), w));
                    else cols.add(w);
                }
            }
            float y = 0, w = labelW;
            for (float x : cols) w += x + 8;
            float row = 9 + cfg.rowGap;
            for (Map.Entry<Metric.Group, List<Metric>> e : groups.entrySet()) {
                int col = e.getKey().color(cfg);
                if (c != null) {
                    text(c, title(e.getKey()), 0, place(e.getKey(), 0, y)[1], 1f, col, true);
                    float x = labelW;
                    for (int i = 0; i < e.getValue().size(); i++) {
                        Metric mt = e.getValue().get(i);
                        Metric.Value v = m.value(mt);
                        String sub = sub(mt);
                        float vw = width(v.text(), true, 1f);
                        // Числа выравниваются по правому краю колонки, единицы — сразу за ними, на постоянном месте.
                        float[] at = place(mt, x, y);
                        float ux = at[0] + cols.get(i) - suffixWidth(mt), ry = at[1];
                        mark(c, mt, at[0], ry, at[0] + cols.get(i), ry + 9);
                        int vc = cfg.colorByValue ? color(v, mt) : col;
                        text(c, v.text(), ux - vw, ry, 1f, vc, true);
                        ux += 1.5f;
                        if (!unit(mt).isEmpty()) {
                            text(c, unit(mt), ux, ry - 0.2f, 0.68f, vc, false);
                            ux += width(unit(mt), false, 0.68f) + 1.5f;
                        }
                        if (!sub.isEmpty()) text(c, sub, ux, ry + 3.2f, 0.58f, cfg.labelColor, false);
                        x += cols.get(i) + 8;
                    }
                }
                y += row;
            }
            if (cfg.graph) {
                float gw = Math.max(cfg.graphWidth, Math.min(w, cfg.graphWidth));
                w = Math.max(w, gw);
                if (c != null) graph(c, 0, y + 2, gw, cfg.graphHeight);
                y += cfg.graphHeight + 4;
            }
            return new float[]{w - 8 * (cols.isEmpty() ? 0 : 1), Math.max(0, y - cfg.rowGap)};
        }

        private String title(Metric.Group g) {
            return switch (g) {
                case FPS -> "FPS";
                case MEM -> "MEM";
                case NET -> "NET";
                case OTHER -> "TIME";
                default -> g.title;
            };
        }

        /** Подпись к числу, когда в группе их несколько. */
        private String sub(Metric x) {
            return switch (x) {
                case LOW1 -> "1%";
                case LOW01 -> "0.1%";
                case CPU_GAME -> "игра";
                case RAM -> "RAM";
                case HEAP -> "Java";
                case ALLOC -> "мусор";
                case GC -> "GC";
                case JITTER -> "±";
                case TPS -> "TPS";
                case SILENCE -> "тишина";
                default -> "";
            };
        }

        private float suffixWidth(Metric mt) {
            float w = unitRoom(mt, 1.5f, 0.68f);
            if (!sub(mt).isEmpty()) w += 1.5f + width(sub(mt), false, 0.58f);
            return w;
        }

        private float cellWidth(Metric mt) {
            return room(mt, true, 1f) + suffixWidth(mt);
        }

        // ---------- строка

        float[] line(Canvas c) {
            float x = 0, h = 9;
            boolean first = true;
            for (Metric mt : cfg.metrics) {
                Metric.Value v = m.value(mt);
                if (!first) {
                    if (c != null) Theme.circle(c, x + 5, 4.6f, 1f, Colors.alpha(cfg.labelColor, 0.6f));
                    x += 10;
                }
                first = false;
                boolean own = mt == Metric.FPS || mt == Metric.CLOCK || mt == Metric.FRAME;
                float lw = own ? 0 : width(mt.label, false, 0.85f) + 3, vw = room(mt, false, 0.95f), uw = unitRoom(mt, 1.5f, 0.7f);
                if (c != null) {
                    float px = place(mt, x, 0)[0];
                    mark(c, mt, px, 0, px + lw + vw + uw, 9);
                    if (!own) text(c, mt.label, px, 0.8f, 0.85f, mt.group.color(cfg), false);
                    text(c, v.text(), px + lw + vw - width(v.text(), true, 0.95f), 0.3f, 0.95f, mt == Metric.FPS && !(v.bad() > 0.02f && cfg.colorByValue) ? cfg.fpsColor : color(v, mt), true);
                    if (!unit(mt).isEmpty()) text(c, unit(mt), px + lw + vw + 1.5f, 1.9f, 0.7f, cfg.labelColor, false);
                }
                x += lw + vw + uw;
            }
            if (cfg.graph) {
                float gh = Math.min(cfg.graphHeight, 14);
                if (c != null) graph(c, x + 8, (9 - gh) / 2f, cfg.graphWidth * 0.6f, gh);
                x += 8 + cfg.graphWidth * 0.6f;
                h = Math.max(h, gh);
            }
            return new float[]{x, h};
        }

        // ---------- плитки

        float[] tiles(Canvas c) {
            int n = cfg.metrics.size();
            int cols = n <= 3 ? Math.max(1, n) : n <= 8 ? 2 : 3;
            float tw = 58, th = cfg.sparklines ? 34 : 24, gap = 3 + cfg.rowGap * 0.5f;
            for (Metric mt : cfg.metrics) tw = Math.max(tw, room(mt, false, 1.35f) + unitRoom(mt, 2.5f, 0.7f) + 12);
            int i = 0;
            for (Metric mt : cfg.metrics) {
                if (c != null) {
                    Metric.Value v = m.value(mt);
                    float[] at = place(mt, (i % cols) * (tw + gap) - cfg.padding, (i / cols) * (th + gap) - cfg.padding);
                    float x = at[0], y = at[1], vw = room(mt, false, 1.35f);
                    if ((cfg.border >>> 24) != 0) Theme.rrect(c, x - 0.5f, y - 0.5f, x + tw + 0.5f, y + th + 0.5f, cfg.radius + 0.5f, cfg.border);
                    Theme.rrect(c, x, y, x + tw, y + th, cfg.radius, cfg.background);
                    mark(c, mt, x + 3, y + 2, x + tw - 3, y + th - 2);
                    int gc = mt.group.color(cfg);
                    Theme.circle(c, x + 8, y + 7.5f, 1.8f, gc);
                    text(c, mt.label, x + 12, y + 4, 0.72f, cfg.labelColor, false);
                    text(c, v.text(), x + 6, y + 10.5f, 1.35f, color(v, mt), true);
                    text(c, unit(mt), x + 6 + vw + 2.5f, y + 15.5f, 0.7f, cfg.labelColor, false);
                    if (cfg.sparklines) spark(c, mt == Metric.FRAME ? null : m.history(mt, 40), x + 6, y + 24, tw - 12, 6.5f, gc);
                }
                i++;
            }
            int rows = (n + cols - 1) / cols;
            return new float[]{cols * tw + (cols - 1) * gap - cfg.padding * 2, Math.max(0, rows * th + (rows - 1) * gap - cfg.padding * 2)};
        }

        private void spark(Canvas c, float[] h, float x, float y, float w, float hgt, int color) {
            if (h == null) {
                h = new Graph(cfg).history(40);
            }
            float min = Float.MAX_VALUE, max = -Float.MAX_VALUE;
            for (float v : h) {
                if (Float.isNaN(v)) continue;
                min = Math.min(min, v);
                max = Math.max(max, v);
            }
            if (max < min) return;
            if (max - min < Math.max(1, Math.abs(max) * 0.08f)) {
                float mid = (max + min) / 2, half = Math.max(1, Math.abs(max) * 0.08f) / 2;
                min = mid - half;
                max = mid + half;
            }
            plot(c, h, x, y, w, hgt, min, max, color, HudConfig.GraphStyle.AREA);
        }

        // ---------- график времени кадра

        private void graph(Canvas c, float x, float y, float w, float h) {
            new Graph(cfg).draw(c, x, y, w, h);
        }

        /**
         * Рисует в физических пикселях; соседние столбцы одной высоты и цвета сливаются в один прямоугольник,
         * поэтому ровный график стоит всего нескольких прямоугольников.
         */
        private void plot(Canvas c, float[] v, float x, float y, float w, float h, float min, float max, int color, HudConfig.GraphStyle style) {
            float px = Math.max(0.5f, c.poseScale() * Theme.guiScale());
            int pw = Math.max(1, Math.round(w * px)), ph = Math.max(1, Math.round(h * px)), n = v.length;
            int cols = Math.min(pw, style == HudConfig.GraphStyle.BARS ? n : Math.min(n * 2, 200));
            int thick = Math.max(1, Math.round(px * 0.5f));
            boolean heat = cfg.colorByValue && min == 0 && color == cfg.fpsColor;
            boolean bars = style == HudConfig.GraphStyle.BARS, area = style == HudConfig.GraphStyle.AREA;
            c.push();
            c.translate(x, y);
            c.scale(1f / px);
            int runStart = -1, runY = 0, runColor = 0, prevY = -1;
            int[] q = new int[(cols + 2) * 15];
            int k = 0;
            for (int i = 0; i <= cols; i++) {
                int yy = -1, col = 0;
                if (i < cols) {
                    float t = i * (n - 1f) / Math.max(1, cols - 1);
                    int a = (int) t;
                    float va = v[a], vb = v[Math.min(n - 1, a + 1)];
                    if (!Float.isNaN(va) && !Float.isNaN(vb)) {
                        float val = bars ? va : va + (vb - va) * (t - a);
                        yy = ph - Math.round(ph * Math.max(0, Math.min(1, (val - min) / (max - min))));
                        // Цвет — с шагом, чтобы дрожание в доли миллисекунды не дробило график.
                        col = heat ? heat(Math.round(val / 3f) * 3f) : color;
                    }
                }
                if (runStart >= 0 && (yy != runY || col != runColor)) {
                    int x0 = runStart * pw / cols, x1 = i * pw / cols;
                    if (bars) {
                        k = quad(q, k, x0, runY, x1, ph, Colors.alpha(runColor, 0.75f));
                    } else {
                        if (area) k = quad(q, k, x0, runY, x1, ph, Colors.alpha(runColor, 0.16f));
                        int top = runY, bottom = runY + thick;
                        if (prevY >= 0 && prevY != runY) k = quad(q, k, x0, Math.min(prevY, top), x0 + thick, Math.max(prevY + thick, bottom), runColor);
                        k = quad(q, k, x0, top, x1, bottom, runColor);
                    }
                    prevY = runY;
                    runStart = -1;
                }
                if (yy < 0) prevY = -1;
                else if (runStart < 0) {
                    runStart = i;
                    runY = yy;
                    runColor = col;
                }
            }
            c.quads(q, k, pw, ph + thick);
            c.pop();
        }

        private static int quad(int[] q, int k, int x0, int y0, int x1, int y1, int color) {
            if (x1 <= x0 || y1 <= y0) return k;
            int i = k * 5;
            q[i] = x0;
            q[i + 1] = y0;
            q[i + 2] = x1;
            q[i + 3] = y1;
            q[i + 4] = color;
            return k + 1;
        }

        private int heat(float ms) {
            if (ms < 18) return cfg.fpsColor;
            if (ms < 40) return Colors.mix(cfg.fpsColor, cfg.warnColor, (ms - 18) / 22f);
            return Colors.mix(cfg.warnColor, cfg.badColor, Math.min(1, (ms - 40) / 60f));
        }
    }
}
