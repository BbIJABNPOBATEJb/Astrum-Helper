package net.astrum.helper.hud;

import net.astrum.helper.config.HudConfig;

import java.util.Locale;

/** Показатели HUD. */
public enum Metric {

    FPS(Group.FPS, "FPS", "Кадров в секунду"),
    LOW1(Group.FPS, "1%", "1% low: средний FPS самых медленных кадров"),
    LOW01(Group.FPS, "0.1%", "0.1% low: FPS самых тяжёлых подвисаний"),
    FRAME(Group.FPS, "Кадр", "Время кадра, мс"),
    CPU(Group.CPU, "CPU", "Нагрузка процессора"),
    CPU_GAME(Group.CPU, "CPU игры", "Сколько процессора занимает игра"),
    CPU_CLOCK(Group.CPU, "CPU част.", "Частота процессора"),
    GPU(Group.GPU, "GPU", "Нагрузка видеокарты"),
    GPU_TEMP(Group.GPU, "GPU темп.", "Температура видеокарты (NVIDIA)"),
    GPU_CLOCK(Group.GPU, "GPU част.", "Частота видеокарты (NVIDIA)"),
    GPU_POWER(Group.GPU, "GPU питание", "Потребление видеокарты (NVIDIA)"),
    VRAM(Group.GPU, "VRAM", "Видеопамять"),
    RAM(Group.MEM, "RAM", "Оперативная память компьютера"),
    HEAP(Group.MEM, "Java", "Память, занятая игрой, и её предел"),
    ALLOC(Group.MEM, "Мусор", "Сколько памяти игра выделяет в секунду"),
    GC(Group.MEM, "GC", "Сколько времени уходит на сборку мусора"),
    PING(Group.NET, "Пинг", "Задержка до сервера"),
    JITTER(Group.NET, "Скачки", "Насколько пинг скачет"),
    TPS(Group.NET, "TPS", "Скорость сервера (20 — норма)"),
    PACKETS(Group.NET, "Пакеты", "Пакетов в секунду от сервера и к нему"),
    SILENCE(Group.NET, "Тишина", "Сколько сервер ничего не присылает"),
    CLOCK(Group.OTHER, "Время", "Часы");

    public enum Group {
        FPS("Кадры"), CPU("CPU"), GPU("GPU"), MEM("Память"), NET("Сеть"), OTHER("Прочее");

        public final String title;

        Group(String title) {
            this.title = title;
        }

        public int color(HudConfig c) {
            return switch (this) {
                case FPS -> c.fpsColor;
                case CPU -> c.cpuColor;
                case GPU -> c.gpuColor;
                case MEM -> c.memColor;
                case NET -> c.netColor;
                case OTHER -> c.labelColor;
            };
        }
    }

    public final Group group;
    public final String label;
    public final String hint;

    Metric(Group group, String label, String hint) {
        this.group = group;
        this.label = label;
        this.hint = hint;
    }

    /** Единица: место под неё занято всегда, даже пока значения нет. */
    public String unit() {
        return switch (this) {
            case FPS -> "FPS";
            case FRAME, PING, JITTER -> "мс";
            case CPU, CPU_GAME, GPU, GC -> "%";
            case CPU_CLOCK -> "ГГц";
            case GPU_TEMP -> "°C";
            case GPU_CLOCK -> "МГц";
            case GPU_POWER -> "Вт";
            case VRAM, RAM, HEAP -> "ГБ";
            case ALLOC -> "МБ/с";
            case PACKETS -> "/с";
            case SILENCE -> "с";
            default -> "";
        };
    }

    /** Сколько места занимает обычное значение ({@code wide} — с запасом, где это не мешает виду). */
    public String room(Metrics m, boolean wide) {
        return switch (this) {
            case FPS, LOW1, LOW01, CPU, CPU_GAME, GPU, GPU_POWER, PING, JITTER -> wide ? "000" : "00";
            case GPU_TEMP -> "00";
            case FRAME, TPS -> "00.0";
            case GC, SILENCE -> wide ? "00.0" : "0.0";
            case CPU_CLOCK -> "0.00";
            case GPU_CLOCK -> "0000";
            case ALLOC -> wide ? "0000" : "000";
            case VRAM -> m.vramTotal > 0 ? "0.0/" + gb(m.vramTotal) : "00.0";
            case RAM -> "0.0/" + (m.ramTotal > 0 ? gb(m.ramTotal) : "00");
            case HEAP -> "0.0/" + gb(m.heapMax);
            case PACKETS -> wide ? "↓000 ↑000" : "↓00 ↑00";
            case CLOCK -> "00:00";
        };
    }

    /** Значение для показа: число, единица, 0…1 «насколько плохо» (или -1 — не раскрашивать), число для графика. */
    public record Value(String text, String unit, float bad, float graph) {

        public static final Value NONE = new Value("—", "", -1, Float.NaN);
    }

    public Value read(Metrics m) {
        return switch (this) {
            case FPS -> v(m.fps, "FPS", 0, bad(m.fps, 60, 25), m.fps);
            case LOW1 -> v(m.low1, "", 0, bad(m.low1, 45, 18), m.low1);
            case LOW01 -> v(m.low01, "", 0, bad(m.low01, 30, 10), m.low01);
            case FRAME -> v(m.frameMs, "мс", 1, bad(m.frameMs, 20, 45), m.frameMs);
            case CPU -> v(m.cpu, "%", 0, bad(m.cpu, 75, 98), m.cpu);
            case CPU_GAME -> v(m.cpuGame, "%", 0, -1, m.cpuGame);
            case CPU_CLOCK -> v(m.cpuMhz / 1000f, "ГГц", 2, -1, m.cpuMhz);
            case GPU -> v(m.gpu, "%", 0, -1, m.gpu);
            case GPU_TEMP -> v(m.gpuTemp, "°C", 0, bad(m.gpuTemp, 75, 88), m.gpuTemp);
            case GPU_CLOCK -> v(m.gpuMhz, "МГц", 0, -1, m.gpuMhz);
            case GPU_POWER -> v(m.gpuWatt, "Вт", 0, -1, m.gpuWatt);
            case VRAM -> m.vramTotal > 0 && m.vram >= 0 ? new Value(gb(m.vram) + "/" + gb(m.vramTotal), "ГБ", bad(100f * m.vram / m.vramTotal, 88, 99), m.vram)
                    : v(m.vram / 1024f, "ГБ", 1, -1, m.vram);
            case RAM -> m.ramTotal > 0 ? new Value(gb(m.ram) + "/" + gb(m.ramTotal), "ГБ", bad(100f * m.ram / m.ramTotal, 85, 97), m.ram) : Value.NONE;
            case HEAP -> new Value(gb(m.heap) + "/" + gb(m.heapMax), "ГБ", bad(100f * m.heap / Math.max(1, m.heapMax), 88, 98), m.heap);
            case ALLOC -> v(m.alloc, "МБ/с", 0, -1, m.alloc);
            case GC -> v(m.gcPercent, "%", 1, bad(m.gcPercent, 5, 20), m.gcPercent);
            case PING -> v(m.ping, "мс", 0, bad(m.ping, 70, 180), m.ping);
            case JITTER -> v(m.jitter, "мс", 0, bad(m.jitter, 20, 70), m.jitter);
            case TPS -> v(m.tps, "", 1, bad(m.tps, 18, 12), m.tps);
            case PACKETS -> m.packetsIn < 0 ? Value.NONE : new Value("↓" + Math.round(m.packetsIn) + " ↑" + Math.round(m.packetsOut), "/с", -1, m.packetsIn);
            case SILENCE -> v(m.silence / 1000f, "с", 1, bad(m.silence / 1000f, 1.5f, 5), m.silence);
            case CLOCK -> new Value(m.clock, "", -1, Float.NaN);
        };
    }

    private static Value v(float x, String unit, int digits, float bad, float graph) {
        if (Float.isNaN(x) || x < 0) return Value.NONE;
        return new Value(digits == 0 ? String.valueOf(Math.round(x)) : String.format(Locale.ROOT, "%." + digits + "f", x), unit, bad, graph);
    }

    private static String gb(float mb) {
        float g = mb / 1024f;
        return g >= 10 ? String.valueOf(Math.round(g)) : String.format(Locale.ROOT, "%.1f", g);
    }

    /** 0 — хорошо, 1 — плохо; {@code ok} — ещё хорошо, {@code worst} — уже совсем плохо. */
    private static float bad(float x, float ok, float worst) {
        if (Float.isNaN(x) || x < 0) return -1;
        return Math.max(0, Math.min(1, (x - ok) / (worst - ok)));
    }
}
