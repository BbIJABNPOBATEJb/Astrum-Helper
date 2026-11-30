package net.astrum.helper.ui;

import net.astrum.helper.Helper;
import net.astrum.helper.core.diag.Diagnosis;
import net.astrum.helper.core.report.Report;
import net.astrum.helper.render.Canvas;

import java.util.ArrayList;
import java.util.List;

/** Ровно то, что уйдёт в отчёте, — до отправки. */
public final class ReportPage extends Page {

    private final Button back;
    private final Button copy;
    private final List<String> raw = new ArrayList<>();
    private List<String> lines = List.of();
    private int wrappedFor;
    private String json = "Собираю…";
    private float scroll, target;
    private float copied;

    public ReportPage(Diagnosis d, Runnable close) {
        back = new Button("Назад", Theme.BLUE, -1, close);
        copy = new Button("Скопировать", 0, Icons.COPY, () -> {
            Helper.platform().copy(json);
            copied = 2;
        });
        Helper.background(() -> {
            String s = Report.pretty(Helper.preview(d, "будет при отправке"));
            Helper.onMain(() -> {
                json = s;
                raw.clear();
                raw.addAll(List.of(s.split("\n")));
                wrappedFor = 0;
            });
        });
    }

    @Override
    protected void draw(Canvas c, double mx, double my, float dt) {
        scroll += (target - scroll) * Math.min(1f, dt * 16f);
        copied -= dt;
        c.fill(0, 0, width, height, 0xF20B0B0D);
        Theme.scaled(c, Theme.bold("Что уйдёт в отчёте"), 14, 11, 1.25f, Theme.TEXT);
        boolean full = net.astrum.helper.config.Settings.get().reports.full;
        List<String> head = Theme.wrap(full
                ? "Ровно этот текст и IP-адрес, с которого придёт отчёт. Это полный, НЕ анонимный отчёт: вы сами включили галочку. Токены входа, пароли, чат, чужие ники и адреса других серверов не уходят. Хранится 60 дней; удалить можно раньше — по нику через поддержку."
                : "Ровно этот текст, и больше ничего. Ник, UUID, IP, токены, чат, имя пользователя Windows и адреса других серверов вычищены до отправки. Приёмник не записывает, откуда пришёл отчёт.", (int) ((width - 28) / 0.85f), 4);
        float y = 27;
        for (String l : head) {
            Theme.scaled(c, Theme.ui(l), 14, y, 0.85f, Theme.TEXT2);
            y += 10;
        }
        float top = y + 5, bottom = height - 34;
        Theme.rrect(c, 12, top, width - 12, bottom, 9, Theme.CARD);
        int w = (int) ((width - 48) / 0.75f);
        if (wrappedFor != w) {
            wrappedFor = w;
            List<String> out = new ArrayList<>();
            for (String l : raw) {
                int ind = 0;
                while (ind < l.length() && l.charAt(ind) == ' ') ind++;
                String pad = l.substring(0, ind);
                List<String> parts = Theme.wrap(l.substring(ind), Math.max(60, w - ind * 4), 60);
                for (int i = 0; i < parts.size(); i++) out.add(pad + (i > 0 ? "  " : "") + parts.get(i));
            }
            lines = out;
        }
        c.scissor(12, (int) top + 3, width - 12, (int) bottom - 3);
        float step = 8.5f, ly = top + 7 - scroll;
        for (String l : lines) {
            if (ly > top - 10 && ly < bottom) {
                int ind = 0;
                while (ind < l.length() && l.charAt(ind) == ' ') ind++;
                int color = l.contains("\": ") ? 0xFFC7C7CC : 0xFF9A9AA0;
                Theme.scaled(c, Theme.ui(l.substring(ind)), 22 + ind * 3f, ly, 0.75f, color);
            }
            ly += step;
        }
        c.endScissor();
        float max = Math.max(0, lines.size() * step + 14 - (bottom - top));
        target = Math.max(0, Math.min(max, target));
        if (max > 0) {
            float h = bottom - top - 8, bar = Math.max(16, h * (bottom - top) / (lines.size() * step + 14)), by = top + 4 + (h - bar) * (scroll / max);
            Theme.rrect(c, width - 18, by, width - 16, by + bar, 1, 0x60FFFFFF);
        }
        copy.label = copied > 0 ? "Скопировано" : "Скопировать";
        copy.at(12, height - 26, copy.width(), 18).render(c, mx, my, dt);
        back.at(width - 12 - Math.max(60, back.width()), height - 26, Math.max(60, back.width()), 18).render(c, mx, my, dt);
    }

    @Override
    public boolean mouseDown(double mx, double my, int button, boolean shift) {
        return back.click(mx, my) || copy.click(mx, my);
    }

    @Override
    public boolean scroll(double mx, double my, double v) {
        target -= (float) (v * 40);
        return true;
    }
}
