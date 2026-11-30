package net.astrum.helper.core.log;

import java.util.ArrayList;
import java.util.List;

/** Исключение в виде строк ограниченной длины: цепочка причин и верх стека. */
public final class Stacks {

    private Stacks() {
    }

    public static Throwable root(Throwable t) {
        Throwable r = t;
        int guard = 0;
        while (r != null && r.getCause() != null && r.getCause() != r && guard++ < 12) r = r.getCause();
        return r;
    }

    public static String brief(Throwable t) {
        StringBuilder sb = new StringBuilder();
        int guard = 0;
        for (Throwable x = t; x != null && guard < 4; x = x.getCause() == x ? null : x.getCause()) {
            if (guard++ > 0) sb.append(" ← ");
            sb.append(x.getClass().getSimpleName());
            String m = x.getMessage();
            if (m != null) sb.append(": ").append(m.length() > 160 ? m.substring(0, 160) + "…" : m);
        }
        return sb.toString().replace("\r", "").replace("\n", " ⏎ ");
    }

    public static List<String> lines(Throwable t, int framesPerCause) {
        List<String> out = new ArrayList<>();
        int guard = 0;
        for (Throwable x = t; x != null && guard < 5; x = x.getCause() == x ? null : x.getCause()) {
            String m = x.getMessage();
            if (m != null && m.length() > 300) m = m.substring(0, 300) + "…";
            out.add((guard++ > 0 ? "Caused by: " : "") + x.getClass().getName()
                    + (m == null ? "" : ": " + m.replace("\r", "").replace("\n", " ⏎ ")));
            StackTraceElement[] st = x.getStackTrace();
            for (int i = 0; i < Math.min(framesPerCause, st.length); i++) out.add("  at " + st[i]);
            if (st.length > framesPerCause) out.add("  … ещё " + (st.length - framesPerCause));
        }
        return out;
    }
}
