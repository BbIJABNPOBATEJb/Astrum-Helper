package net.astrum.helper.mc;

import java.util.LinkedHashMap;
import java.util.Map;

/** Живые показатели связи: пинг, скачки, TPS сервера. */
public final class Live {

    private static final int N = 40;
    private static final double[] PINGS = new double[N];
    private static int pingCount;
    private static double lastPing = -1;
    private static long lastTime;
    private static final double[] TICKS = new double[10];
    private static int tickCount;
    private static volatile long pingSentAt;

    private Live() {
    }

    public static synchronized void reset() {
        pingCount = 0;
        lastPing = -1;
        lastTime = 0;
        tickCount = 0;
    }

    /** Ответ на наш запрос; {@code now} — те же часы, что и в запросе. */
    public static synchronized void pong(long sent, long now) {
        long ms = now - sent;
        if (ms < 0 || ms > 60_000 || sent != pingSentAt) return;
        PINGS[pingCount++ % N] = ms;
        lastPing = ms;
    }

    public static void markPing(long sent) {
        pingSentAt = sent;
    }

    /** Пакет времени сервер шлёт раз в 20 своих тиков: по промежуткам видно, успевает ли он. */
    public static synchronized void time() {
        long now = System.nanoTime();
        if (lastTime != 0) {
            double s = (now - lastTime) / 1e9;
            if (s > 0.2 && s < 30) TICKS[tickCount++ % TICKS.length] = s;
        }
        lastTime = now;
    }

    public static synchronized float tps() {
        int n = Math.min(tickCount, TICKS.length);
        if (n < 2) return -1;
        double sum = 0;
        for (int i = 0; i < n; i++) sum += TICKS[i];
        return (float) Math.min(20, 20 * n / sum);
    }

    public static synchronized float ping() {
        return (float) lastPing;
    }

    public static synchronized float jitter() {
        int n = Math.min(pingCount, N);
        if (n < 3) return -1;
        double sum = 0;
        for (int i = 1; i < n; i++) sum += Math.abs(PINGS[(pingCount - i) % N] - PINGS[(pingCount - i - 1 + N) % N]);
        return (float) (sum / (n - 1));
    }

    public static Map<String, Object> describe() {
        Map<String, Object> m = new LinkedHashMap<>();
        if (ping() >= 0) m.put("ping", Math.round(ping()));
        if (jitter() >= 0) m.put("jitter", Math.round(jitter()));
        if (tps() >= 0) m.put("tps", Math.round(tps() * 10) / 10f);
        return m;
    }
}
