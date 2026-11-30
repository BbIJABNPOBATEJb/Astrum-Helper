package net.astrum.helper.core.sys;

import java.io.File;
import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/** Память, диск, Java, система — только стандартными средствами Java. */
public final class Sys {

    public record Memory(long heapUsed, long heapMax, long physTotal, long physFree, long commitTotal, long commitFree) {
    }

    private Sys() {
    }

    public static boolean windows() {
        return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("windows");
    }

    public static String os() {
        return System.getProperty("os.name", "?") + " " + System.getProperty("os.version", "") + " " + System.getProperty("os.arch", "");
    }

    public static String java() {
        return System.getProperty("java.version", "?") + " (" + System.getProperty("java.vendor", "?") + ")";
    }

    public static Memory memory() {
        Runtime r = Runtime.getRuntime();
        long used = r.totalMemory() - r.freeMemory(), max = r.maxMemory();
        if (!(ManagementFactory.getOperatingSystemMXBean() instanceof com.sun.management.OperatingSystemMXBean os)) return new Memory(used, max, -1, -1, -1, -1);
        // В Windows «swap» у Java — это предел выделения памяти вместе с файлом подкачки.
        return new Memory(used, max, os.getTotalMemorySize(), os.getFreeMemorySize(),
                windows() ? os.getTotalSwapSpaceSize() : -1, windows() ? os.getFreeSwapSpaceSize() : -1);
    }

    public static long diskFree(Path dir) {
        try {
            return Files.getFileStore(dir).getUsableSpace();
        } catch (Throwable t) {
            return -1;
        }
    }

    /** Компьютер для полного отчёта: имя, железо, объём памяти и дисков. Серийные номера не читаются. */
    public static Map<String, Object> pc(String cpu, String gpu) {
        Map<String, Object> m = new LinkedHashMap<>();
        String name = System.getenv(windows() ? "COMPUTERNAME" : "HOSTNAME");
        if (name != null && !name.isBlank()) m.put("name", name);
        m.put("user", System.getProperty("user.name", ""));
        m.put("os", os());
        m.put("cpu", cpu);
        m.put("threads", Runtime.getRuntime().availableProcessors());
        m.put("gpu", gpu);
        Memory mem = memory();
        if (mem.physTotal() > 0) m.put("ram", mem.physTotal());
        // Сетевой диск может отвечать долго: ждём недолго и обходимся без него.
        CompletableFuture<List<Long>> f = new CompletableFuture<>();
        Thread t = new Thread(() -> {
            List<Long> out = new ArrayList<>();
            File[] roots = File.listRoots();
            if (roots != null) for (File r : roots) if (r.getTotalSpace() > 0) out.add(r.getTotalSpace());
            f.complete(out);
        }, "AstrumHelper-диски");
        t.setDaemon(true);
        t.start();
        try {
            m.put("disks", f.get(3, TimeUnit.SECONDS));
        } catch (Exception ignored) {
        }
        return m;
    }

    /** Параметры Java, которые влияют на память и сборку мусора; пути и прочее не берём. */
    public static List<String> jvmFlags() {
        List<String> out = new ArrayList<>();
        try {
            for (String a : ManagementFactory.getRuntimeMXBean().getInputArguments()) {
                if (a.startsWith("-Xm") || a.startsWith("-Xss") || a.startsWith("-XX:")) out.add(a.length() > 80 ? a.substring(0, 80) : a);
            }
        } catch (Throwable ignored) {
        }
        return out;
    }
}
