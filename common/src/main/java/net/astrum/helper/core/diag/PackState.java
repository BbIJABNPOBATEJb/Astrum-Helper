package net.astrum.helper.core.diag;

import java.util.ArrayList;
import java.util.List;

/** Что известно о серверном ресурспаке в этой сессии. */
public final class PackState {

    public enum Status { NONE, OFFERED, ACCEPTED, DOWNLOADED, APPLIED, DECLINED, FAILED_DOWNLOAD, INVALID_URL, FAILED_RELOAD, DISCARDED, REMOVED }

    public volatile Status status = Status.NONE;
    /** Основной пак: адрес без токена, хеш, обязателен ли. */
    public volatile String url = "";
    public volatile String hash = "";
    public volatile boolean required;
    public volatile long offeredAt;
    public volatile long acceptedAt;
    public volatile long downloadedAt;
    public volatile long finishedAt;
    public volatile int attempts;
    public volatile long bytes = -1;
    public volatile long totalBytes = -1;
    /** Что стоит у сервера в списке: enabled, disabled, prompt. */
    public volatile String serverSetting = "";
    /** Выбран ли пак сейчас и что стоит выше него. */
    public volatile boolean selected;
    public volatile List<String> above = List.of();
    /** Контрольные файлы пака: какой пак их реально даёт. */
    public final List<String> sentinelProblems = new ArrayList<>();
    public volatile int sentinelTotal;
    public volatile String reloadError = "";
    public final List<String> history = new ArrayList<>();

    public synchronized void note(String s) {
        history.add(s);
        while (history.size() > 30) history.remove(0);
    }

    public synchronized List<String> history() {
        return new ArrayList<>(history);
    }

    public synchronized void sentinels(int total, List<String> problems) {
        sentinelTotal = total;
        sentinelProblems.clear();
        sentinelProblems.addAll(problems);
    }

    public synchronized List<String> sentinelProblems() {
        return new ArrayList<>(sentinelProblems);
    }

    public long downloadMs() {
        if (acceptedAt == 0) return 0;
        long end = downloadedAt > 0 ? downloadedAt : finishedAt > 0 ? finishedAt : System.currentTimeMillis();
        return Math.max(0, end - acceptedAt);
    }
}
