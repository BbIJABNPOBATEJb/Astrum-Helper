package net.astrum.helper.core.kb;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Одна известная проблема: по каким признакам узнаём и что советуем. */
public final class Issue {

    /** Когда показывать самому: при запуске игры, при входе на Astrum, только вместе с другой проблемой, никогда (лишь в диагностике). */
    public enum Notify { STARTUP, JOIN, PROBLEM, NEVER }

    public enum Level { ERROR, WARN, INFO }

    public record Step(String text, String action) {
    }

    public final String id;
    public final Level level;
    public final Notify notify;
    /** true — причина известна точно, показывается первой. */
    public final boolean exact;
    public final String title;
    public final String text;
    public final List<Step> steps;
    /** Наступила ли проблема с этой игрой: на какие виды сбоев правило отвечает (пусто — на любые). */
    public final List<String> kinds;
    private final Rule when;

    private Issue(String id, Level level, Notify notify, boolean exact, String title, String text, List<Step> steps, List<String> kinds, Rule when) {
        this.id = id;
        this.level = level;
        this.notify = notify;
        this.exact = exact;
        this.title = title;
        this.text = text;
        this.steps = steps;
        this.kinds = kinds;
        this.when = when;
    }

    static Issue read(JsonObject o) {
        if (o.has("enabled") && !o.get("enabled").getAsBoolean()) return null;
        String id = Kb.str(o, "id", null);
        String title = Kb.str(o, "title", null);
        JsonObject when = Kb.obj(o, "when");
        if (id == null || title == null || when == null) throw new IllegalArgumentException("нет id/title/when");
        List<Step> steps = new ArrayList<>();
        if (o.has("steps")) {
            for (JsonElement e : o.getAsJsonArray("steps")) {
                if (e.isJsonPrimitive()) steps.add(new Step(limit(e.getAsString(), 400), null));
                else steps.add(new Step(limit(Kb.str(e.getAsJsonObject(), "text", ""), 400), Kb.str(e.getAsJsonObject(), "action", null)));
            }
        }
        return new Issue(id, Level.valueOf(Kb.str(o, "level", "warn").toUpperCase(Locale.ROOT)),
                Notify.valueOf(Kb.str(o, "notify", "problem").toUpperCase(Locale.ROOT)),
                o.has("exact") && o.get("exact").getAsBoolean(),
                limit(title, 120), limit(Kb.str(o, "text", ""), 900), steps, Kb.strings(o, "kinds", List.of()), Rule.read(when));
    }

    private static String limit(String s, int n) {
        return s.length() <= n ? s : s.substring(0, n);
    }

    public boolean matches(Facts f) {
        if (!kinds.isEmpty() && !f.value("kind").isEmpty() && !kinds.contains(f.value("kind"))) return false;
        return when.test(f);
    }
}
