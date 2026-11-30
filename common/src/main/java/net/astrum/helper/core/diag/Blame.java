package net.astrum.helper.core.diag;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Какие моды видны в ошибке: их классы в стеке и их вставки в классы игры (имя мода есть в имени вставленного метода).
 * Это подсказка, а не приговор: мод мог просто оказаться по пути.
 */
public final class Blame {

    /**
     * @param mod    id мода
     * @param frames в скольких строках стека замечен
     * @param first  первая такая строка
     */
    public record One(String mod, int frames, String first) {

        public Map<String, Object> describe() {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("mod", mod);
            m.put("frames", frames);
            m.put("first", first);
            return m;
        }
    }

    private static final Pattern HANDLER = Pattern.compile("\\$([a-z][a-z0-9_-]{1,63})(?=\\$)");
    private static final Pattern FRAME = Pattern.compile("^\\s*at (?:[^/\\s]*//?)?([\\w.$]+)\\.([\\w$<>-]+)\\(");
    /** Игра, Java и загрузчик сами по себе не виноваты. */
    private static final String[] SKIP = {"java.", "javax.", "jdk.", "sun.", "com.sun.", "net.minecraft.", "com.mojang.", "io.netty.", "org.lwjgl.", "it.unimi.", "org.apache.",
            "com.google.", "org.slf4j.", "oshi.", "net.fabricmc.loader.", "org.spongepowered.", "org.joml.", "net.astrum.helper.", "com.llamalad7."};
    private static final int MAX = 12;

    private final Set<String> loaded;
    private final Function<String, String> modOf;
    private final Map<String, String> byPackage = new LinkedHashMap<>();
    private final Map<String, Integer> count = new LinkedHashMap<>();
    private final Map<String, String> first = new LinkedHashMap<>();

    /**
     * @param loaded id загруженных модов
     * @param modOf  в каком моде лежит класс; {@code null} — ни в каком
     */
    public Blame(Set<String> loaded, Function<String, String> modOf) {
        this.loaded = loaded;
        this.modOf = modOf;
    }

    public Blame add(Throwable t) {
        int guard = 0;
        for (Throwable x = t; x != null && guard++ < 6; x = x.getCause() == x ? null : x.getCause()) {
            StackTraceElement[] st = x.getStackTrace();
            for (int i = 0; i < Math.min(60, st.length); i++) frame(st[i].getClassName(), st[i].getMethodName());
        }
        return this;
    }

    /** Текст отчёта о вылете: строки вида {@code at knot//com.example.Mod.method(Mod.java:1)}. */
    public Blame add(String text) {
        if (text == null) return this;
        int n = 0;
        for (String line : text.split("\n")) {
            Matcher m = FRAME.matcher(line);
            if (m.find() && n++ < 200) frame(m.group(1), m.group(2));
        }
        return this;
    }

    private void frame(String cls, String method) {
        Matcher m = HANDLER.matcher(method);
        while (m.find()) if (loaded.contains(m.group(1))) hit(m.group(1), cls, method);
        for (String s : SKIP) if (cls.startsWith(s)) return;
        int dot = cls.lastIndexOf('.');
        // Классы без пакета и лямбды Java ни о чём не говорят.
        if (dot < 0) return;
        String mod = byPackage.computeIfAbsent(cls.substring(0, dot), p -> {
            int d = cls.indexOf('$');
            String found = modOf.apply(d > 0 ? cls.substring(0, d) : cls);
            return found == null ? "" : found;
        });
        if (!mod.isEmpty()) hit(mod, cls, method);
    }

    private void hit(String mod, String cls, String method) {
        count.merge(mod, 1, Integer::sum);
        first.putIfAbsent(mod, cls + "." + method);
    }

    /** Чаще замеченные — первыми. */
    public List<One> list() {
        List<One> out = new ArrayList<>();
        count.forEach((mod, n) -> out.add(new One(mod, n, first.get(mod))));
        out.sort((a, b) -> b.frames() - a.frames());
        return out.size() > MAX ? List.copyOf(out.subList(0, MAX)) : List.copyOf(out);
    }

    public static List<Map<String, Object>> describe(Collection<One> list) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (One o : list) out.add(o.describe());
        return out;
    }
}
