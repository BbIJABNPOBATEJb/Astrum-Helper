package net.astrum.helper.config;

import net.astrum.helper.hud.Metric;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/** Готовые виды HUD. */
public final class HudPresets {

    public record Preset(String id, String name, String hint, Consumer<HudConfig> apply) {
    }

    private static final Map<String, Preset> ALL = new LinkedHashMap<>();

    static {
        add("card", "Карточка", "Тёмная карточка с графиком кадров", c -> {
        });
        add("afterburner", "Afterburner", "Классика: цветные группы строками", c -> {
            c.layout = HudConfig.Layout.AFTERBURNER;
            c.font = HudConfig.FontKind.BOLD;
            c.background = 0x00000000;
            c.border = 0;
            c.padding = 2;
            c.radius = 0;
            c.textShadow = true;
            c.gpuColor = 0xFF8CE046;
            c.cpuColor = 0xFF3FC1FF;
            c.memColor = 0xFFFFB13C;
            c.fpsColor = 0xFFFF6B2C;
            c.netColor = 0xFFE05CFF;
            c.labelColor = 0xFFFFFFFF;
            c.colorByValue = false;
            c.graphStyle = HudConfig.GraphStyle.LINE;
            c.graphWidth = 130;
            c.metrics = new ArrayList<>(List.of(Metric.FPS, Metric.LOW1, Metric.LOW01, Metric.FRAME, Metric.CPU, Metric.CPU_CLOCK, Metric.CPU_GAME,
                    Metric.GPU, Metric.GPU_TEMP, Metric.GPU_CLOCK, Metric.VRAM, Metric.RAM, Metric.HEAP, Metric.PING, Metric.TPS));
        });
        add("line", "Строка", "Одна строка, почти не мешает", c -> {
            c.layout = HudConfig.Layout.LINE;
            c.anchor = HudConfig.Anchor.TOP;
            c.offsetX = 0;
            c.offsetY = 4;
            c.padding = 5;
            c.radius = 9;
            c.graph = false;
            c.background = 0xB0101014;
            c.metrics = new ArrayList<>(List.of(Metric.FPS, Metric.FRAME, Metric.CPU, Metric.GPU, Metric.HEAP, Metric.PING));
        });
        add("tiles", "Плитки", "Крупные числа и маленькие графики", c -> {
            c.layout = HudConfig.Layout.TILES;
            c.padding = 6;
            c.radius = 8;
            c.graph = false;
            c.metrics = new ArrayList<>(List.of(Metric.FPS, Metric.FRAME, Metric.CPU, Metric.GPU, Metric.HEAP, Metric.PING));
        });
        add("mini", "Мини", "Только FPS и пинг", c -> {
            c.layout = HudConfig.Layout.LINE;
            c.anchor = HudConfig.Anchor.TOP_RIGHT;
            c.offsetX = 4;
            c.offsetY = 4;
            c.padding = 4;
            c.graph = false;
            c.font = HudConfig.FontKind.BOLD;
            c.background = 0x80101014;
            c.border = 0;
            c.metrics = new ArrayList<>(List.of(Metric.FPS, Metric.PING));
        });
        add("pixel", "Пиксельный", "Шрифт Minecraft без фона", c -> {
            c.layout = HudConfig.Layout.AFTERBURNER;
            c.font = HudConfig.FontKind.MINECRAFT;
            c.background = 0x00000000;
            c.border = 0;
            c.padding = 1;
            c.radius = 0;
            c.textShadow = true;
            c.labelColor = 0xFFFFFFFF;
            c.graphMotion = HudConfig.GraphMotion.BARS;
            c.metrics = new ArrayList<>(List.of(Metric.FPS, Metric.LOW1, Metric.FRAME, Metric.CPU, Metric.GPU, Metric.HEAP, Metric.PING, Metric.TPS));
        });
        add("lab", "Всё сразу", "Все показатели в карточке", c -> {
            c.scale = 0.8f;
            c.graphWidth = 150;
            c.graphHeight = 34;
            c.graphSeconds = 8;
            c.metrics = new ArrayList<>(List.of(Metric.values()));
        });
        add("glass", "Стекло", "Светлая прозрачная карточка", c -> {
            c.background = 0x30FFFFFF;
            c.border = 0x50FFFFFF;
            c.labelColor = 0xE0FFFFFF;
            c.valueColor = 0xFFFFFFFF;
            c.textShadow = true;
            c.graphStyle = HudConfig.GraphStyle.LINE;
            c.fpsColor = 0xFFFFFFFF;
            c.colorByValue = false;
        });
    }

    private HudPresets() {
    }

    private static void add(String id, String name, String hint, Consumer<HudConfig> apply) {
        ALL.put(id, new Preset(id, name, hint, apply));
    }

    public static List<String> ids() {
        return new ArrayList<>(ALL.keySet());
    }

    public static Preset preset(String id) {
        return ALL.get(id);
    }

    public static HudConfig create(String id) {
        HudConfig c = new HudConfig();
        Preset p = ALL.getOrDefault(id, ALL.get("card"));
        c.base = p.id();
        p.apply().accept(c);
        return c;
    }
}
