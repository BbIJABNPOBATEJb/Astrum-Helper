package net.astrum.helper.core.report;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.astrum.helper.core.kb.Kb;

import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManager;
import javax.net.ssl.TrustManagerFactory;
import javax.net.ssl.X509TrustManager;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.Proxy;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Связь с приёмником Astrum по HTTPS. К обычным корневым сертификатам Java добавлен сертификат приёмника
 * ({@code astrumhelper/receiver.crt}); проверка цепочки и имени — стандартная.
 */
public final class Endpoint {

    public record Response(int code, byte[] body, String etag) {

        public String text() {
            return new String(body, StandardCharsets.UTF_8);
        }
    }

    private static final int MAX_BODY = 1 << 20;
    private static List<String> builtin = List.of();
    private static SSLContext ssl;
    private static volatile String last;

    private Endpoint() {
    }

    public static void init() {
        try (InputStream in = Endpoint.class.getResourceAsStream("/astrumhelper/receiver.json")) {
            if (in == null) return;
            JsonObject o = JsonParser.parseString(new String(in.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
            List<String> e = new ArrayList<>();
            o.getAsJsonArray("endpoints").forEach(x -> e.add(x.getAsString()));
            builtin = List.copyOf(e);
        } catch (IOException | RuntimeException ex) {
            System.err.println("[AstrumHelper] адрес приёмника не читается: " + ex);
        }
    }

    /** Адреса по порядку: тот, что сработал в прошлый раз, затем из базы решений, затем встроенные (основной и запасной). */
    public static List<String> all() {
        Set<String> out = new LinkedHashSet<>();
        String override = System.getProperty("astrumhelper.receiver");
        if (override != null) {
            for (String s : override.split(",")) out.add(s);
            return new ArrayList<>(out);
        }
        if (last != null) out.add(last);
        out.addAll(Kb.get().endpoints());
        out.addAll(builtin);
        return new ArrayList<>(out);
    }

    public static Response get(String path, String etag) throws IOException {
        return call("GET", path, null, etag);
    }

    public static Response post(String path, byte[] gzipJson) throws IOException {
        return call("POST", path, gzipJson, null);
    }

    private static Response call(String method, String path, byte[] body, String etag) throws IOException {
        IOException error = new IOException("нет адреса приёмника");
        for (String base : all()) {
            try {
                Response r = one(method, base + path, body, etag);
                last = base;
                return r;
            } catch (IOException e) {
                error = e;
            }
        }
        throw error;
    }

    private static Response one(String method, String url, byte[] body, String etag) throws IOException {
        HttpURLConnection c = (HttpURLConnection) URI.create(url).toURL().openConnection(Proxy.NO_PROXY);
        if (c instanceof HttpsURLConnection https) https.setSSLSocketFactory(context().getSocketFactory());
        c.setConnectTimeout(7000);
        c.setReadTimeout(12000);
        c.setInstanceFollowRedirects(false);
        c.setRequestMethod(method);
        c.setRequestProperty("User-Agent", "AstrumHelper");
        if (etag != null) c.setRequestProperty("If-None-Match", etag);
        try {
            if (body != null) {
                c.setDoOutput(true);
                c.setFixedLengthStreamingMode(body.length);
                c.setRequestProperty("Content-Type", "application/json");
                c.setRequestProperty("Content-Encoding", "gzip");
                c.getOutputStream().write(body);
                c.getOutputStream().close();
            }
            int code = c.getResponseCode();
            InputStream in = code >= 400 ? c.getErrorStream() : c.getInputStream();
            byte[] data = in == null ? new byte[0] : in.readNBytes(MAX_BODY);
            return new Response(code, data, c.getHeaderField("ETag"));
        } finally {
            c.disconnect();
        }
    }

    private static synchronized SSLContext context() throws IOException {
        if (ssl != null) return ssl;
        try {
            KeyStore store = KeyStore.getInstance(KeyStore.getDefaultType());
            store.load(null, null);
            int n = 0;
            for (X509Certificate c : systemRoots()) store.setCertificateEntry("root" + n++, c);
            try (InputStream in = Endpoint.class.getResourceAsStream("/astrumhelper/receiver.crt")) {
                if (in != null) store.setCertificateEntry("astrum", CertificateFactory.getInstance("X.509").generateCertificate(in));
            }
            TrustManagerFactory f = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
            f.init(store);
            SSLContext ctx = SSLContext.getInstance("TLS");
            ctx.init(null, f.getTrustManagers(), null);
            return ssl = ctx;
        } catch (Exception e) {
            throw new IOException("TLS недоступен", e);
        }
    }

    private static X509Certificate[] systemRoots() throws Exception {
        TrustManagerFactory f = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        f.init((KeyStore) null);
        for (TrustManager t : f.getTrustManagers()) if (t instanceof X509TrustManager x) return x.getAcceptedIssuers();
        return new X509Certificate[0];
    }
}
