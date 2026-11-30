package net.astrum.helper.config;

import net.astrum.helper.hud.Metric;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/** Вид и состав HUD производительности. */
public class HudConfig {

    public enum Layout implements Labeled {
        CARD("Карточка"), AFTERBURNER("Как Afterburner"), LINE("Строка"), TILES("Плитки");

        private final String label;

        Layout(String label) {
            this.label = label;
        }

        @Override
        public String label() {
            return label;
        }
    }

    public enum Anchor implements Labeled {
        TOP_LEFT("Слева вверху"), TOP("Сверху"), TOP_RIGHT("Справа вверху"),
        LEFT("Слева"), CENTER("По центру"), RIGHT("Справа"),
        BOTTOM_LEFT("Слева внизу"), BOTTOM("Снизу"), BOTTOM_RIGHT("Справа внизу");

        private final String label;

        Anchor(String label) {
            this.label = label;
        }

        @Override
        public String label() {
            return label;
        }

        public float fx() {
            return (ordinal() % 3) / 2f;
        }

        public float fy() {
            return (ordinal() / 3) / 2f;
        }
    }

    public enum FontKind implements Labeled {
        INTER("Гладкий"), BOLD("Гладкий жирный"), MINECRAFT("Minecraft");

        private final String label;

        FontKind(String label) {
            this.label = label;
        }

        @Override
        public String label() {
            return label;
        }
    }

    public enum GraphStyle implements Labeled {
        LINE("Линия"), AREA("Линия с заливкой"), BARS("Столбики");

        private final String label;

        GraphStyle(String label) {
            this.label = label;
        }

        @Override
        public String label() {
            return label;
        }
    }

    public String base = "card";

    public boolean visible;
    public boolean inMenus = true;
    public boolean hideWithF1 = true;

    public Layout layout = Layout.CARD;
    public Anchor anchor = Anchor.TOP_LEFT;
    public float offsetX = 6;
    public float offsetY = 6;
    public float scale = 1f;
    public float rowGap = 2;
    public float padding = 7;
    public float radius = 9;

    public FontKind font = FontKind.INTER;
    public boolean textShadow;
    public boolean units = true;
    public boolean colorByValue = true;

    public int background = 0xC8101014;
    public int border = 0x22FFFFFF;
    public int labelColor = 0xFF8E8E93;
    public int valueColor = 0xFFF5F5F7;
    public int fpsColor = 0xFF30D158;
    public int cpuColor = 0xFF64D2FF;
    public int gpuColor = 0xFFBF5AF2;
    public int memColor = 0xFFFF9F0A;
    public int netColor = 0xFF0A84FF;
    public int goodColor = 0xFF30D158;
    public int warnColor = 0xFFFFD60A;
    public int badColor = 0xFFFF453A;

    public float updateMs = 500;
    public float lowWindow = 20;

    public boolean graph = true;
    public GraphStyle graphStyle = GraphStyle.AREA;
    public float graphWidth = 110;
    public float graphHeight = 26;
    public float graphSeconds = 5;
    /** Верх графика в мс; 0 — подбирается сам. */
    public float graphMax = 0;
    public boolean graphTarget = true;
    public boolean sparklines = true;

    /** Показатели по порядку. */
    public List<Metric> metrics = new ArrayList<>(List.of(Metric.FPS, Metric.FRAME, Metric.LOW1, Metric.CPU, Metric.GPU, Metric.GPU_TEMP,
            Metric.RAM, Metric.HEAP, Metric.PING));

    public boolean has(Metric m) {
        return metrics.contains(m);
    }

    public void set(Metric m, boolean on) {
        if (!on) {
            metrics.remove(m);
            return;
        }
        if (has(m)) return;
        // Новый показатель встаёт на своё обычное место, чтобы группы не рассыпались.
        int at = metrics.size();
        for (int i = 0; i < metrics.size(); i++) {
            if (metrics.get(i).ordinal() > m.ordinal()) {
                at = i;
                break;
            }
        }
        metrics.add(at, m);
    }

    public void move(Metric m, int dir) {
        int i = metrics.indexOf(m), j = i + dir;
        if (i < 0 || j < 0 || j >= metrics.size()) return;
        metrics.set(i, metrics.get(j));
        metrics.set(j, m);
    }

    void fix() {
        HudConfig d = new HudConfig();
        if (layout == null) layout = d.layout;
        if (anchor == null) anchor = d.anchor;
        if (font == null) font = d.font;
        if (graphStyle == null) graphStyle = d.graphStyle;
        if (metrics == null) metrics = d.metrics;
        Set<Metric> seen = EnumSet.noneOf(Metric.class);
        List<Metric> clean = new ArrayList<>();
        for (Metric m : metrics) if (m != null && seen.add(m)) clean.add(m);
        metrics = clean;
        if (base == null || !HudPresets.ids().contains(base)) base = "card";
        scale = clamp(scale, 0.4f, 3f);
        updateMs = clamp(updateMs, 100, 2000);
        lowWindow = clamp(lowWindow, 3, 60);
        graphSeconds = clamp(graphSeconds, 1, 20);
        graphWidth = clamp(graphWidth, 40, 300);
        graphHeight = clamp(graphHeight, 10, 100);
    }

    private static float clamp(float v, float a, float b) {
        return Float.isNaN(v) ? a : Math.max(a, Math.min(b, v));
    }
}
