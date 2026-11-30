package net.astrum.helper.hud;

import com.sun.jna.Library;
import com.sun.jna.Memory;
import com.sun.jna.Native;
import com.sun.jna.Pointer;
import com.sun.jna.Structure;
import com.sun.jna.WString;
import com.sun.jna.ptr.IntByReference;
import com.sun.jna.ptr.PointerByReference;
import com.sun.jna.win32.StdCallLibrary;
import net.astrum.helper.core.sys.Sys;

import java.util.HashMap;
import java.util.Map;

/**
 * Видеокарта и частота процессора. NVIDIA — через NVML (нагрузка, температура, частота, память, питание),
 * остальные на Windows — через счётчики системы (нагрузка и видеопамять, как в диспетчере задач).
 */
public final class GpuMonitor {

    private static final GpuMonitor INSTANCE = new GpuMonitor();

    public volatile float load = -1, temp = -1, mhz = -1, watt = -1, vram = -1, vramTotal = -1, cpuMhz = -1;
    private Nvml nvml;
    private Pointer device;
    private Pdh pdh;
    private Pointer query, engines, memory, cpuPerf, cpuBase;

    public static GpuMonitor get() {
        return INSTANCE;
    }

    @Structure.FieldOrder({"gpu", "memory"})
    public static class Utilization extends Structure {
        public int gpu;
        public int memory;
    }

    @Structure.FieldOrder({"total", "free", "used"})
    public static class MemoryInfo extends Structure {
        public long total;
        public long free;
        public long used;
    }

    public interface Nvml extends Library {
        int nvmlInit_v2();

        int nvmlShutdown();

        int nvmlDeviceGetHandleByIndex_v2(int index, PointerByReference device);

        int nvmlDeviceGetUtilizationRates(Pointer device, Utilization u);

        int nvmlDeviceGetTemperature(Pointer device, int sensor, IntByReference temp);

        int nvmlDeviceGetClockInfo(Pointer device, int type, IntByReference mhz);

        int nvmlDeviceGetMemoryInfo(Pointer device, MemoryInfo info);

        int nvmlDeviceGetPowerUsage(Pointer device, IntByReference milliwatt);
    }

    public interface Pdh extends StdCallLibrary {
        int PdhOpenQueryW(WString source, Pointer user, PointerByReference query);

        int PdhAddEnglishCounterW(Pointer query, WString path, Pointer user, PointerByReference counter);

        int PdhCollectQueryData(Pointer query);

        int PdhGetFormattedCounterArrayW(Pointer counter, int format, IntByReference size, IntByReference count, Pointer items);

        int PdhGetFormattedCounterValue(Pointer counter, int format, IntByReference type, Pointer value);

        int PdhCloseQuery(Pointer query);
    }

    void open() {
        load = temp = mhz = watt = vram = vramTotal = cpuMhz = -1;
        try {
            nvml = Native.load(Sys.windows() ? "nvml" : "nvidia-ml", Nvml.class);
            PointerByReference d = new PointerByReference();
            if (nvml.nvmlInit_v2() == 0 && nvml.nvmlDeviceGetHandleByIndex_v2(0, d) == 0) device = d.getValue();
            else nvml = null;
        } catch (Throwable t) {
            nvml = null;
            device = null;
        }
        if (!Sys.windows()) return;
        try {
            pdh = Native.load("pdh", Pdh.class);
            PointerByReference q = new PointerByReference();
            if (pdh.PdhOpenQueryW(null, null, q) != 0) {
                pdh = null;
                return;
            }
            query = q.getValue();
            if (device == null) {
                engines = add("\\GPU Engine(*)\\Utilization Percentage");
                memory = add("\\GPU Adapter Memory(*)\\Dedicated Usage");
            }
            cpuPerf = add("\\Processor Information(_Total)\\% Processor Performance");
            cpuBase = add("\\Processor Information(_Total)\\Processor Frequency");
            pdh.PdhCollectQueryData(query);
        } catch (Throwable t) {
            pdh = null;
        }
    }

    private Pointer add(String path) {
        PointerByReference c = new PointerByReference();
        return pdh.PdhAddEnglishCounterW(query, new WString(path), null, c) == 0 ? c.getValue() : null;
    }

    void sample() {
        if (device != null) nvidia();
        if (pdh != null && pdh.PdhCollectQueryData(query) == 0) {
            if (device == null) counters();
            double perf = value(cpuPerf), base = value(cpuBase);
            if (perf > 0 && base > 0) cpuMhz = (float) (base * perf / 100);
        }
    }

    private void nvidia() {
        Utilization u = new Utilization();
        if (nvml.nvmlDeviceGetUtilizationRates(device, u) == 0) load = u.gpu;
        IntByReference i = new IntByReference();
        // На части ноутбуков датчик отвечает нулём — его просто нет.
        if (nvml.nvmlDeviceGetTemperature(device, 0, i) == 0 && i.getValue() > 0) temp = i.getValue();
        if (nvml.nvmlDeviceGetClockInfo(device, 0, i) == 0) mhz = i.getValue();
        if (nvml.nvmlDeviceGetPowerUsage(device, i) == 0) watt = i.getValue() / 1000f;
        MemoryInfo m = new MemoryInfo();
        if (nvml.nvmlDeviceGetMemoryInfo(device, m) == 0) {
            vram = m.used / 1048576f;
            vramTotal = m.total / 1048576f;
        }
    }

    private void counters() {
        // Как в диспетчере задач: по каждому движку видеокарты сумма всех программ, показываем самый занятый.
        Map<String, Double> byEngine = new HashMap<>();
        for (Map.Entry<String, Double> e : array(engines).entrySet()) {
            String n = e.getKey();
            int p = n.indexOf("luid_");
            byEngine.merge(p >= 0 ? n.substring(p) : n, e.getValue(), Double::sum);
        }
        double max = -1;
        for (double v : byEngine.values()) max = Math.max(max, v);
        if (max >= 0) load = (float) Math.min(100, max);
        double mem = -1;
        for (double v : array(memory).values()) mem = Math.max(mem, v);
        if (mem >= 0) vram = (float) (mem / 1048576);
    }

    private static final int FMT_DOUBLE = 0x200;
    private static final int FMT_NOCAP = 0x8000;

    private double value(Pointer counter) {
        if (counter == null) return -1;
        try (Memory v = new Memory(16)) {
            if (pdh.PdhGetFormattedCounterValue(counter, FMT_DOUBLE | FMT_NOCAP, null, v) != 0) return -1;
            return v.getInt(0) > 1 ? -1 : v.getDouble(8);
        }
    }

    private Map<String, Double> array(Pointer counter) {
        Map<String, Double> out = new HashMap<>();
        if (counter == null) return out;
        IntByReference size = new IntByReference(), count = new IntByReference();
        pdh.PdhGetFormattedCounterArrayW(counter, FMT_DOUBLE, size, count, null);
        if (size.getValue() <= 0) return out;
        try (Memory m = new Memory(size.getValue())) {
            if (pdh.PdhGetFormattedCounterArrayW(counter, FMT_DOUBLE, size, count, m) != 0) return out;
            for (int i = 0; i < count.getValue(); i++) {
                long at = i * 24L;
                Pointer name = m.getPointer(at);
                if (name == null || m.getInt(at + 8) > 1) continue;
                out.put(i + "|" + name.getWideString(0), m.getDouble(at + 16));
            }
        }
        return out;
    }

    void close() {
        try {
            if (pdh != null && query != null) pdh.PdhCloseQuery(query);
            if (nvml != null && device != null) nvml.nvmlShutdown();
        } catch (Throwable ignored) {
        }
        pdh = null;
        query = engines = memory = cpuPerf = cpuBase = null;
        nvml = null;
        device = null;
    }
}
