package net.astrum.helper.core.diag;

/** Уменьшение картинки в целое число раз: среднее по квадрату, цвет взвешен прозрачностью (края не темнеют). */
public final class Shrink {

    /** Пиксель ARGB по координатам. */
    public interface Pixels {
        int get(int x, int y);
    }

    private Shrink() {
    }

    /** Во сколько раз (степень двойки) уменьшить, чтобы большая сторона стала не больше {@code cap}. */
    public static int factor(int width, int height, int cap) {
        int f = 1;
        while (Math.max(width, height) > (long) cap * f) f <<= 1;
        return f;
    }

    /**
     * Пиксель уменьшенной картинки: квадрат {@code f×f} от точки ({@code x·f}, {@code y·f}) исходной размером
     * {@code width×height}. Квадрат у края (или вся картинка уже квадрата — полоска в 1 точку) обрезается по картинке.
     */
    public static int pixel(Pixels src, int width, int height, int x, int y, int f) {
        long a = 0, r = 0, g = 0, b = 0;
        int x0 = Math.min(x * f, width - 1), y0 = Math.min(y * f, height - 1);
        int x1 = Math.min(x0 + f, width), y1 = Math.min(y0 + f, height);
        int n = 0;
        for (int sy = y0; sy < y1; sy++) {
            for (int sx = x0; sx < x1; sx++) {
                int c = src.get(sx, sy);
                int ca = c >>> 24;
                a += ca;
                r += (long) (c >>> 16 & 0xFF) * ca;
                g += (long) (c >>> 8 & 0xFF) * ca;
                b += (long) (c & 0xFF) * ca;
                n++;
            }
        }
        if (a == 0 || n == 0) return 0;
        int outA = (int) ((a + n / 2) / n);
        int outR = (int) ((r + a / 2) / a), outG = (int) ((g + a / 2) / a), outB = (int) ((b + a / 2) / a);
        return outA << 24 | outR << 16 | outG << 8 | outB;
    }
}
