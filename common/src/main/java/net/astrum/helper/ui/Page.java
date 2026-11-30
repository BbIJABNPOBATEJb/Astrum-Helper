package net.astrum.helper.ui;

import net.astrum.helper.render.Canvas;

/** Содержимое экрана мода: не зависит от версии игры. */
public abstract class Page {

    protected int width;
    protected int height;
    protected float time;
    private long lastNanos;

    public void resize(int w, int h) {
        width = w;
        height = h;
    }

    public final void render(Canvas c, int mx, int my) {
        long now = System.nanoTime();
        float dt = lastNanos == 0 ? 0.016f : Math.min(0.1f, (now - lastNanos) / 1e9f);
        lastNanos = now;
        time += dt;
        draw(c, mx, my, dt);
    }

    protected abstract void draw(Canvas c, double mx, double my, float dt);

    public boolean mouseDown(double mx, double my, int button, boolean shift) {
        return false;
    }

    public boolean mouseUp(double mx, double my, int button) {
        return false;
    }

    public boolean mouseDrag(double mx, double my) {
        return false;
    }

    public boolean scroll(double mx, double my, double v) {
        return false;
    }

    public boolean key(int key, boolean ctrl, boolean shift) {
        return false;
    }

    public boolean chr(int cp) {
        return false;
    }

    /** Сейчас набирается текст: клавиши мода не срабатывают. */
    public boolean typing() {
        return false;
    }

    public void closed() {
    }
}
