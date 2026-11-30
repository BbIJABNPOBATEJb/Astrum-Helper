package net.astrum.helper.core.diag;

import java.util.LinkedHashMap;
import java.util.Map;

/** Одна проверка и её результат. */
public final class Check {

    public enum Status { WAIT, RUN, OK, INFO, WARN, FAIL, SKIP }

    public interface Body {
        void run(Check c) throws Exception;
    }

    public final String id;
    public final String title;
    final Body body;
    private volatile Status status = Status.WAIT;
    private volatile String summary = "";
    private volatile long ms;
    private final Map<String, Object> data = new LinkedHashMap<>();

    Check(String id, String title, Body body) {
        this.id = id;
        this.title = title;
        this.body = body;
    }

    public Status status() {
        return status;
    }

    public String summary() {
        return summary;
    }

    public long ms() {
        return ms;
    }

    public boolean done() {
        return status != Status.WAIT && status != Status.RUN;
    }

    public void set(Status s, String text) {
        summary = text;
        status = s;
    }

    public synchronized Check put(String k, Object v) {
        if (v != null) data.put(k, v);
        return this;
    }

    public synchronized Map<String, Object> data() {
        return new LinkedHashMap<>(data);
    }

    public synchronized String str(String k) {
        Object v = data.get(k);
        return v == null ? "" : String.valueOf(v);
    }

    void execute() {
        long start = System.nanoTime();
        status = Status.RUN;
        try {
            body.run(this);
            if (!done()) set(Status.OK, summary);
        } catch (Throwable t) {
            put("error", t.getClass().getSimpleName() + ": " + t.getMessage());
            set(Status.SKIP, "Не получилось проверить");
        }
        ms = (System.nanoTime() - start) / 1_000_000;
    }
}
