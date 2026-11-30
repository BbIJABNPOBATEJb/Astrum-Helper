package net.astrum.helper.hud;

import java.util.Arrays;
import java.util.function.LongSupplier;

/** Времена кадров: FPS, 1% / 0.1% low и данные для графика. */
public final class FrameStats {

    /** Часы; на стенде подменяются, чтобы снимать график покадрово. */
    public static LongSupplier clock = System::nanoTime;
    /** На стенде кадры подаются вручную. */
    public static boolean manual;

    private static final int N = 1 << 14;
    private final float[] ms = new float[N];
    private final long[] at = new long[N];
    private int head;
    private int count;
    private long last;
    private float[] scratch = new float[0];

    public void frame() {
        if (manual) return;
        long now = clock.getAsLong();
        // Долгая пауза — свёрнутое окно или загрузка, а не кадр.
        if (last != 0 && now - last < 5_000_000_000L) add(now, (now - last) / 1e6f);
        last = now;
    }

    public void add(long when, float d) {
        ms[head] = d;
        at[head] = when;
        head = (head + 1) % N;
        if (count < N) count++;
    }

    public void clear() {
        count = 0;
        last = 0;
    }

    public int count() {
        return count;
    }

    /** Кадр от конца: 0 — последний. */
    public float ms(int back) {
        return ms[index(back)];
    }

    /** Когда этот кадр закончился. */
    public long at(int back) {
        return at[index(back)];
    }

    private int index(int back) {
        return (head - 1 - back + N * 2) % N;
    }

    /** Сколько последних кадров уместилось в окно времени. */
    private int within(double seconds) {
        long from = clock.getAsLong() - (long) (seconds * 1e9);
        int n = 0;
        while (n < count && at[index(n)] >= from) n++;
        return n;
    }

    public float fps() {
        int n = within(1);
        if (n == 0) return count == 0 ? -1 : 1000f / Math.max(0.01f, ms[index(0)]);
        double sum = 0;
        for (int i = 0; i < n; i++) sum += ms[index(i)];
        return (float) (n * 1000.0 / Math.max(0.001, sum));
    }

    public float frameMs() {
        int n = Math.max(1, within(0.5));
        if (count == 0) return -1;
        n = Math.min(n, count);
        double sum = 0;
        for (int i = 0; i < n; i++) sum += ms[index(i)];
        return (float) (sum / n);
    }

    /** FPS самых медленных кадров: среднее по худшей доле {@code share}. */
    public float low(double seconds, double share) {
        int n = within(seconds);
        if (n < 20) return -1;
        if (scratch.length < n) scratch = new float[Math.min(N, n * 2)];
        for (int i = 0; i < n; i++) scratch[i] = ms[index(i)];
        Arrays.sort(scratch, 0, n);
        int worst = Math.max(1, (int) Math.round(n * share));
        double sum = 0;
        for (int i = n - worst; i < n; i++) sum += scratch[i];
        return (float) (1000.0 * worst / sum);
    }
}
