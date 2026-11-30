package net.astrum.helper.core.kb;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Условие правила базы. Внутри одного объекта все поля должны совпасть; {@code any} — хотя бы одно, {@code not} — ни одного.
 * Поля: mod + version, file (маска *), software, pack, log, value + is/matches, check + is.
 */
public abstract class Rule {

    public abstract boolean test(Facts f);

    static Rule read(JsonObject o) {
        List<Rule> all = new ArrayList<>();
        for (Map.Entry<String, JsonElement> e : o.entrySet()) {
            JsonElement v = e.getValue();
            switch (e.getKey()) {
                case "all" -> all.add(join(v, true));
                case "any" -> all.add(join(v, false));
                case "not" -> {
                    Rule r = read(v.getAsJsonObject());
                    all.add(of(f -> !r.test(f)));
                }
                case "mod" -> all.add(mod(v.getAsString().toLowerCase(Locale.ROOT), Kb.str(o, "version", null)));
                case "file" -> {
                    Pattern p = glob(v.getAsString());
                    all.add(of(f -> f.files.stream().anyMatch(x -> p.matcher(x).matches())));
                }
                case "software" -> all.add(of(f -> f.software.contains(v.getAsString())));
                case "resourcePack" -> {
                    Pattern p = glob(v.getAsString());
                    all.add(of(f -> f.packs.stream().anyMatch(x -> p.matcher(x).matches())));
                }
                case "log" -> {
                    Pattern p = Kb.regex(v.getAsString());
                    all.add(of(f -> f.log.stream().anyMatch(x -> Safe.find(p, x))));
                }
                case "value" -> all.add(value(v.getAsString(), o));
                case "check" -> all.add(of(f -> Kb.strings(o, "is", List.of("fail")).contains(f.checks.getOrDefault(v.getAsString(), ""))));
                case "version", "is", "matches" -> {
                }
                default -> throw new IllegalArgumentException("неизвестное условие " + e.getKey());
            }
        }
        if (all.isEmpty()) throw new IllegalArgumentException("пустое условие");
        return of(f -> all.stream().allMatch(r -> r.test(f)));
    }

    private interface Fn {
        boolean test(Facts f);
    }

    private static Rule of(Fn fn) {
        return new Rule() {
            @Override
            public boolean test(Facts f) {
                return fn.test(f);
            }
        };
    }

    private static Rule join(JsonElement v, boolean and) {
        List<Rule> rs = new ArrayList<>();
        for (JsonElement e : v.getAsJsonArray()) rs.add(read(e.getAsJsonObject()));
        return of(f -> and ? rs.stream().allMatch(r -> r.test(f)) : rs.stream().anyMatch(r -> r.test(f)));
    }

    private static Rule mod(String id, String range) {
        return of(f -> f.mods.containsKey(id) && (range == null || Versions.inRange(f.mods.get(id), range)));
    }

    private static Rule value(String key, JsonObject o) {
        List<String> is = Kb.strings(o, "is", List.of());
        Pattern p = o.has("matches") ? Kb.regex(o.get("matches").getAsString()) : null;
        String range = Kb.str(o, "version", null);
        return of(f -> {
            String v = f.value(key);
            if (!is.isEmpty() && !is.contains(v)) return false;
            if (p != null && !Safe.find(p, v)) return false;
            return range == null || !v.isEmpty() && Versions.inRange(v, range);
        });
    }

    static Pattern glob(String g) {
        StringBuilder sb = new StringBuilder();
        for (char c : g.toCharArray()) {
            if (c == '*') sb.append(".*");
            else if (c == '?') sb.append('.');
            else sb.append(Pattern.quote(String.valueOf(c)));
        }
        return Pattern.compile(sb.toString(), Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    }

    /** Регулярка из сети не должна подвесить игру: ограничиваем длину текста и время поиска. */
    static final class Safe {

        static boolean find(Pattern p, String s) {
            if (s == null || s.isEmpty()) return false;
            String t = s.length() > 2000 ? s.substring(0, 2000) : s;
            try {
                return p.matcher(new Timed(t, System.nanoTime() + 30_000_000L)).find();
            } catch (RuntimeException | StackOverflowError e) {
                return false;
            }
        }

        private record Timed(CharSequence s, long until) implements CharSequence {
            @Override
            public int length() {
                return s.length();
            }

            @Override
            public char charAt(int i) {
                if (System.nanoTime() > until) throw new IllegalStateException("regex timeout");
                return s.charAt(i);
            }

            @Override
            public CharSequence subSequence(int a, int b) {
                return new Timed(s.subSequence(a, b), until);
            }

            @Override
            public String toString() {
                return s.toString();
            }
        }
    }
}
