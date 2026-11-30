package net.astrum.helper;

import net.astrum.helper.core.kb.Kb;
import net.astrum.helper.core.log.Sanitizer;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SanitizerTest {

    private static final String JWT = "eyJhbGciOiJIUzI1NiJ9.eyJ4dWlkIjoiMjUzNTQ2In0.s0m3S1gn4tur3_value";

    private final Sanitizer s = new Sanitizer(new Sanitizer.Identity("Kw1st_Fan", "0f1e2d3c-4b5a-6978-8796-a5b4c3d2e1f0", "Иван Петров", "DESKTOP-9QX12",
            "C:\\Users\\Иван Петров\\AppData\\Roaming\\.minecraft", "C:\\Users\\Иван Петров", List.of("OtherGuy77", "Ab")),
            h -> Kb.parse("{\"network\":{\"hosts\":[\"astrummc.net\"],\"linkHosts\":[\"atiers.net\"]}}").hostAllowed(h), ip -> ip.equals("80.242.59.85"));

    private String c(String x) {
        return s.clean(x);
    }

    @Test
    void ownNickAndOtherPlayers() {
        assertEquals("Failed for <nick> near <player>", c("Failed for Kw1st_Fan near OtherGuy77"));
        assertEquals("kw1st_fanclub", c("kw1st_fanclub"));
        assertEquals("<nick>", c("KW1ST_FAN"));
        assertEquals("class_746['<name>'/123, l='ClientLevel'", c("class_746['Somebody'/123, l='ClientLevel'"));
        assertEquals("Failed to validate profile key for player: <player>", c("Failed to validate profile key for player: 'RandomGuy'"));
    }

    @Test
    void uuids() {
        assertEquals("<uuid>", c("0f1e2d3c-4b5a-6978-8796-a5b4c3d2e1f0"));
        assertEquals("<uuid>", c("0f1e2d3c4b5a69788796a5b4c3d2e1f0"));
        assertEquals("<uuid> x", c("aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee x"));
        // Хеш пака нужен для разбора и ничего не говорит об игроке.
        assertEquals("d060d020a9a93fd0a6f1c4d79ec5c2f9b4b91e8a", c("d060d020a9a93fd0a6f1c4d79ec5c2f9b4b91e8a"));
    }

    @Test
    void tokens() {
        assertEquals("--accessToken <secret> --version", c("--accessToken " + "abc123 --version"));
        assertFalse(c("Session ID is token:" + JWT).contains("eyJ"));
        assertFalse(c("Authorization: Bearer " + JWT).contains("s0m3S1gn"));
        assertEquals("password=<secret>", c("password=hunter2"));
        assertEquals("<token>", c("QWxhZGRpbjpvcGVuIHNlc2FtZQ1234567890abcdefABCDEF987654"));
    }

    @Test
    void addresses() {
        assertEquals("<ip>", c("192.168.1.15"));
        assertEquals("/<ip>:25565", c("/203.0.113.7:25565"));
        assertEquals("80.242.59.85:25565", c("80.242.59.85:25565"));
        assertEquals("<ip>", c("2a02:6b8:0:1:feed:0ff:fe00:abcd"));
        assertEquals("[12:30:45] ok", c("[12:30:45] ok"));
        assertEquals("OpenGL 4.6.0 NVIDIA 595.79", c("OpenGL 4.6.0 NVIDIA 595.79"));
        assertEquals("driver 32.0.15.9579", c("driver 32.0.15.9579"));
    }

    @Test
    void hosts() {
        assertEquals("Connecting to <host>, 25565", c("Connecting to mc.other-server.gg, 25565"));
        assertEquals("Connecting to astrummc.net, 25565", c("Connecting to astrummc.net, 25565"));
        assertEquals("Connecting to play.astrummc.net, 25565", c("Connecting to play.astrummc.net, 25565"));
        assertEquals("Can't ping <host>", c("Can't ping сервер.рф"));
        assertEquals("java.net.SocketException: Connection reset", c("java.net.SocketException: Connection reset"));
        assertEquals("  at net.minecraft.class_310.method_1523(class_310.java:1393)", c("  at net.minecraft.class_310.method_1523(class_310.java:1393)"));
        assertEquals("io.netty.channel.AbstractChannel", c("io.netty.channel.AbstractChannel"));
    }

    @Test
    void nameSlashAddress() {
        assertEquals("getsockopt: <host>/<ip>:25999", c("getsockopt: kubernetes.docker.internal/127.0.0.1:25999"));
        assertEquals("refused: astrummc.net/80.242.59.85:25565", c("refused: astrummc.net/80.242.59.85:25565"));
        assertEquals("timed out: server.astrummc.net./80.242.59.85:25565", c("timed out: server.astrummc.net./80.242.59.85:25565"));
        assertEquals("x <host>/<ip>:1", c("x vasya-pc/10.0.0.2:1"));
    }

    @Test
    void urls() {
        assertEquals("https://static.astrummc.net/files/rp/resourcepack.zip", c("https://static.astrummc.net/files/rp/resourcepack.zip?u=Kw1st_Fan"));
        // В ссылке пробы зашиты UUID и ник — токен прячем.
        assertEquals("https://api.astrummc.net/rp/<token>", c("https://api.astrummc.net/rp/MGYxZTJkM2MtNGI1YS02OTc4Okt3MXN0X0ZhbjoxNzAw.c2lnbmF0dXJl.zip"));
        assertEquals("<url>", c("http://evil.example.com/a?token=1"));
    }

    @Test
    void paths() {
        assertEquals("<game>\\mods\\x.jar", c("C:\\Users\\Иван Петров\\AppData\\Roaming\\.minecraft\\mods\\x.jar"));
        assertEquals("<game>/logs", c("C:/Users/Иван Петров/AppData/Roaming/.minecraft/logs"));
        assertEquals("<home>\\Desktop", c("C:\\Users\\Иван Петров\\Desktop"));
        assertEquals("D:\\Users\\<user>\\a", c("D:\\Users\\vasya\\a"));
        assertEquals("/home/<user>/x", c("/home/vasya/x"));
        assertEquals("PC <pc>", c("PC DESKTOP-9QX12"));
    }

    @Test
    void chatNeverLeaves() {
        assertTrue(Sanitizer.isChat("[System] [CHAT] привет"));
        assertEquals("<chat>", c("[Render thread/INFO]: [CHAT] <Petya> мой пароль 123"));
    }

    @Test
    void mail() {
        assertEquals("<mail>", c("vasya.pupkin@mail.ru"));
    }
}
