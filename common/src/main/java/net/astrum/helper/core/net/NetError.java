package net.astrum.helper.core.net;

import javax.net.ssl.SSLException;
import java.io.EOFException;
import java.net.ConnectException;
import java.net.NoRouteToHostException;
import java.net.PortUnreachableException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.nio.channels.ClosedChannelException;
import java.security.cert.CertificateExpiredException;
import java.security.cert.CertificateNotYetValidException;
import java.util.Locale;

/** Вид сетевой ошибки: по классу и тексту исключения (Java и Netty, русская и английская Windows). */
public enum NetError {

    NONE, UNKNOWN_HOST, TIMEOUT, REFUSED, UNREACHABLE, BLOCKED, RESET, CLOSED, TLS, CERT_DATE, HTTP, OTHER;

    public static NetError of(Throwable t) {
        if (t == null) return NONE;
        NetError best = OTHER;
        int guard = 0;
        for (Throwable x = t; x != null && guard++ < 10; x = x.getCause() == x ? null : x.getCause()) {
            NetError e = one(x);
            if (e == CERT_DATE) return e;
            if (best == OTHER || best == TLS && e == UNKNOWN_HOST) best = e == OTHER ? best : e;
        }
        return best;
    }

    private static NetError one(Throwable x) {
        String n = x.getClass().getSimpleName();
        String m = x.getMessage() == null ? "" : x.getMessage().toLowerCase(Locale.ROOT);
        if (x instanceof CertificateExpiredException || x instanceof CertificateNotYetValidException) return CERT_DATE;
        if (x instanceof UnknownHostException || n.equals("UnresolvedAddressException") || m.contains("unknown host") || m.contains("неизвестный хост")) return UNKNOWN_HOST;
        if (n.equals("ReadTimeoutException") || n.equals("ConnectTimeoutException") || n.equals("HttpConnectTimeoutException") || n.equals("HttpTimeoutException")) return TIMEOUT;
        NetError byText = text(m);
        if (byText != OTHER) return byText;
        if (x instanceof SocketTimeoutException) return TIMEOUT;
        if (x instanceof NoRouteToHostException || x instanceof PortUnreachableException) return UNREACHABLE;
        if (x instanceof SSLException) return TLS;
        if (x instanceof EOFException || x instanceof ClosedChannelException) return CLOSED;
        if (x instanceof ConnectException && m.isEmpty()) return REFUSED;
        return OTHER;
    }

    /** Разбор текста ошибки, как его видит игрок на экране отключения. */
    public static NetError text(String raw) {
        String m = raw == null ? "" : raw.toLowerCase(Locale.ROOT);
        if (m.contains("refused") || m.contains("отверг")) return REFUSED;
        if (m.contains("permission denied") || m.contains("access denied") || m.contains("запрещен") || m.contains("wsaeacces") || m.contains("operation not permitted")) return BLOCKED;
        if (m.contains("reset") || m.contains("разорвал") || m.contains("принудительно")) return RESET;
        if (m.contains("software caused connection abort") || m.contains("broken pipe") || m.contains("программа на вашем") || m.contains("connection abort")) return RESET;
        if (m.contains("unreachable") || m.contains("no route") || m.contains("недоступн") || m.contains("недостижим")) return UNREACHABLE;
        if (m.contains("timed out") || m.contains("timeout") || m.contains("безуспешной") || m.contains("время ожидания") || m.contains("превышен")) return TIMEOUT;
        if (m.contains("unknown host") || m.contains("неизвестный хост") || m.contains("неизвестный сервер")) return UNKNOWN_HOST;
        if (m.contains("closed") || m.contains("end of stream") || m.contains("закрыт")) return CLOSED;
        if (m.contains("certificate expired") || m.contains("not yet valid") || m.contains("notbefore") || m.contains("notafter")) return CERT_DATE;
        if (m.contains("pkix") || m.contains("ssl") || m.contains("handshake")) return TLS;
        return OTHER;
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }
}
