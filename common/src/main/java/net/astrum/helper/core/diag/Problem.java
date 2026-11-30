package net.astrum.helper.core.diag;

import java.util.LinkedHashMap;
import java.util.Map;

/** Случившаяся проблема: что, где и с какой ошибкой. */
public final class Problem {

    public final Kind kind;
    public final long time = System.currentTimeMillis();
    /** Адрес, который набрал игрок (только Astrum). */
    public String host;
    public int port = 25565;
    /** connect, login, configuration, play, menu. */
    public String phase = "menu";
    public String reason = "";
    public String reasonKey = "";
    public Throwable error;
    /** Сколько игрок был на сервере до сбоя, мс. */
    public long onlineMs;
    /** Прочие подробности для отчёта. */
    public final Map<String, Object> details = new LinkedHashMap<>();
    /** Правило базы, если уведомление про него. */
    public String issueId;

    public Problem(Kind kind) {
        this.kind = kind;
    }

    public Problem host(String host, int port) {
        this.host = host;
        this.port = port;
        return this;
    }

    public Problem phase(String phase) {
        this.phase = phase;
        return this;
    }

    public Problem reason(String key, String text) {
        this.reasonKey = key == null ? "" : key;
        this.reason = text == null ? "" : text;
        return this;
    }

    public Problem error(Throwable t) {
        this.error = t;
        return this;
    }

    public Problem put(String k, Object v) {
        if (v != null) details.put(k, v);
        return this;
    }
}
