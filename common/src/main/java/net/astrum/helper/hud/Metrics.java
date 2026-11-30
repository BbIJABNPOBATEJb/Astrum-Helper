package net.astrum.helper.hud;

import com.sun.management.OperatingSystemMXBean;
import net.astrum.helper.Helper;
import net.astrum.helper.config.HudConfig;
import net.astrum.helper.config.Settings;
import net.astrum.helper.core.sys.Sys;
import net.astrum.helper.mc.ConnectionWatch;
import net.astrum.helper.mc.Live;

import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.EnumMap;
import java.util.Map;

/** Собирает показатели. Пока HUD выключен, ничего тяжёлого не измеряется. */
public final class Metrics {

    public static final FrameStats FRAMES = new FrameStats();
    private static final Metrics LIVE = new Metrics();
    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm");
    private static final int HISTORY = 60;

    public float fps = -1, low1 = -1, low01 = -1, frameMs = -1;
    public float cpu = -1, cpuGame = -1, cpuMhz = -1;
    public float gpu = -1, gpuTemp = -1, gpuMhz = -1, gpuWatt = -1, vram = -1, vramTotal = -1;
    public float ram = -1, ramTotal = -1, heap, heapMax = 1, alloc = -1, gcPercent = -1;
    public float ping = -1, jitter = -1, tps = -1, packetsIn = -1, packetsOut = -1, silence = -1;
    public String clock = "";

    /** Готовые тексты до следующего обновления: форматировать их каждый кадр дорого. */
    private final Map<Metric, Metric.Value> values = new EnumMap<>(Metric.class);
    /** Номер обновления: пока он тот же, числа на HUD не изменились. */
    public int revision;
    private final Map<Metric, float[]> history = new EnumMap<>(Metric.class);
    private final Map<Metric, Integer> heads = new EnumMap<>(Metric.class);

    private static long lastUpdate = Long.MIN_VALUE / 2;
    private static long lastPing = Long.MIN_VALUE / 2;
    private static volatile Thread sampler;
    private static volatile long wantedUntil;
    private static volatile float sCpu = -1, sCpuGame = -1, sRam = -1, sRamTotal = -1;
    private static long gcMs = -1, gcAt;
    private static long allocBytes = -1, allocAt, lastUsed;

    public static Metrics get() {
        return LIVE;
    }

    /** Вызывается каждый кадр: сама отметка времени почти ничего не стоит. */
    public static void frame() {
        FRAMES.frame();
    }

    public static void tick() {
        HudConfig c = Settings.get().hud;
        if (!c.visible && System.currentTimeMillis() > wantedUntil) return;
        long now = FrameStats.clock.getAsLong() / 1_000_000;
        wantSampler();
        if (ConnectionWatch.inPlay() && Math.abs(now - lastPing) > 1000 && (c.has(Metric.PING) || c.has(Metric.JITTER))) {
            lastPing = now;
            Helper.platform().sendPing();
        }
        if (now >= lastUpdate && now - lastUpdate < c.updateMs) return;
        lastUpdate = now;
        LIVE.update(c);
    }

    /** Экран настроек показывает живой HUD, даже если он выключен. */
    public static void keepAlive() {
        wantedUntil = System.currentTimeMillis() + 1500;
    }

    private void update(HudConfig c) {
        fps = FRAMES.fps();
        frameMs = FRAMES.frameMs();
        if (c.has(Metric.LOW1)) low1 = FRAMES.low(c.lowWindow, 0.01);
        if (c.has(Metric.LOW01)) low01 = FRAMES.low(Math.max(30, c.lowWindow), 0.001);
        cpu = sCpu;
        cpuGame = sCpuGame;
        ram = sRam;
        ramTotal = sRamTotal;
        GpuMonitor g = GpuMonitor.get();
        gpu = g.load;
        gpuTemp = g.temp;
        gpuMhz = g.mhz;
        gpuWatt = g.watt;
        vram = g.vram;
        vramTotal = g.vramTotal;
        cpuMhz = g.cpuMhz;
        Runtime r = Runtime.getRuntime();
        heap = (r.totalMemory() - r.freeMemory()) / 1048576f;
        heapMax = r.maxMemory() / 1048576f;
        memoryRates();
        ping = Live.ping() >= 0 ? Live.ping() : Helper.platform().tabPing();
        jitter = Live.jitter();
        tps = ConnectionWatch.inPlay() ? Live.tps() : -1;
        float[] rates = Helper.platform().packetRates();
        packetsIn = rates == null ? -1 : rates[0];
        packetsOut = rates == null ? -1 : rates[1];
        silence = ConnectionWatch.silenceMs();
        clock = LocalTime.now().format(CLOCK);
        values.clear();
        revision++;
        for (Metric m : c.metrics) push(m, value(m).graph());
    }

    public Metric.Value value(Metric m) {
        Metric.Value v = values.get(m);
        if (v == null) values.put(m, v = m.read(this));
        return v;
    }

    private void memoryRates() {
        long now = System.nanoTime();
        long ms = 0;
        for (GarbageCollectorMXBean b : ManagementFactory.getGarbageCollectorMXBeans()) ms += Math.max(0, b.getCollectionTime());
        if (gcMs >= 0 && now > gcAt) gcPercent = (float) Math.min(100, (ms - gcMs) * 1e6 * 100 / (now - gcAt));
        gcMs = ms;
        gcAt = now;
        Runtime r = Runtime.getRuntime();
        long used = r.totalMemory() - r.freeMemory();
        if (allocAt != 0 && used > lastUsed) {
            float mbs = (float) ((used - lastUsed) / 1048576.0 / ((now - allocAt) / 1e9));
            alloc = alloc < 0 ? mbs : alloc * 0.6f + mbs * 0.4f;
        }
        lastUsed = used;
        allocAt = now;
    }

    private void push(Metric m, float v) {
        float[] h = history.computeIfAbsent(m, k -> {
            float[] x = new float[HISTORY];
            java.util.Arrays.fill(x, Float.NaN);
            return x;
        });
        int i = heads.getOrDefault(m, 0);
        h[i] = v;
        heads.put(m, (i + 1) % HISTORY);
    }

    /** История показателя, от старого к новому. */
    public float[] history(Metric m, int n) {
        float[] out = new float[n];
        java.util.Arrays.fill(out, Float.NaN);
        float[] h = history.get(m);
        if (h == null) return out;
        int head = heads.getOrDefault(m, 0);
        for (int i = 0; i < n && i < HISTORY; i++) out[n - 1 - i] = h[(head - 1 - i + HISTORY * 2) % HISTORY];
        return out;
    }

    private static void wantSampler() {
        wantedUntil = Math.max(wantedUntil, System.currentTimeMillis() + 3000);
        if (sampler != null && sampler.isAlive()) return;
        Thread t = new Thread(Metrics::sample, "AstrumHelper-показатели");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        sampler = t;
        t.start();
    }

    private static void sample() {
        OperatingSystemMXBean os = ManagementFactory.getOperatingSystemMXBean() instanceof OperatingSystemMXBean b ? b : null;
        GpuMonitor gpu = GpuMonitor.get();
        try {
            gpu.open();
            while (System.currentTimeMillis() < wantedUntil) {
                if (os != null) {
                    double all = os.getCpuLoad(), mine = os.getProcessCpuLoad();
                    if (all >= 0) sCpu = (float) (all * 100);
                    if (mine >= 0) sCpuGame = (float) (mine * 100);
                }
                Sys.Memory m = Sys.memory();
                if (m.physTotal() > 0) {
                    sRamTotal = m.physTotal() / 1048576f;
                    sRam = sRamTotal - m.physFree() / 1048576f;
                }
                gpu.sample();
                Thread.sleep(Math.max(250, (long) Settings.get().hud.updateMs));
            }
        } catch (InterruptedException ignored) {
        } catch (Throwable t) {
            System.err.println("[AstrumHelper] показатели: " + t);
        } finally {
            gpu.close();
        }
    }
}
