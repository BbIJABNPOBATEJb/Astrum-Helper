package net.astrum.helper.core.net;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

/** Запрос статуса сервера Minecraft, как в списке серверов: жив ли он, сколько игроков, какой пинг. */
public final class StatusPing {

    public record Result(boolean ok, double connectMs, double pingMs, String version, int protocol, int online, int max,
                         NetError error, String message) {
    }

    private StatusPing() {
    }

    public static Result ping(String address, int port, String handshakeHost, int protocol, int timeoutMs) {
        long start = System.nanoTime();
        double connect = 0;
        try (Socket s = new Socket()) {
            s.setTcpNoDelay(true);
            s.setSoTimeout(timeoutMs);
            s.connect(new InetSocketAddress(address, port), timeoutMs);
            connect = (System.nanoTime() - start) / 1e6;
            DataOutputStream out = new DataOutputStream(s.getOutputStream());
            DataInputStream in = new DataInputStream(s.getInputStream());
            ByteArrayOutputStream hs = new ByteArrayOutputStream();
            varint(hs, 0);
            varint(hs, protocol);
            byte[] h = handshakeHost.getBytes(StandardCharsets.UTF_8);
            varint(hs, h.length);
            hs.write(h);
            hs.write(port >>> 8);
            hs.write(port & 255);
            varint(hs, 1);
            packet(out, hs.toByteArray());
            packet(out, new byte[]{0});
            out.flush();
            int len = varint(in);
            if (len <= 0 || len > 1 << 20) throw new IOException("bad status length " + len);
            byte[] body = new byte[len];
            in.readFully(body);
            DataInputStream b = new DataInputStream(new java.io.ByteArrayInputStream(body));
            varint(b);
            byte[] js = new byte[Math.min(varint(b), len)];
            b.readFully(js);
            ByteArrayOutputStream pg = new ByteArrayOutputStream();
            varint(pg, 1);
            for (int i = 0; i < 8; i++) pg.write(i);
            long t = System.nanoTime();
            packet(out, pg.toByteArray());
            out.flush();
            double ping;
            try {
                varint(in);
                ping = (System.nanoTime() - t) / 1e6;
            } catch (IOException e) {
                ping = connect;
            }
            JsonObject o = JsonParser.parseString(new String(js, StandardCharsets.UTF_8)).getAsJsonObject();
            JsonObject v = obj(o, "version"), p = obj(o, "players");
            return new Result(true, connect, ping, v == null ? "" : str(v, "name"), v == null ? -1 : num(v, "protocol"),
                    p == null ? -1 : num(p, "online"), p == null ? -1 : num(p, "max"), NetError.NONE, null);
        } catch (Throwable t) {
            return new Result(false, connect, 0, "", -1, -1, -1, NetError.of(t), t.getClass().getSimpleName() + ": " + t.getMessage());
        }
    }

    private static JsonObject obj(JsonObject o, String k) {
        JsonElement e = o.get(k);
        return e != null && e.isJsonObject() ? e.getAsJsonObject() : null;
    }

    private static String str(JsonObject o, String k) {
        return o.has(k) && o.get(k).isJsonPrimitive() ? o.get(k).getAsString() : "";
    }

    private static int num(JsonObject o, String k) {
        try {
            return o.get(k).getAsInt();
        } catch (RuntimeException e) {
            return -1;
        }
    }

    private static void packet(DataOutputStream out, byte[] body) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        varint(b, body.length);
        b.write(body);
        out.write(b.toByteArray());
    }

    static void varint(ByteArrayOutputStream o, int v) {
        while ((v & ~0x7F) != 0) {
            o.write(v & 0x7F | 0x80);
            v >>>= 7;
        }
        o.write(v);
    }

    static int varint(DataInputStream in) throws IOException {
        int r = 0;
        for (int i = 0; i < 5; i++) {
            int b = in.readUnsignedByte();
            r |= (b & 0x7F) << 7 * i;
            if ((b & 0x80) == 0) return r;
        }
        throw new IOException("bad varint");
    }
}
