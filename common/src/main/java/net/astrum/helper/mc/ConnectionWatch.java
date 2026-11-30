package net.astrum.helper.mc;

import net.astrum.helper.Helper;
import net.astrum.helper.core.diag.Kind;
import net.astrum.helper.core.diag.Problem;
import net.astrum.helper.core.kb.Kb;
import net.astrum.helper.core.log.LogCapture;

/** Следит за подключением к Astrum: куда идём, на каком этапе, когда был последний пакет, чем кончилось. */
public final class ConnectionWatch {

    private static volatile String host;
    private static volatile int port;
    private static volatile boolean astrum;
    private static volatile String phase = "menu";
    private static volatile long connectAt;
    private static volatile long playAt;
    private static volatile long lastPacket;
    private static volatile Throwable error;
    private static volatile long errorAt;
    private static volatile Object connection;
    private static long lagAt;
    private static long tickAt;
    private static long calmAt;
    private static int goneTicks;
    private static Object lastScreen;

    private ConnectionWatch() {
    }

    public static void connecting(String h, int p) {
        host = h;
        port = p;
        astrum = Kb.get().astrum(h);
        phase = "connect";
        connectAt = System.currentTimeMillis();
        playAt = 0;
        lastPacket = 0;
        error = null;
        connection = null;
        Live.reset();
        if (astrum) PackWatch.newConnection();
    }

    /** Пакет от сервера; этап берём из самого соединения. */
    public static void packet(Object conn, String protocol) {
        if (protocol.equals("status") || protocol.equals("handshake")) return;
        connection = conn;
        lastPacket = System.nanoTime();
        if (!protocol.equals(phase)) {
            phase = protocol;
            if (protocol.equals("play") && playAt == 0) {
                playAt = System.currentTimeMillis();
                if (astrum) Helper.onJoinedAstrum();
            }
        }
    }

    public static void failure(String protocol, Throwable t) {
        if (protocol.equals("status") || protocol.equals("handshake")) return;
        error = t;
        errorAt = System.currentTimeMillis();
        Hello.failure(t);
    }

    public static String host() {
        return host;
    }

    public static int port() {
        return port;
    }

    /** Подключаемся к Astrum или уже на нём. */
    public static boolean onAstrum() {
        return astrum && !phase.equals("menu");
    }

    public static boolean lastWasAstrum() {
        return astrum;
    }

    public static boolean inPlay() {
        return phase.equals("play");
    }

    public static String phase() {
        return phase;
    }

    public static Object connection() {
        return connection;
    }

    /** Сколько мс сервер ничего не присылал; -1 — не на сервере. */
    public static long silenceMs() {
        return lastPacket == 0 || phase.equals("menu") ? -1 : (System.nanoTime() - lastPacket) / 1_000_000;
    }

    /** Игрок вышел сам. */
    public static void left() {
        phase = "menu";
        lastPacket = 0;
        connection = null;
    }

    /** Появился экран отключения. */
    public static void disconnected(Object screen, String titleKey, String key, String text) {
        if (screen == lastScreen) return;
        lastScreen = screen;
        String at = phase;
        boolean connected = !at.equals("connect") && !at.equals("menu");
        boolean play = playAt > 0;
        long online = playAt > 0 ? System.currentTimeMillis() - playAt : 0;
        boolean mine = astrum;
        Throwable t = error != null && System.currentTimeMillis() - errorAt < 15_000 ? error : null;
        if (t == null) t = LogCapture.lastThrown("Couldn't connect to server", 5_000);
        long silence = silenceMs();
        left();
        Helper.onLeft();
        if (!mine) return;
        Kind kind = Kind.ofDisconnect(key, text, t, connected, play && at.equals("play"));
        if (kind == null) return;
        Problem p = new Problem(kind).host(host, port).phase(at).reason(key, text).error(t);
        p.onlineMs = online;
        p.put("title_key", titleKey);
        p.put("connect_ms", System.currentTimeMillis() - connectAt);
        if (silence >= 0) p.put("silence_ms", silence);
        Live.describe().forEach(p::put);
        Helper.onProblem(p);
    }

    public static void tick(boolean paused) {
        long now = System.nanoTime();
        // Игра сама стояла (загрузка пака, нехватка памяти): пакеты накопились и ещё не разобраны, сервер тут ни при чём.
        if (now - tickAt > 1_500_000_000L || !Helper.platform().overlayFree()) calmAt = now;
        tickAt = now;
        // Вышли, а знакомого экрана не было: у Lunar и некоторых модов своё главное меню. Причину отключения экран показал бы раньше.
        Object c = connection;
        if (phase.equals("menu") || c == null || Helper.platform().alive(c)) goneTicks = 0;
        else if (++goneTicks > 40) {
            goneTicks = 0;
            left();
            Helper.onLeft();
        }
        if (!onAstrum() || !phase.equals("play") || paused) return;
        Hello.tick(playAt);
        long s = Math.min(silenceMs(), (now - calmAt) / 1_000_000);
        if (s > 9_000 && System.currentTimeMillis() - lagAt > 5 * 60_000 && System.currentTimeMillis() - playAt > 20_000) {
            lagAt = System.currentTimeMillis();
            Problem p = new Problem(Kind.LAG).host(host, port).phase(phase).reason("", "Сервер ничего не присылает уже " + s / 1000 + " с");
            p.put("silence_ms", s);
            Live.describe().forEach(p::put);
            Helper.onProblem(p);
        }
    }
}
