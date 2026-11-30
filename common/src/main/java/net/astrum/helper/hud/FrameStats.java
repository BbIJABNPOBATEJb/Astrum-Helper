package net.astrum.helper.hud;

import java.util.Arrays;

/** Времена кадров: FPS, 1% / 0.1% low и данные для графика. */
public final class FrameStats {

    private static final int N = 1 << 14;
    private final float[] ms = new float[N];
    private final long[] at = new long[N];
    private int head;
    private int count;
    private long last;
    private float[] scratch = new float[0];

    public void frame() {
        long now = System.nanoTime();
        if (last != 0) {
            float d = (now - last) / 1e6f;
            // Долгая пауза — свёрнутое окно или загрузка, а не кадр.
            if (d < 5000) {
                ms[head] = d;
                at[head] = now;
                head = (head + 1) % N;
                if (count < N) count++;
            }
        }
        last = now;
    }

    private int index(int back) {
        return (head - 1 - back + N * 2) % N;
    }

    /** Сколько последних кадров уместилось в окно времени. */
    private int within(double seconds) {
        long from = System.nanoTime() - (long) (seconds * 1e9);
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

    /** Заполняет столбцы графика (худший кадр в каждом промежутке), справа — самое новое. */
    public void columns(float[] out, double seconds) {
        Arrays.fill(out, Float.NaN);
        long now = System.nanoTime();
        double span = seconds * 1e9;
        for (int i = 0; i < count; i++) {
            int k = index(i);
            double age = now - at[k];
            if (age >= span) break;
            int col = out.length - 1 - (int) (age / span * out.length);
            if (col < 0 || col >= out.length) continue;
            if (Float.isNaN(out[col]) || ms[k] > out[col]) out[col] = ms[k];
        }
        // Пустые столбцы между кадрами продолжают соседний справа: длинный кадр занимает несколько столбцов.
        float next = Float.NaN;
        for (int i = out.length - 1; i >= 0; i--) {
            if (Float.isNaN(out[i])) out[i] = next;
            else next = out[i];
        }
    }
}
