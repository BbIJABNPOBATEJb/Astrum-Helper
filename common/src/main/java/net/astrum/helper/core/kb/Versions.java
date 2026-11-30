package net.astrum.helper.core.kb;

/** Сравнение версий и диапазоны вида {@code >=1.2 <2.0}. */
public final class Versions {

    private Versions() {
    }

    public static int compare(String a, String b) {
        String[] x = numbers(a), y = numbers(b);
        for (int i = 0; i < Math.max(x.length, y.length); i++) {
            long p = i < x.length ? num(x[i]) : 0, q = i < y.length ? num(y[i]) : 0;
            if (p != q) return Long.compare(p, q);
        }
        return 0;
    }

    private static String[] numbers(String v) {
        String s = v == null ? "" : v;
        int plus = s.indexOf('+');
        if (plus > 0) s = s.substring(0, plus);
        s = s.replaceAll("^[^0-9]+", "");
        return s.isEmpty() ? new String[0] : s.split("[^0-9]+");
    }

    private static long num(String s) {
        try {
            return s.isEmpty() ? 0 : Long.parseLong(s);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    public static boolean inRange(String version, String range) {
        for (String part : range.trim().split("\\s+")) {
            if (part.isEmpty() || part.equals("*")) continue;
            String op = part.replaceAll("[^<>=!].*$", "");
            int c = compare(version, part.substring(op.length()));
            boolean ok = switch (op) {
                case ">=" -> c >= 0;
                case "<=" -> c <= 0;
                case ">" -> c > 0;
                case "<" -> c < 0;
                case "!=" -> c != 0;
                default -> c == 0;
            };
            if (!ok) return false;
        }
        return true;
    }
}
