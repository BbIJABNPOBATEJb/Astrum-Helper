package net.astrum.helper.ui;

import net.astrum.helper.core.diag.Kind;

/** Одно уведомление в углу. */
public final class Notice {

    public final Kind.Category category;
    public final String title;
    public final String text;
    public final String yes;
    public final String never;
    final Runnable onYes;
    final Runnable onNever;
    float anim;
    float age;
    boolean closing;

    public Notice(Kind.Category category, String title, String text, String yes, String never, Runnable onYes, Runnable onNever) {
        this.category = category;
        this.title = title;
        this.text = text;
        this.yes = yes;
        this.never = never;
        this.onYes = onYes;
        this.onNever = onNever;
    }
}
