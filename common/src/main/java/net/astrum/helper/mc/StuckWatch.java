package net.astrum.helper.mc;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import net.astrum.helper.Helper;
import net.astrum.helper.core.diag.Kind;
import net.astrum.helper.core.diag.Problem;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Экран загрузки (логотип Mojang) висит слишком долго после входа на Astrum. Игрок в это время ничего нажать не может и обычно
 * закрывает игру, поэтому запись о том, где остановилась загрузка, кладётся на диск и предлагается при следующем запуске.
 */
public final class StuckWatch {

    private static final long OVERLAY = Long.getLong("astrumhelper.stuck", 75) * 1000, FROZEN = OVERLAY * 4 / 5, EVERY = 5_000;

    private static Path file;
    private static volatile long beat;
    private static volatile long overlayAt;
    private static volatile long astrumAt;
    private static volatile JsonObject found;

    private StuckWatch() {
    }

    public static void init(Path dir) {
        file = dir.resolve("stuck.json");
        try {
            if (Files.exists(file)) {
                JsonObject o = new Gson().fromJson(Files.readString(file, StandardCharsets.UTF_8), JsonObject.class);
                Files.delete(file);
                if (System.currentTimeMillis() - o.get("time").getAsLong() < 3 * 86_400_000L) Helper.later(problem(o, true));
            }
        } catch (IOException | RuntimeException ignored) {
        }
        Thread t = new Thread(StuckWatch::loop, "AstrumHelper-загрузка");
        t.setDaemon(true);
        t.start();
    }

    /** Каждый тик клиента: игра жива. */
    public static void tick(boolean overlayFree) {
        long now = System.currentTimeMillis();
        beat = now;
        if (ConnectionWatch.onAstrum()) astrumAt = now;
        if (!overlayFree) {
            if (overlayAt == 0) overlayAt = now;
            return;
        }
        overlayAt = 0;
        JsonObject o = found;
        if (o == null) return;
        // Загрузка всё-таки кончилась: рассказать сразу, запись на диске больше не нужна.
        found = null;
        delete();
        o.addProperty("seconds", (now - o.get("since").getAsLong()) / 1000);
        Helper.onProblem(problem(o, false));
    }

    /** Отдельный поток: поток игры в это время может стоять. */
    private static void loop() {
        long last = System.currentTimeMillis();
        while (true) {
            try {
                Thread.sleep(EVERY);
                long now = System.currentTimeMillis();
                // Компьютер спал — это не зависание.
                if (now - last > EVERY * 4) {
                    beat = now;
                    if (overlayAt != 0) overlayAt = now;
                }
                last = now;
                check(now);
            } catch (InterruptedException e) {
                return;
            } catch (Throwable t) {
                System.err.println("[AstrumHelper] слежение за загрузкой: " + t);
            }
        }
    }

    private static void check(long now) {
        long tick = beat, over = overlayAt;
        if (found != null || tick == 0 || astrumAt == 0 || tick - astrumAt > 60_000) return;
        long frozen = now - tick, loading = over == 0 ? 0 : now - over;
        if (loading < OVERLAY && frozen < FROZEN) return;
        JsonObject o = new JsonObject();
        o.addProperty("time", now);
        o.addProperty("since", now - Math.max(loading, frozen));
        o.addProperty("seconds", Math.max(loading, frozen) / 1000);
        o.addProperty("frozen", frozen >= FROZEN);
        o.addProperty("loading", over != 0);
        o.addProperty("host", ConnectionWatch.host());
        o.addProperty("port", ConnectionWatch.port());
        o.addProperty("phase", ConnectionWatch.phase());
        o.add("pack", new Gson().toJsonTree(PackWatch.state().history()));
        o.add("threads", new Gson().toJsonTree(threads()));
        found = o;
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, o.toString(), StandardCharsets.UTF_8);
        } catch (IOException ignored) {
        }
    }

    private static void delete() {
        try {
            Files.deleteIfExists(file);
        } catch (IOException ignored) {
        }
    }

    private static Problem problem(JsonObject o, boolean previous) {
        long s = o.get("seconds").getAsLong();
        boolean loading = o.get("loading").getAsBoolean();
        Problem p = new Problem(Kind.PACK_STUCK).host(o.get("host").getAsString(), o.get("port").getAsInt()).phase(o.get("phase").getAsString())
                .reason("", (loading ? "Экран загрузки висел " : "Игра не отвечала ") + s + " с" + (previous ? ", игру закрыли" : ", потом загрузилась"));
        p.put("stuck_s", s).put("loading", loading).put("frozen", o.get("frozen").getAsBoolean()).put("previous_run", previous);
        p.put("pack_history", strings(o, "pack")).put("threads", strings(o, "threads"));
        return p;
    }

    private static List<String> strings(JsonObject o, String k) {
        List<String> out = new ArrayList<>();
        o.getAsJsonArray(k).forEach(e -> out.add(e.getAsString()));
        return out;
    }

    /** Где стоят потоки игры: отрисовка и занятые рабочие потоки загрузки. */
    private static List<String> threads() {
        List<String> out = new ArrayList<>();
        int workers = 0;
        for (Map.Entry<Thread, StackTraceElement[]> e : Thread.getAllStackTraces().entrySet()) {
            String n = e.getKey().getName();
            StackTraceElement[] st = e.getValue();
            boolean render = n.equals("Render thread");
            if (!render && (!n.startsWith("Worker-") && !n.startsWith("ForkJoinPool") && !n.startsWith("IO-Worker") || idle(st) || workers++ >= 6)) continue;
            List<String> part = new ArrayList<>();
            part.add(n + ": " + e.getKey().getState());
            for (int i = 0; i < Math.min(render ? 40 : 18, st.length); i++) part.add("at " + st[i].getClassName() + "." + st[i].getMethodName() + "(" + st[i].getFileName() + ":" + st[i].getLineNumber() + ")");
            if (render) out.addAll(0, part);
            else out.addAll(part);
        }
        return out;
    }

    private static boolean idle(StackTraceElement[] st) {
        if (st.length == 0) return true;
        for (int i = 0; i < Math.min(8, st.length); i++) {
            String m = st[i].getMethodName();
            if (m.equals("awaitWork") || m.equals("getTask")) return true;
        }
        return false;
    }
}
