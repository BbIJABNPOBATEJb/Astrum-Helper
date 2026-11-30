package net.astrum.helper.hud;

import net.astrum.helper.config.HudConfig;
import net.astrum.helper.render.Canvas;
import net.astrum.helper.render.Colors;
import net.astrum.helper.ui.Theme;

import java.util.Arrays;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * График времени кадра. Кадры раскладываются по отрезкам времени с постоянными границами (а не «столько-то назад от сейчас»):
 * готовый столбец больше никогда не меняется, и весь рисунок сдвигается целиком, без ряби.
 */
public final class Graph {

    /** Верх графика меняется плавно; у каждого HUD он свой. */
    private static final class Scale {
        private float top = -1;
        private long at;
        private long highAt;

        // Готовая лента: пока не появился новый столбец, её достаточно сдвинуть.
        private long bin = Long.MIN_VALUE, ns;
        private int pw, ph, style, count;
        private float want, drawn;
        private float[] values;
        private int[] quads;
    }

    private static final Map<HudConfig, Scale> SCALES = new WeakHashMap<>();
    private static final float[] TOPS = {14, 24, 36, 50, 76, 110, 160, 300};

    private final HudConfig cfg;
    private final FrameStats f = Metrics.FRAMES;
    private float[] max, min, sum, weight;
    private int[] q = new int[256 * 5];
    private int k;

    Graph(HudConfig cfg) {
        this.cfg = cfg;
    }

    void draw(Canvas c, float x, float y, float w, float h) {
        float px = Math.max(0.5f, c.poseScale() * Theme.guiScale());
        int pw = Math.max(1, Math.round(w * px)), ph = Math.max(1, Math.round(h * px));
        HudConfig.GraphMotion mode = cfg.graphMotion;
        if (mode != HudConfig.GraphMotion.FRAMES) Theme.rrect(c, x, y, x + w, y + h, 3, 0x1C000000);
        c.push();
        c.translate(x, y);
        c.scale(1f / px);
        k = 0;
        float top = switch (mode) {
            case FRAMES -> frames(pw, ph, px);
            case FLOW -> flow(pw, ph, px);
            case SWEEP -> sweep(pw, ph, px);
            case BARS -> bars(pw, ph, px);
            case BAND -> band(pw, ph, px);
        };
        c.quads(q, k, pw, ph);
        c.pop();
    }

    // ---------- данные

    private void bins(long ns, long first, int n) {
        max = new float[n];
        min = new float[n];
        sum = new float[n];
        weight = new float[n];
        for (int i = 0; i < f.count(); i++) {
            long at = f.at(i);
            float ms = f.ms(i);
            long from = at - (long) (ms * 1e6f);
            long b1 = Math.floorDiv(at, ns) - first;
            if (b1 < 0) break;
            long b0 = Math.max(0, Math.floorDiv(from, ns) - first);
            for (long b = b0; b <= Math.min(b1, n - 1); b++) {
                int j = (int) b;
                long s = (first + b) * ns;
                float part = (Math.min(at, s + ns) - Math.max(from, s)) / 1e6f;
                if (part <= 0) continue;
                if (weight[j] == 0 || ms > max[j]) max[j] = ms;
                if (weight[j] == 0 || ms < min[j]) min[j] = ms;
                sum[j] += ms * part;
                weight[j] += part;
            }
        }
    }

    /** Худший кадр в каждом из {@code n} отрезков — для маленьких графиков. */
    float[] history(int n) {
        long ns = (long) (cfg.graphSeconds * 1e9 / n);
        long last = Math.floorDiv(FrameStats.clock.getAsLong(), ns) - 1;
        bins(ns, last - n + 1, n);
        float[] out = new float[n];
        for (int i = 0; i < n; i++) out[i] = peak(i);
        return out;
    }

    private float avg(int i) {
        return i < 0 || i >= weight.length || weight[i] <= 0 ? Float.NaN : sum[i] / weight[i];
    }

    private float peak(int i) {
        return i < 0 || i >= weight.length || weight[i] <= 0 ? Float.NaN : max[i];
    }

    /** Одиночный пик не должен сплющить график: верх берём по основной массе кадров. */
    private float want(float[] v) {
        if (cfg.graphMax > 1) return cfg.graphMax;
        float[] a = new float[v.length];
        int n = 0;
        for (int i = 0; i < v.length; i++) if (i >= weight.length || weight[i] > 0) a[n++] = v[i];
        Arrays.sort(a, 0, n);
        float p = n == 0 ? 0 : a[Math.min(n - 1, (int) (n * 0.95f))] * 1.3f;
        for (float t : TOPS) if (p <= t) return t;
        return TOPS[TOPS.length - 1];
    }

    /** Верх растёт быстро, а опускается не сразу — и всегда плавно. */
    private float ease(Scale st, float want) {
        if (cfg.graphMax > 1) return st.top = cfg.graphMax;
        long now = FrameStats.clock.getAsLong();
        // Часы назад — только на стенде.
        if (st.top < 0 || now < st.at) {
            st.top = want;
            st.highAt = now;
        }
        float dt = st.at == 0 ? 0 : Math.max(0, Math.min(0.1f, (now - st.at) / 1e9f));
        st.at = now;
        if (want >= st.top - 0.5f) st.highAt = now;
        else if (now - st.highAt < 2_500_000_000L) want = st.top;
        st.top += (want - st.top) * (1 - (float) Math.exp(-dt * 5));
        if (Math.abs(want - st.top) < 0.02f) st.top = want;
        return st.top;
    }

    private float top(float[] v) {
        return ease(SCALES.computeIfAbsent(cfg, z -> new Scale()), want(v));
    }

    // ---------- 1. по кадрам, как RTSS / Afterburner

    private float frames(int pw, int ph, float px) {
        int cw = Math.max(1, Math.round(px * 0.5f)), n = pw / cw + 1, t = Math.max(1, Math.round(px * 0.5f));
        float top = cfg.graphMax > 1 ? cfg.graphMax : 50;
        // Тонкая рамка и линии, без заливки.
        int lineC = 0x38FFFFFF;
        quad(0, 0, pw, t, lineC);
        quad(0, ph - t, pw, ph, lineC);
        targets(pw, ph, top, t, 0x22FFFFFF);
        float py = Float.NaN;
        for (int i = 0; i < Math.min(n, f.count()); i++) {
            float ms = f.ms(i);
            float yy = y(ms, top, ph, t);
            int x1 = pw - i * cw, x0 = Math.max(0, x1 - cw);
            float a = Float.isNaN(py) ? yy : Math.min(py, yy), b = Float.isNaN(py) ? yy : Math.max(py, yy);
            quad(x0, Math.round(a), x1, Math.round(b) + t, heat(ms));
            py = yy;
        }
        return top;
    }

    // ---------- 2. плавная лента

    private float flow(int pw, int ph, float px) {
        int cw = Math.max(1, Math.round(px * 0.5f));
        long ns = Math.max(1_000_000L, (long) (cfg.graphSeconds * 1e9 * cw / pw));
        int n = pw / cw + 3;
        long edge = FrameStats.clock.getAsLong() - Math.max(ns * 2, 60_000_000L);
        long last = Math.floorDiv(edge, ns), first = last - n + 1;
        int shift = (int) (Math.floorMod(edge, ns) * cw / ns);
        Scale st = SCALES.computeIfAbsent(cfg, z -> new Scale());
        int style = java.util.Objects.hash(cfg.fpsColor, cfg.warnColor, cfg.badColor, cfg.colorByValue, cfg.graphStyle, cfg.graphMax);
        boolean same = st.quads != null && st.bin == last && st.ns == ns && st.pw == pw && st.ph == ph && st.style == style;
        if (!same) {
            bins(ns, first, n);
            float[] v = new float[n];
            for (int i = 0; i < n; i++) v[i] = peak(i);
            st.values = v;
            st.want = want(max);
        }
        float top = ease(st, st.want);
        targets(pw, ph, top, Math.max(1, Math.round(px * 0.5f)), 0x2EFFFFFF);
        if (!same || top != st.drawn) {
            int keep = k;
            float t = Math.max(1.2f, px * 0.62f);
            for (int i = 0; i + 1 < n; i++) {
                float a = st.values[i], b = st.values[i + 1];
                if (Float.isNaN(a) || Float.isNaN(b)) continue;
                // Правый край последнего столбца стоит на pw + cw, дальше всё сдвигается целиком.
                int x0 = pw + cw - (n - i) * cw;
                column(x0, x0 + cw, y(a, top, ph, t), y(b, top, ph, t), t, ph, heat(Math.max(a, b)), 0.20f);
            }
            st.quads = Arrays.copyOfRange(q, keep * 5, k * 5);
            st.count = k - keep;
            k = keep;
            st.bin = last;
            st.ns = ns;
            st.pw = pw;
            st.ph = ph;
            st.style = style;
            st.drawn = top;
        }
        int[] p = st.quads;
        for (int i = 0; i < st.count * 5; i += 5) quad(Math.max(0, p[i] - shift), p[i + 1], Math.min(pw, p[i + 2] - shift), p[i + 3], p[i + 4]);
        return top;
    }

    // ---------- 3. развёртка: график стоит, бежит только метка

    private float sweep(int pw, int ph, float px) {
        int cw = Math.max(1, Math.round(px * 0.5f)), n = pw / cw;
        long ns = Math.max(1_000_000L, (long) (cfg.graphSeconds * 1e9 / n));
        long edge = FrameStats.clock.getAsLong() - Math.max(ns * 2, 60_000_000L);
        long last = Math.floorDiv(edge, ns), first = last - n + 1;
        bins(ns, first, n);
        float top = top(max);
        targets(pw, ph, top, Math.max(1, Math.round(px * 0.5f)), 0x2EFFFFFF);
        float t = Math.max(1.2f, px * 0.62f);
        int gap = Math.max(3, n / 14), head = (int) Math.floorMod(last, (long) n);
        for (int i = 0; i + 1 < n; i++) {
            long b = first + i;
            int pos = (int) Math.floorMod(b, (long) n);
            if (pos == n - 1) continue;
            float age = (last - b) / (float) n, fade = Math.max(0, Math.min(1, (n - gap - (last - b)) / (float) gap));
            if (fade <= 0) continue;
            float va = peak(i), vb = peak(i + 1);
            if (Float.isNaN(va) || Float.isNaN(vb)) continue;
            int x0 = pos * cw;
            column(x0, x0 + cw, y(va, top, ph, t), y(vb, top, ph, t), t, ph, Colors.alpha(heat(Math.max(va, vb)), fade * (1 - 0.35f * age)), 0.18f * fade);
        }
        int hx = head * cw, hw = Math.max(1, Math.round(px * 0.5f));
        quad(hx, 0, hx + hw, ph, 0x66FFFFFF);
        float v = peak(n - 1);
        if (!Float.isNaN(v)) {
            int yy = Math.round(y(v, top, ph, t)), r = Math.max(1, Math.round(px * 0.9f));
            quad(hx - r, yy - r + 1, hx + r, yy + r, 0xFFFFFFFF);
        }
        return top;
    }

    // ---------- 4. столбики

    private float bars(int pw, int ph, float px) {
        int bw = Math.max(1, Math.round(px * 2f)), gp = Math.max(1, Math.round(px * 0.75f)), step = bw + gp;
        int n = pw / step + 2;
        long ns = Math.max(20_000_000L, (long) (cfg.graphSeconds * 1e9 * step / pw));
        long now = FrameStats.clock.getAsLong();
        long last = Math.floorDiv(now, ns), first = last - n + 1;
        float phase = Math.floorMod(now, ns) / (float) ns;
        bins(ns, first, n);
        float top = top(max);
        targets(pw, ph, top, Math.max(1, Math.round(px * 0.5f)), 0x2EFFFFFF);
        // Новый столбик въезжает за первую половину своего времени, дальше стоит и растёт.
        float e = Math.min(1, phase / 0.55f);
        int slide = Math.round((1 - (float) Math.pow(1 - e, 3)) * step);
        for (int i = 0; i < n; i++) {
            float a = avg(i), m = peak(i);
            if (Float.isNaN(a)) continue;
            int x0 = pw + step - slide - (n - 1 - i) * step - step + gp, x1 = x0 + bw;
            x0 = Math.max(0, x0);
            x1 = Math.min(pw, x1);
            if (x1 <= x0) continue;
            float grow = i == n - 1 ? e : 1;
            int ya = ph - Math.round((ph - y(a, top, ph, 0)) * grow), ym = ph - Math.round((ph - y(m, top, ph, 0)) * grow);
            int col = heat(a);
            if (ym < ya) quad(x0, ym, x1, ya, Colors.alpha(heat(m), 0.45f));
            quad(x0, ya, x1, ph, Colors.alpha(col, 0.85f));
        }
        return top;
    }

    // ---------- 5. сглаженная линия и разброс

    private float band(int pw, int ph, float px) {
        int cw = Math.max(1, Math.round(px * 0.5f)), per = 4;
        // Точка — раз в четыре столбца, между точками кривая.
        int step = cw * per, n = pw / step + 8;
        long ns = Math.max(4_000_000L, (long) (cfg.graphSeconds * 1e9 * step / pw));
        long edge = FrameStats.clock.getAsLong() - ns * 3;
        long last = Math.floorDiv(edge, ns), first = last - n + 1;
        int shift = (int) (Math.floorMod(edge, ns) * step / ns);
        bins(ns, first, n);
        float top = top(max);
        targets(pw, ph, top, Math.max(1, Math.round(px * 0.5f)), 0x2EFFFFFF);
        float[] smooth = new float[n], lo = new float[n], hi = new float[n];
        for (int i = 0; i < n; i++) {
            float s = 0, w = 0, a = Float.NaN, b = Float.NaN;
            for (int d = -2; d <= 2; d++) {
                float v = avg(i + d);
                if (Float.isNaN(v)) continue;
                float g = d == 0 ? 4 : Math.abs(d) == 1 ? 3 : 1;
                s += v * g;
                w += g;
                if (Math.abs(d) <= 1) {
                    a = Float.isNaN(a) ? min[i + d] : Math.min(a, min[i + d]);
                    b = Float.isNaN(b) ? max[i + d] : Math.max(b, max[i + d]);
                }
            }
            smooth[i] = w == 0 ? Float.NaN : s / w;
            lo[i] = a;
            hi[i] = b;
        }
        float t = Math.max(1.6f, px * 0.8f);
        for (int i = 1; i + 2 < n; i++) {
            if (Float.isNaN(smooth[i - 1]) || Float.isNaN(smooth[i]) || Float.isNaN(smooth[i + 1]) || Float.isNaN(smooth[i + 2])) continue;
            for (int j = 0; j < per; j++) {
                int x0 = pw - shift + step - (n - 2 - i) * step + j * cw, x1 = x0 + cw;
                if (x1 <= 0 || x0 >= pw) continue;
                x0 = Math.max(0, x0);
                x1 = Math.min(pw, x1);
                float u = j / (float) per, u2 = (j + 1) / (float) per;
                float va = spline(smooth[i - 1], smooth[i], smooth[i + 1], smooth[i + 2], u), vb = spline(smooth[i - 1], smooth[i], smooth[i + 1], smooth[i + 2], u2);
                float la = lo[i] + (lo[i + 1] - lo[i]) * u, ha = hi[i] + (hi[i + 1] - hi[i]) * u;
                quad(x0, Math.round(y(ha, top, ph, 0)), x1, Math.round(y(la, top, ph, 0)), Colors.alpha(heat(ha), 0.22f));
                column(x0, x1, y(va, top, ph, t), y(vb, top, ph, t), t, ph, heat(Math.max(va, vb)), 0);
            }
        }
        // Настоящие подвисания — отдельными метками, чтобы сглаживание их не спрятало.
        for (int i = 2; i + 1 < n; i++) {
            if (weight[i] <= 0 || Float.isNaN(smooth[i])) continue;
            if (max[i] < Math.max(28, smooth[i] * 1.8f) || max[i] < max[i - 1] || max[i] <= max[i + 1]) continue;
            int x0 = pw - shift + step - (n - 2 - i) * step + step / 2, r = Math.max(1, Math.round(px * 0.9f));
            if (x0 < r || x0 >= pw - r) continue;
            int yy = Math.round(y(max[i], top, ph, 2));
            quad(x0, yy, x0 + Math.max(1, Math.round(px * 0.5f)), ph, Colors.alpha(cfg.badColor, 0.45f));
            quad(x0 - r + 1, Math.max(0, yy - r), x0 + r, Math.max(0, yy - r) + 2 * r - 1, cfg.badColor);
        }
        return top;
    }

    private static float spline(float a, float b, float c, float d, float u) {
        return 0.5f * (2 * b + (c - a) * u + (2 * a - 5 * b + 4 * c - d) * u * u + (3 * b - a - 3 * c + d) * u * u * u);
    }

    // ---------- рисование

    private static float y(float ms, float top, int ph, float t) {
        return (ph - t) * (1 - Math.max(0, Math.min(1, ms / top)));
    }

    private void targets(int pw, int ph, float top, int t, int color) {
        if (!cfg.graphTarget) return;
        for (float ms : new float[]{16.67f, 33.33f}) {
            if (ms >= top * 0.96f) continue;
            int yy = Math.round(ph - ph * ms / top);
            quad(0, yy, pw, yy + t, color);
        }
    }

    /** Отрезок линии в одном столбце: края по высоте сглажены, под линией — заливка. */
    private void column(int x0, int x1, float ya, float yb, float t, int ph, int color, float fill) {
        if (x1 <= x0) return;
        float a = Math.min(ya, yb), b = Math.max(ya, yb) + t;
        if (cfg.graphStyle == HudConfig.GraphStyle.AREA && fill > 0) {
            int f0 = Math.round(b);
            int mid = f0 + (ph - f0) / 2;
            quad(x0, f0, x1, mid, Colors.alpha(color, fill));
            quad(x0, mid, x1, ph, Colors.alpha(color, fill * 0.45f));
        }
        int i0 = (int) Math.floor(a), i1 = (int) Math.floor(b);
        if (i0 == i1) {
            quad(x0, i0, x1, i0 + 1, Colors.alpha(color, b - a));
            return;
        }
        quad(x0, i0, x1, i0 + 1, Colors.alpha(color, 1 - (a - i0)));
        quad(x0, i0 + 1, x1, i1, color);
        quad(x0, i1, x1, i1 + 1, Colors.alpha(color, b - i1));
    }

    private void quad(int x0, int y0, int x1, int y1, int color) {
        if (x1 <= x0 || y1 <= y0 || (color >>> 24) == 0) return;
        if ((k + 1) * 5 > q.length) q = Arrays.copyOf(q, q.length * 2);
        int i = k * 5;
        q[i] = x0;
        q[i + 1] = y0;
        q[i + 2] = x1;
        q[i + 3] = y1;
        q[i + 4] = color;
        k++;
    }

    private int heat(float ms) {
        if (!cfg.colorByValue || ms < 20) return cfg.fpsColor;
        if (ms < 40) return Colors.mix(cfg.fpsColor, cfg.warnColor, (ms - 20) / 20f);
        return Colors.mix(cfg.warnColor, cfg.badColor, Math.min(1, (ms - 40) / 60f));
    }
}
