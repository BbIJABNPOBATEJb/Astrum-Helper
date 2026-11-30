package net.astrum.helper.mc;

import net.astrum.helper.Helper;
import net.astrum.helper.config.Settings;
import net.astrum.helper.core.kb.Kb;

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
        if (!Settings.get().reports.hello || Kb.get().off("hello")) return;
        if (Helper.platform().modVersion().equals(Settings.get().reports.helloBroken)) return;
        Object c = ConnectionWatch.connection();
        long now = System.currentTimeMillis();
        if (c == null || now - playAt < 2_500 || now - at < 4_000 || !Helper.platform().overlayFree()) return;
        String m = message(Helper.platform().modVersion(), Settings.get().reports.full);
        if (c == told && m.equals(last)) return;
        told = c;
        last = m;
        at = now;
        if (!Helper.platform().sendHello(NAMESPACE, m)) broken();
    }

    /** Ошибка соединения (сетевой поток): если она из-за приветствия, второй раз его не отправляем. */
    static void failure(Throwable t) {
        for (int i = 0; t != null && i < 8; i++, t = t.getCause()) {
            if (t.getMessage() == null || !t.getMessage().contains(NAMESPACE + ":")) continue;
            Helper.onMain(Hello::broken);
            return;
        }
    }

    private static void broken() {
        Settings.get().reports.helloBroken = Helper.platform().modVersion();
        Settings.save();
    }

    /** Канал-приветствие: {@code hello/0.2.0/full}. Только символы, допустимые в имени канала. */
    static String message(String version, boolean full) {
        return "hello/" + version.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9._-]", "-") + "/" + (full ? "full" : "anon");
    }
}
