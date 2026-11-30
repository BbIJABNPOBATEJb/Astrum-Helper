package net.astrum.helper.core.net;

import java.net.InetSocketAddress;
import java.net.Socket;

public final class Tcp {

    public record Result(boolean ok, double ms, NetError error, String message) {
    }

    private Tcp() {
    }

    public static Result connect(String host, int port, int timeoutMs) {
        long start = System.nanoTime();
        try (Socket s = new Socket()) {
            s.setTcpNoDelay(true);
            InetSocketAddress a = new InetSocketAddress(host, port);
            if (a.isUnresolved()) return new Result(false, 0, NetError.UNKNOWN_HOST, "не найден адрес");
            start = System.nanoTime();
            s.connect(a, timeoutMs);
            return new Result(true, (System.nanoTime() - start) / 1e6, NetError.NONE, null);
        } catch (Throwable t) {
            return new Result(false, (System.nanoTime() - start) / 1e6, NetError.of(t), t.getClass().getSimpleName() + ": " + t.getMessage());
        }
    }
}
