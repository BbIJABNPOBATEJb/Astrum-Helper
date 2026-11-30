package net.astrum.helper;

import net.astrum.helper.core.diag.Kind;
import net.astrum.helper.core.kb.Facts;
import net.astrum.helper.core.kb.Issue;
import net.astrum.helper.core.kb.Kb;
import net.astrum.helper.core.kb.Versions;
import net.astrum.helper.core.net.NetError;
import org.junit.jupiter.api.Test;

import java.net.ConnectException;
import java.net.SocketException;
import java.net.UnknownHostException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CoreTest {

    private static Kind k(String key, String text, Throwable t, boolean connected, boolean play) {
        return Kind.ofDisconnect(key, text, t, connected, play);
    }

    /** Тексты — из настоящих логов клиента. */
    @Test
    void disconnectsFromRealLogs() {
        assertEquals(Kind.CONNECT_REFUSED, k("disconnect.genericReason", "Connection refused: getsockopt: ", null, false, false));
        assertEquals(Kind.CONNECT_TIMEOUT, k("disconnect.genericReason", "Connection timed out: getsockopt: ", null, false, false));
        assertEquals(Kind.CONNECT_TIMEOUT, k("disconnect.genericReason", "", new io.netty.channel.ConnectTimeoutException("connection timed out after 30000 ms"), false, false));
        assertEquals(Kind.DNS, k("disconnect.unknownHost", "Неизвестный хост", null, false, false));
        assertEquals(Kind.DNS, k("disconnect.genericReason", "x", new UnknownHostException("astrummc.net"), false, false));
        assertEquals(Kind.RESET, k("disconnect.genericReason", "Internal Exception: java.net.SocketException: Connection reset", null, true, true));
        assertEquals(Kind.RESET, k("disconnect.genericReason", "Internal Exception: java.net.SocketException: Connection reset", new SocketException("Connection reset"), true, true));
        assertEquals(Kind.CONNECT_RESET, k("disconnect.genericReason", "Connection reset", new SocketException("Connection reset"), false, false));
        assertEquals(Kind.TIMEOUT, k("disconnect.timeout", "Превышено время ожидания", null, true, true));
        assertEquals(Kind.TIMEOUT, k(null, "Timed out", null, true, true));
        assertEquals(Kind.DECODE, k("disconnect.genericReason", "Internal Exception: io.netty.handler.codec.DecoderException: Failed to decode packet 'clientbound/minecraft:system_chat'", null, true, true));
        assertEquals(Kind.DECODE, k(null, "DecoderException : java.lang.IllegalArgumentException: Payload too large @ io.netty", null, true, true));
        assertEquals(Kind.DECODE, k("disconnect.packetError", "Ошибка сетевого протокола", null, true, true));
        assertEquals(Kind.RESTART, k(null, "Server closed", null, true, true));
        assertEquals(Kind.RESTART, k(null, "§fServer closed", null, true, true));
        assertEquals(Kind.RESTART, k(null, "Игра перезапускается", null, true, true));
        assertEquals(Kind.RESTART, k(null, "Прокси сервер перезапускается.", null, true, true));
        assertEquals(Kind.RESTART, k(null, "Сервер перезагружается...", null, true, true));
        assertEquals(Kind.RESTART, k(null, "★ » Нет доступных хабов для подключения.", null, true, false));
        assertEquals(Kind.BANNED, k(null, "Вы были заблокированы на сервере Asᴛʀᴜᴍ", null, true, false));
        assertEquals(Kind.MOD_BLOCKED, k(null, "Вы были кикнуты с сервера hub: У вас был найден запрещенный мод: Freecam!", null, true, true));
        assertEquals(Kind.MOD_BLOCKED, k(null, "The following modifications you have installed are blacklisted:\n\nControlify", null, true, true));
        assertEquals(Kind.PACK_REQUIRED, k("multiplayer.requiredTexturePrompt.disconnect", "Сервер требует специальный набор ресурсов", null, true, true));
        assertEquals(Kind.KICKED, k(null, "▶ Время авторизации истекло.", null, true, true));
        assertEquals(Kind.CLOSED, k("disconnect.endOfStream", "Конец потока", null, true, true));
        assertNull(k("multiplayer.disconnect.duplicate_login", "Вы вошли с другого места", null, true, true));
        assertNull(k("disconnect.transfer", "Перенаправление", null, true, true));
        assertNull(k("connect.aborted", "Прервано", null, false, false));
    }

    @Test
    void errorsRuEn() {
        assertEquals(NetError.REFUSED, NetError.of(new ConnectException("Connection refused: no further information")));
        assertEquals(NetError.TIMEOUT, NetError.of(new SocketException("Попытка установить соединение была безуспешной, т.к. от другого компьютера за требуемое время не получен нужный отклик")));
        assertEquals(NetError.RESET, NetError.of(new SocketException("Удаленный хост принудительно разорвал существующее подключение")));
        assertEquals(NetError.BLOCKED, NetError.of(new SocketException("Permission denied: getsockopt")));
        assertEquals(NetError.RESET, NetError.of(new SocketException("Software caused connection abort: getsockopt")));
        assertEquals(NetError.UNREACHABLE, NetError.of(new SocketException("Network is unreachable: getsockopt")));
        assertEquals(NetError.TIMEOUT, NetError.of(new RuntimeException(new java.net.SocketTimeoutException("Read timed out"))));
    }

    @Test
    void versions() {
        assertTrue(Versions.inRange("1.9.5-mc1.21.11", ">=1.9 <2.0"));
        assertFalse(Versions.inRange("2.0.1", "<2.0"));
        assertTrue(Versions.inRange("21.0.4", ">=21"));
        assertTrue(Versions.inRange("17.0.9", "<21"));
        assertTrue(Versions.inRange("1.0.0+build.3", "=1.0.0"));
    }

    @Test
    void rules() {
        Kb kb = Kb.parse("""
                {"issues":[
                 {"id":"a","title":"t","notify":"startup","when":{"file":"pingfixer*.jar"}},
                 {"id":"b","title":"t","when":{"mod":"okzoomer","version":"<16.1"}},
                 {"id":"c","title":"t","when":{"all":[{"value":"os","matches":"windows"},{"not":{"software":"zapret"}}]}},
                 {"id":"d","title":"t","when":{"check":"dns","is":["fail","warn"]}},
                 {"id":"e","title":"t","kinds":["reset"],"when":{"log":"boom \\\\d+"}},
                 {"id":"off","title":"t","enabled":false,"when":{"mod":"x"}},
                 {"id":"bad","title":"t","when":{"nonsense":"x"}}
                ]}""");
        assertEquals(5, kb.issues().size());
        Facts f = new Facts();
        f.files.add("pingfixertrash.jar");
        f.mods.put("okzoomer", "16.0.0-beta.2");
        f.put("os", "Windows 10");
        f.checks.put("dns", "warn");
        f.log.add("there was a boom 42 here");
        for (Issue i : kb.issues()) assertTrue(i.matches(f.put("kind", "reset")), i.id);
        f.files.clear();
        f.files.add("pingfixertrash.jar.disabled");
        f.mods.put("okzoomer", "16.2");
        f.software.add("zapret");
        f.checks.put("dns", "ok");
        f.put("kind", "timeout");
        for (Issue i : kb.issues()) assertFalse(i.matches(f), i.id);
    }

    @Test
    void evilRegexDoesNotHang() {
        Kb kb = Kb.parse("{\"issues\":[{\"id\":\"e\",\"title\":\"t\",\"when\":{\"log\":\"(a+)+$\"}}]}");
        Facts f = new Facts();
        f.log.add("a".repeat(60) + "!");
        long start = System.currentTimeMillis();
        assertFalse(kb.issues().get(0).matches(f));
        assertTrue(System.currentTimeMillis() - start < 1500);
    }

    @Test
    void builtinBaseIsValid() throws Exception {
        Path p = Path.of("../../kb/kb.json");
        Kb kb = Kb.parse(Files.readString(p));
        int declared = com.google.gson.JsonParser.parseString(Files.readString(p)).getAsJsonObject().getAsJsonArray("issues").size();
        assertEquals(declared, kb.issues().size());
        assertTrue(kb.astrum("astrummc.net"));
        assertTrue(kb.astrum("play.ASTRUMMC.net:25565"));
        assertFalse(kb.astrum("notastrummc.net"));
        assertFalse(kb.astrum("mc.hypixel.net"));
        assertTrue(kb.linkAllowed("https://ds.astrummc.net"));
        assertFalse(kb.linkAllowed("https://evil.com/astrummc.net"));
        assertFalse(kb.linkAllowed("file:///c:/windows"));
        for (Issue i : kb.issues()) for (Issue.Step s : i.steps) assertFalse(s.text().isBlank(), i.id);
    }

    @Test
    void outgoingPacket() {
        net.astrum.helper.core.diag.Problem p = new net.astrum.helper.core.diag.Problem(net.astrum.helper.core.diag.Kind.DECODE)
                .reason("disconnect.genericReason", "Internal Exception: io.netty.handler.codec.EncoderException: Failed to encode packet 'serverbound/minecraft:custom_payload' (astrum_helper:hello/0.2.0/anon)");
        assertEquals("astrum_helper:hello/0.2.0/anon", p.outgoing());
        p.reason("", "Failed to encode packet 'serverbound/minecraft:move_player_pos'");
        assertEquals("serverbound/minecraft:move_player_pos", p.outgoing());
        p.reason("", "Failed to decode packet 'clientbound/minecraft:custom_payload'");
        assertEquals(null, p.outgoing());
    }
}
