package net.astrum.helper.core.report;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.astrum.helper.core.kb.Kb;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.stream.Stream;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * Отправка отчётов. Если сети нет (а проблема часто именно в сети), одобренный игроком отчёт ждёт на диске
 * и уходит при следующем запуске; хранится не больше пяти и не дольше недели.
 */
public final class Outbox {

    public enum State { IDLE, SENDING, SENT, QUEUED, FAILED }

    public record Result(State state, String code, String message) {
    }

    private static final int MAX_QUEUE = 5;
    private static final long MAX_AGE = 7L * 24 * 3600_000;
    private static final long MIN_GAP = 20_000;
    private static final int MAX_SIZE = 150 * 1024;
    private static final String ALPHABET = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ";
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final ExecutorService POOL = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "AstrumHelper-отчёты");
        t.setDaemon(true);
        return t;
    });

    private static Path dir;
    private static volatile long lastSent;

    private Outbox() {
    }

    public static void init(Path base) {
        dir = base.resolve("outbox");
    }

    /** Короткий код отчёта: игрок может назвать его в тикете, и мы найдём отчёт. Со личностью не связан. */
    public static String newCode() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 6; i++) sb.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
        return sb.toString();
    }

    public static byte[] pack(JsonObject report) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (GZIPOutputStream z = new GZIPOutputStream(out)) {
            z.write(new Gson().toJson(report).getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        return out.toByteArray();
    }

    /** Отправляет в фоне; результат приходит из фонового потока. */
    public static void send(JsonObject report, Consumer<Result> done) {
        POOL.execute(() -> {
            String code = report.get("code").getAsString();
            if (!Kb.get().reportsEnabled()) {
                done.accept(new Result(State.FAILED, code, "Приём отчётов сейчас выключен"));
                return;
            }
            byte[] body = pack(report);
            if (body.length > MAX_SIZE) {
                done.accept(new Result(State.FAILED, code, "Отчёт получился слишком большим"));
                return;
            }
            long wait = lastSent + MIN_GAP - System.currentTimeMillis();
            if (wait > 0) {
                try {
                    Thread.sleep(Math.min(wait, MIN_GAP));
                } catch (InterruptedException e) {
                    return;
                }
            }
            try {
                done.accept(push(code, body));
            } catch (IOException e) {
                keep(code, body);
                done.accept(new Result(State.QUEUED, code, "Сейчас нет связи с приёмником — отправлю при следующем запуске"));
            }
        });
    }

    private static Result push(String code, byte[] body) throws IOException {
        lastSent = System.currentTimeMillis();
        Endpoint.Response r = Endpoint.post("/v1/report", body);
        if (r.code() == 200) {
            String c = code;
            try {
                JsonObject o = JsonParser.parseString(r.text()).getAsJsonObject();
                if (o.has("code")) c = o.get("code").getAsString();
            } catch (RuntimeException ignored) {
            }
            return new Result(State.SENT, c, null);
        }
        if (r.code() == 429) return new Result(State.FAILED, code, "Слишком много отчётов подряд, попробуйте позже");
        if (r.code() >= 500) throw new IOException("HTTP " + r.code());
        return new Result(State.FAILED, code, "Приёмник не принял отчёт (" + r.code() + ")");
    }

    private static void keep(String code, byte[] body) {
        try {
            Files.createDirectories(dir);
            List<Path> files = list();
            while (files.size() >= MAX_QUEUE) Files.deleteIfExists(files.remove(0));
            Files.write(dir.resolve(System.currentTimeMillis() + "_" + code + ".json.gz"), body);
        } catch (IOException ignored) {
        }
    }

    private static List<Path> list() {
        if (dir == null || !Files.isDirectory(dir)) return new ArrayList<>();
        try (Stream<Path> s = Files.list(dir)) {
            return new ArrayList<>(s.filter(p -> p.getFileName().toString().endsWith(".json.gz")).sorted(Comparator.comparing(p -> p.getFileName().toString())).toList());
        } catch (IOException e) {
            return new ArrayList<>();
        }
    }

    public static int queued() {
        return list().size();
    }

    public static void clear() {
        for (Path p : list()) {
            try {
                Files.deleteIfExists(p);
            } catch (IOException ignored) {
            }
        }
    }

    /** Досылает отчёты, которые игрок одобрил раньше, но сети не было. Вызывать из фона. */
    public static void flush() {
        POOL.execute(Outbox::flushNow);
    }

    private static void flushNow() {
        for (Path p : list()) {
            String n = p.getFileName().toString();
            try {
                long at = Long.parseLong(n.substring(0, n.indexOf('_')));
                String code = n.substring(n.indexOf('_') + 1, n.indexOf('.'));
                if (System.currentTimeMillis() - at > MAX_AGE) {
                    Files.deleteIfExists(p);
                    continue;
                }
                byte[] body = Files.readAllBytes(p);
                new GZIPInputStream(new java.io.ByteArrayInputStream(body)).close();
                Result r = push(code, body);
                Files.deleteIfExists(p);
                if (r.state() != State.SENT) System.err.println("[AstrumHelper] отложенный отчёт не принят: " + r.message());
            } catch (IOException e) {
                System.err.println("[AstrumHelper] отложенный отчёт пока не ушёл: " + e);
                return;
            } catch (RuntimeException e) {
                try {
                    Files.deleteIfExists(p);
                } catch (IOException ignored) {
                }
            }
        }
    }
}
