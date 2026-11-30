package net.astrum.helper.mc;

import net.astrum.helper.Helper;
import net.astrum.helper.config.Settings;

import java.util.Locale;

/**
 * Сообщает серверу Astrum, что мод установлен: версию мода и включена ли «полная информация». Больше ничего не передаётся,
 * на другие серверы не отправляется, выключается в настройках («Сообщать серверу о моде»).
 */
public final class Hello {

    public static final String NAMESPACE = "astrum_helper";

    private static Object told;
    private static String last;
    private static long at;

    private Hello() {
    }

    static void tick(long playAt) {
        if (!Settings.get().reports.hello) return;
        Object c = ConnectionWatch.connection();
        long now = System.currentTimeMillis();
        if (c == null || now - playAt < 2_500 || now - at < 4_000) return;
        String m = message(Helper.platform().modVersion(), Settings.get().reports.full);
        if (c == told && m.equals(last)) return;
        told = c;
        last = m;
        at = now;
        Helper.platform().sendHello(NAMESPACE, m);
    }

    /** Канал-приветствие: {@code hello/0.2.0/full}. Только символы, допустимые в имени канала. */
    static String message(String version, boolean full) {
        return "hello/" + version.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9._-]", "-") + "/" + (full ? "full" : "anon");
    }
}
