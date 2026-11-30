package net.astrum.helper.core.diag;

import net.astrum.helper.core.kb.Issue;

import java.util.ArrayList;
import java.util.List;

/** Вывод для игрока: что не так и что сделать. */
public final class Finding {

    public final String id;
    public final Issue.Level level;
    /** Чем больше, тем увереннее и важнее. */
    public final int weight;
    public final String title;
    public final String text;
    public final List<Issue.Step> steps = new ArrayList<>();

    public Finding(String id, Issue.Level level, int weight, String title, String text) {
        this.id = id;
        this.level = level;
        this.weight = weight;
        this.title = title;
        this.text = text;
    }

    public Finding step(String text) {
        return step(text, null);
    }

    public Finding step(String text, String action) {
        steps.add(new Issue.Step(text, action));
        return this;
    }
}
