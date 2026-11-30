package net.astrum.helper.ui;

import net.astrum.helper.Helper;
import net.astrum.helper.compat.Keybinds;
import net.astrum.helper.core.diag.Kind;
import net.astrum.helper.render.Canvas;
import net.astrum.helper.render.Colors;
import net.minecraft.network.chat.Component;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;

/** Уведомления в правом нижнем углу: «Проблема с подключением? Да | Больше не спрашивать | ✕». */
public final class Notices {

    private static final float W = 204;
    private static final float LIFE = 25f;
    private static final Deque<Notice> QUEUE = new ArrayDeque<>();
    private static Notice current;
    private static long lastNanos;
    private static float x0, y0, x1, y1;
    private static final float[][] BUTTONS = new float[3][4];
    private static boolean hovered;

    private Notices() {
    }

    public static void show(Notice n) {
        // Про одно и то же дважды не спрашиваем: новое уведомление той же темы заменяет старое.
        if (current != null && current.category == n.category && n.category != Kind.Category.MODS) {
            n.anim = current.anim;
            current = n;
            Sounds.play("open");
            return;
        }
        QUEUE.removeIf(q -> q.category == n.category && n.category != Kind.Category.MODS);
        if (QUEUE.size() < 4) QUEUE.add(n);
    }

    public static Notice current() {
        return current;
    }

    public static void clear() {
        QUEUE.clear();
        current = null;
    }

    static void tickNext() {
        if (current == null && !QUEUE.isEmpty() && Helper.platform().overlayFree()) {
            current = QUEUE.poll();
            Sounds.play("open");
        }
    }

    public static void tick() {
        tickNext();
    }

    private static int color(Kind.Category c) {
        return switch (c) {
            case CONNECTION -> Theme.BLUE;
            case PACK -> Theme.PURPLE;
            case LAG -> Theme.ORANGE;
            case CRASH -> Theme.RED;
            case MODS -> Theme.YELLOW;
            case MANUAL -> Theme.GREEN;
        };
    }

    private static int icon(Kind.Category c) {
        return switch (c) {
            case CONNECTION -> Icons.PLUG;
            case PACK -> Icons.PACK;
            case LAG -> Icons.CLOCK;
            case CRASH -> Icons.WARN;
            case MODS -> Icons.MOD;
            case MANUAL -> Icons.CHECK;
        };
    }

    public static void render(Canvas c, boolean cursor, double mx, double my) {
        long now = System.nanoTime();
        float dt = lastNanos == 0 ? 0.016f : Math.min(0.1f, (now - lastNanos) / 1e9f);
        lastNanos = now;
        Notice n = current;
        if (n == null) return;
        n.anim += ((n.closing ? 0 : 1) - n.anim) * Math.min(1f, dt * 10f);
        if (n.closing && n.anim < 0.02f) {
            current = null;
            return;
        }
        List<String> text = n.text.isEmpty() ? List.of() : Theme.wrap(n.text, (int) ((W - 40) / 0.8f), 3);
        List<String> title = Theme.wrapBold(n.title, (int) (W - 34 - 26), 3);
        float h = 12 + title.size() * 11 + text.size() * 9 + 8 + 15 + (cursor ? 0 : 11) + 8;
        float w = W;
        x1 = c.width() - 8 + (1 - n.anim) * (w + 16);
        x0 = x1 - w;
        y1 = c.height() - 8;
        y0 = y1 - h;
        hovered = cursor && Theme.in(mx, my, x0, y0, x1, y1);
        if (!hovered && !n.closing) n.age += dt;
        if (n.age > LIFE) n.closing = true;
        int accent = color(n.category);
        Theme.shadow(c, x0, y0, x1, y1, 12, (int) (150 * n.anim));
        Theme.rrect(c, x0, y0, x1, y1, 12, 0xF8202023);
        Theme.rrect(c, x0 + 9, y0 + 10, x0 + 27, y0 + 28, 5.5f, accent);
        Theme.icon(c, icon(n.category), x0 + 18, y0 + 19, 11, 0xFFFFFFFF);
        float ty = y0 + 11;
        for (String l : title) {
            Theme.text(c, Theme.bold(l), x0 + 34, ty, Theme.TEXT);
            ty += 11;
        }
        for (String l : text) {
            Theme.small(c, Theme.ui(l), x0 + 34, ty + 0.5f, Theme.TEXT2);
            ty += 9;
        }
        ty += 7;
        String[] labels = {n.yes, n.never};
        float total = Theme.width(Theme.ui(n.yes)) * 0.85f + 22 + 5 + Theme.width(Theme.ui(n.never)) * 0.85f + 14;
        // Длинные подписи не помещаются рядом со значком — тогда кнопки начинаются от края.
        float bx = total > W - 34 - 10 ? x0 + Math.max(8, (W - total) / 2f) : x0 + 34;
        for (int i = 0; i < 2; i++) {
            float bw = Theme.width(Theme.ui(labels[i])) * 0.85f + (i == 0 ? 22 : 14);
            BUTTONS[i] = new float[]{bx, ty, bx + bw, ty + 15};
            boolean over = cursor && Theme.in(mx, my, bx, ty, bx + bw, ty + 15);
            int bg = i == 0 ? (over ? Theme.mix(accent, 0xFFFFFFFF, 0.18f) : accent) : (over ? 0xFF48484A : 0xFF343437);
            Theme.rrect(c, bx, ty, bx + bw, ty + 15, 6, bg);
            Component t = Theme.ui(labels[i]);
            Theme.scaled(c, t, bx + bw / 2f - Theme.width(t) * 0.425f, ty + 4, 0.85f, i == 0 ? 0xFFFFFFFF : Theme.TEXT);
            bx += bw + 5;
        }
        float cx = x1 - 13, cy = y0 + 13;
        BUTTONS[2] = new float[]{cx - 8, cy - 8, cx + 8, cy + 8};
        boolean overX = cursor && Theme.in(mx, my, cx - 8, cy - 8, cx + 8, cy + 8);
        Theme.circle(c, cx, cy, 6.5f, overX ? 0xFF5A5A5F : 0xFF343437);
        Theme.icon(c, Icons.CROSS, cx, cy, 7, overX ? 0xFFFFFFFF : Theme.TEXT2);
        if (!cursor) {
            Theme.small(c, Theme.ui("Нажмите " + Keybinds.helperName() + ", чтобы открыть"), x0 + 34, ty + 19, Theme.TEXT2);
        }
        float left = Math.max(0, 1 - n.age / LIFE);
        Theme.rrect(c, x0 + 12, y1 - 3.5f, x0 + 12 + (w - 24) * left, y1 - 2, 0.75f, Colors.alpha(accent, 0.8f * n.anim));
    }

    /** Клик мышью; {@code true} — попал в уведомление. */
    public static boolean click(double mx, double my) {
        Notice n = current;
        if (n == null || n.closing || n.anim < 0.5f || !Theme.in(mx, my, x0, y0, x1, y1)) return false;
        if (hit(0, mx, my)) accept();
        else if (hit(1, mx, my)) {
            n.closing = true;
            Sounds.play("close");
            n.onNever.run();
        } else if (hit(2, mx, my)) {
            n.closing = true;
            Sounds.play("close");
        }
        return true;
    }

    /** «Да» — мышью или клавишей помощника. */
    public static boolean accept() {
        Notice n = current;
        if (n == null || n.closing) return false;
        n.closing = true;
        Sounds.play("click");
        n.onYes.run();
        return true;
    }

    private static boolean hit(int i, double mx, double my) {
        float[] b = BUTTONS[i];
        return Theme.in(mx, my, b[0], b[1], b[2], b[3]);
    }

    /** Координаты кнопок для автопроверок. */
    public static float[][] buttons() {
        return BUTTONS;
    }
}
