package net.astrum.helper.core.net;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;

/** Проба скачивания: отвечает ли сайт, с какой скоростью, верны ли часы. */
public final class Http {

    public record Probe(boolean ok, int code, long read, long length, double firstByteMs, double totalMs, long serverDate,
                        NetError error, String message) {

        /** Скорость в КБ/с по прочитанной части. */
        public double kbps() {
            double ms = totalMs - firstByteMs;
            return read <= 0 || ms <= 1 ? 0 : read / 1024.0 / (ms / 1000.0);
        }
    }

    private Http() {
    }

    public static Probe get(String url, long maxBytes, int timeoutMs, long budgetMs) {
        long start = System.nanoTime();
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) URI.create(url).toURL().openConnection();
            c.setConnectTimeout(timeoutMs);
            c.setReadTimeout(timeoutMs);
            c.setInstanceFollowRedirects(true);
            c.setRequestProperty("User-Agent", "AstrumHelper");
            if (maxBytes > 0) c.setRequestProperty("Range", "bytes=0-" + (maxBytes - 1));
            int code = c.getResponseCode();
            double first = (System.nanoTime() - start) / 1e6;
            long length = c.getContentLengthLong();
            String range = c.getHeaderField("Content-Range");
            if (range != null && range.contains("/")) {
                try {
                    length = Long.parseLong(range.substring(range.indexOf('/') + 1).trim());
                } catch (NumberFormatException ignored) {
                }
            }
            long date = c.getDate();
            long read = 0;
            if (code < 400 && maxBytes > 0) {
                byte[] buf = new byte[16384];
                try (InputStream in = c.getInputStream()) {
                    int n;
                    while (read < maxBytes && (n = in.read(buf, 0, (int) Math.min(buf.length, maxBytes - read))) > 0) {
                        read += n;
                        if ((System.nanoTime() - start) / 1e6 > budgetMs) break;
                    }
                }
            }
            return new Probe(code < 400, code, read, length, first, (System.nanoTime() - start) / 1e6, date,
                    code < 400 ? NetError.NONE : NetError.HTTP, code < 400 ? null : "HTTP " + code);
        } catch (Throwable t) {
            return new Probe(false, 0, 0, 0, 0, (System.nanoTime() - start) / 1e6, 0, NetError.of(t), t.getClass().getSimpleName() + ": " + t.getMessage());
        } finally {
            if (c != null) c.disconnect();
        }
    }
}
