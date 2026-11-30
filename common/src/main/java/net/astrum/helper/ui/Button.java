package net.astrum.helper.ui;

import net.astrum.helper.render.Canvas;
import net.minecraft.network.chat.Component;

/** Кнопка в стиле экранов мода. */
public final class Button {

    public float x0, y0, x1, y1;
    public String label;
    public int color;
    public int icon;
    public boolean enabled = true;
    private float hover;
    private final Runnable action;

    public Button(String label, int color, int icon, Runnable action) {
        this.label = label;
        this.color = color;
        this.icon = icon;
        this.action = action;
    }

    public float width() {
        return Theme.width(Theme.ui(label)) * 0.9f + (icon >= 0 ? 12 : 0) + 18;
    }

    public Button at(float x, float y, float w, float h) {
        x0 = x;
        y0 = y;
        x1 = x + w;
        y1 = y + h;
        return this;
    }

    public void render(Canvas c, double mx, double my, float dt) {
        boolean over = enabled && Theme.in(mx, my, x0, y0, x1, y1);
        hover += ((over ? 1 : 0) - hover) * Math.min(1f, dt * 16f);
        boolean plain = color == 0;
        int bg = plain ? Theme.mix(0xFF2C2C2E, 0xFF3A3A3D, hover) : Theme.mix(color, 0xFFFFFFFF, 0.16f * hover);
        if (!enabled) bg = 0xFF2A2A2C;
        Theme.rrect(c, x0, y0, x1, y1, Math.min(8, (y1 - y0) / 2.2f), bg);
        int fg = !enabled ? Theme.TEXT3 : plain ? Theme.TEXT : 0xFFFFFFFF;
        Component t = Theme.ui(label);
        float k = 0.9f, avail = x1 - x0 - 10 - (icon >= 0 ? 12 : 0);
        float tw = Theme.width(t) * k;
        if (tw > avail) {
            k *= avail / tw;
            tw = avail;
        }
        float total = tw + (icon >= 0 ? 12 : 0);
        float x = (x0 + x1) / 2f - total / 2f, cy = (y0 + y1) / 2f;
        if (icon >= 0) {
            Theme.icon(c, icon, x + 4, cy, 8, fg);
            x += 12;
        }
        Theme.scaled(c, t, x, cy - 4.4f * k, k, fg);
    }

    public boolean click(double mx, double my) {
        if (!enabled || !Theme.in(mx, my, x0, y0, x1, y1)) return false;
        Sounds.play("click");
        action.run();
        return true;
    }
}
