package net.astrum.helper.core.net;

import javax.naming.directory.Attribute;
import javax.naming.directory.InitialDirContext;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.IDN;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Hashtable;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/** Адрес сервера: через систему (как это делает игра) и напрямую у публичных DNS — чтобы поймать подмену или сломанный DNS. */
public final class Dns {

    public record Srv(String host, int port) {
    }

    private Dns() {
    }

    public static List<String> system(String host) throws UnknownHostException {
        List<String> out = new ArrayList<>();
        for (InetAddress a : InetAddress.getAllByName(IDN.toASCII(host))) if (a instanceof Inet4Address) out.add(a.getHostAddress());
        if (out.isEmpty()) for (InetAddress a : InetAddress.getAllByName(host)) out.add(a.getHostAddress());
        return out;
    }

    /** SRV-запись {@code _minecraft._tcp}, как её ищет игра; {@code null} — нет. */
    public static Srv srv(String host) {
        try {
            Hashtable<String, String> env = new Hashtable<>();
            env.put("java.naming.factory.initial", "com.sun.jndi.dns.DnsContextFactory");
            env.put("java.naming.provider.url", "dns:");
            env.put("com.sun.jndi.dns.timeout.retries", "1");
            env.put("com.sun.jndi.dns.timeout.initial", "2500");
            InitialDirContext ctx = new InitialDirContext(env);
            Attribute a = ctx.getAttributes("_minecraft._tcp." + host, new String[]{"SRV"}).get("srv");
            ctx.close();
            if (a == null || a.size() == 0) return null;
            String[] p = a.get(0).toString().split(" ", 4);
            String h = p[3].endsWith(".") ? p[3].substring(0, p[3].length() - 1) : p[3];
            return new Srv(h, Integer.parseInt(p[2]));
        } catch (Throwable t) {
            return null;
        }
    }

    /** A-записи напрямую у заданного DNS-сервера (UDP), мимо настроек системы. */
    public static List<String> direct(String host, String dnsServer, int timeoutMs) throws IOException {
        byte[] b = query(host, 1, dnsServer, timeoutMs);
        return parse(b, b.length);
    }

    /** SRV-запись напрямую у заданного DNS-сервера. */
    public static Srv directSrv(String host, String dnsServer, int timeoutMs) throws IOException {
        byte[] b = query("_minecraft._tcp." + host, 33, dnsServer, timeoutMs);
        int answers = u16(b, 6), pos = skipName(b, 12, b.length) + 4;
        for (int i = 0; i < answers && pos + 10 <= b.length; i++) {
            pos = skipName(b, pos, b.length);
            int type = u16(b, pos), size = u16(b, pos + 8);
            pos += 10;
            if (type == 33 && size > 7 && pos + size <= b.length) return new Srv(name(b, pos + 6), u16(b, pos + 4));
            pos += size;
        }
        return null;
    }

    private static String name(byte[] b, int pos) throws IOException {
        StringBuilder sb = new StringBuilder();
        int guard = 0;
        while (pos < b.length && guard++ < 128) {
            int l = b[pos] & 255;
            if (l == 0) break;
            if ((l & 0xC0) == 0xC0) {
                pos = u16(b, pos) & 0x3FFF;
                continue;
            }
            if (pos + 1 + l > b.length) throw new IOException("bad dns name");
            if (sb.length() > 0) sb.append('.');
            sb.append(new String(b, pos + 1, l, StandardCharsets.US_ASCII));
            pos += l + 1;
        }
        return sb.toString();
    }

    private static byte[] query(String host, int type, String dnsServer, int timeoutMs) throws IOException {
        int id = ThreadLocalRandom.current().nextInt(0x10000);
        ByteArrayOutputStream q = new ByteArrayOutputStream();
        short2(q, id);
        short2(q, 0x0100);
        short2(q, 1);
        short2(q, 0);
        short2(q, 0);
        short2(q, 0);
        for (String label : IDN.toASCII(host).split("\\.")) {
            byte[] b = label.getBytes(StandardCharsets.US_ASCII);
            q.write(b.length);
            q.write(b, 0, b.length);
        }
        q.write(0);
        short2(q, type);
        short2(q, 1);
        byte[] req = q.toByteArray();
        try (DatagramSocket s = new DatagramSocket()) {
            s.setSoTimeout(timeoutMs);
            s.connect(InetAddress.getByName(dnsServer), 53);
            s.send(new DatagramPacket(req, req.length));
            byte[] buf = new byte[2048];
            DatagramPacket p = new DatagramPacket(buf, buf.length);
            s.receive(p);
            if (p.getLength() < 12 || u16(buf, 0) != id) throw new IOException("bad dns answer");
            return java.util.Arrays.copyOf(buf, p.getLength());
        }
    }

    static List<String> parse(byte[] b, int len) throws IOException {
        List<String> out = new ArrayList<>();
        int questions = u16(b, 4), answers = u16(b, 6), pos = 12;
        for (int i = 0; i < questions; i++) pos = skipName(b, pos, len) + 4;
        for (int i = 0; i < answers && pos + 10 <= len; i++) {
            pos = skipName(b, pos, len);
            if (pos + 10 > len) break;
            int type = u16(b, pos), size = u16(b, pos + 8);
            pos += 10;
            if (type == 1 && size == 4 && pos + 4 <= len) {
                out.add((b[pos] & 255) + "." + (b[pos + 1] & 255) + "." + (b[pos + 2] & 255) + "." + (b[pos + 3] & 255));
            }
            pos += size;
        }
        return out;
    }

    private static int skipName(byte[] b, int pos, int len) throws IOException {
        int guard = 0;
        while (pos < len && guard++ < 128) {
            int l = b[pos] & 255;
            if (l == 0) return pos + 1;
            if ((l & 0xC0) == 0xC0) return pos + 2;
            pos += l + 1;
        }
        throw new IOException("bad dns name");
    }

    private static int u16(byte[] b, int p) {
        return (b[p] & 255) << 8 | b[p + 1] & 255;
    }

    private static void short2(ByteArrayOutputStream o, int v) {
        o.write(v >>> 8 & 255);
        o.write(v & 255);
    }
}
