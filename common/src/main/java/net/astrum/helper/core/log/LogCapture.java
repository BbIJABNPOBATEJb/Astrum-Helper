package net.astrum.helper.core.log;

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.Appender;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.Logger;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Property;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.function.Consumer;

/** Держит в памяти последние строки лога игры (без чата) — из них собирается вырезка для отчёта. */
public final class LogCapture {

    public record Entry(long time, Level level, String logger, String thread, String message, Throwable thrown) {
    }

    private static final int MAX = 800;
    private static final Deque<Entry> RING = new ArrayDeque<>();
    private static final List<Consumer<Entry>> LISTENERS = new ArrayList<>();
    private static boolean installed;

    private LogCapture() {
    }

    public static synchronized void install() {
        if (installed) return;
        installed = true;
        if (!(LogManager.getRootLogger() instanceof Logger root)) return;
        Appender appender = new AbstractAppender("AstrumHelper", null, null, true, Property.EMPTY_ARRAY) {
            @Override
            public void append(LogEvent e) {
                try {
                    accept(e);
                } catch (Throwable ignored) {
                }
            }
        };
        appender.start();
        root.addAppender(appender);
    }

    private static void accept(LogEvent e) {
        if (e.getLevel().intLevel() > Level.INFO.intLevel()) return;
        String msg = e.getMessage().getFormattedMessage();
        if (msg == null || Sanitizer.isChat(msg)) return;
        if (msg.length() > 600) msg = msg.substring(0, 600) + "…";
        String logger = e.getLoggerName() == null ? "" : e.getLoggerName();
        Entry entry = new Entry(e.getTimeMillis(), e.getLevel(), logger, e.getThreadName(), msg, e.getThrown());
        List<Consumer<Entry>> ls;
        synchronized (RING) {
            RING.addLast(entry);
            while (RING.size() > MAX) RING.removeFirst();
            ls = LISTENERS.isEmpty() ? List.of() : new ArrayList<>(LISTENERS);
        }
        for (Consumer<Entry> l : ls) l.accept(entry);
    }

    public static void listen(Consumer<Entry> listener) {
        synchronized (RING) {
            LISTENERS.add(listener);
        }
    }

    public static List<Entry> since(long time) {
        synchronized (RING) {
            List<Entry> out = new ArrayList<>();
            for (Entry e : RING) if (e.time() >= time) out.add(e);
            return out;
        }
    }

    /** Последнее исключение из лога, в чьём сообщении есть {@code text}, не старше {@code maxAgeMs}. */
    public static Throwable lastThrown(String text, long maxAgeMs) {
        long from = System.currentTimeMillis() - maxAgeMs;
        synchronized (RING) {
            Throwable found = null;
            for (Entry e : RING) {
                if (e.time() >= from && e.thrown() != null && (text == null || e.message().contains(text))) found = e.thrown();
            }
            return found;
        }
    }
}
