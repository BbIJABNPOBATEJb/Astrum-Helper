package net.astrum.helper.core.diag;

import net.astrum.helper.core.kb.Facts;
import net.astrum.helper.core.kb.Issue;
import net.astrum.helper.core.kb.Kb;
import net.astrum.helper.core.log.LogCapture;
import net.astrum.helper.core.sys.Software;
import org.apache.logging.log4j.Level;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/** Один разбор: проблема, проверки и выводы. Проверки идут в фоне, выводы уточняются после каждой. */
public final class Diagnosis {

    /** Игрок попросил отчёт заранее: он уйдёт, как только проверки закончатся. */
    public volatile boolean sendWhenDone;

    private static final ExecutorService POOL = Executors.newFixedThreadPool(5, r -> {
        Thread t = new Thread(r, "AstrumHelper-проверка");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY + 1);
        return t;
    });

    public final Problem problem;
    public final Env env;
    private final Map<String, Check> checks = new LinkedHashMap<>();
    private final AtomicInteger left = new AtomicInteger();
    private volatile List<Finding> findings = List.of();
    private volatile List<Software.Found> software = List.of();
    private volatile List<String> issueIds = List.of();
    private volatile List<Blame.One> blame = List.of();
    private volatile boolean detailed;
    private volatile boolean started;
    private volatile Runnable onDone = () -> {
    };
    public final long startedAt = System.currentTimeMillis();

    public Diagnosis(Problem problem, Env env) {
        this.problem = problem;
        this.env = env;
        new Checks(this).list().forEach(c -> checks.put(c.id, c));
        left.set(checks.size());
        rethink();
    }

    public void start() {
        if (started) return;
        started = true;
        POOL.execute(() -> {
            details();
            try {
                rethink();
            } catch (Throwable t) {
                System.err.println("[AstrumHelper] вывод не посчитался: " + t);
            }
        });
        for (Check c : checks.values()) {
            POOL.execute(() -> {
                c.execute();
                int n = left.decrementAndGet();
                try {
                    rethink();
                } catch (Throwable t) {
                    System.err.println("[AstrumHelper] вывод не посчитался: " + t);
                }
                if (n == 0) onDone.run();
            });
        }
    }

    public void onDone(Runnable r) {
        onDone = r;
        if (done()) r.run();
    }

    public boolean done() {
        return started && left.get() <= 0;
    }

    public float progress() {
        return checks.isEmpty() ? 1 : 1f - Math.max(0, left.get()) / (float) checks.size();
    }

    public List<Check> checks() {
        return new ArrayList<>(checks.values());
    }

    public Check check(String id) {
        return checks.get(id);
    }

    public Check.Status status(String id) {
        Check c = checks.get(id);
        return c == null ? Check.Status.SKIP : c.status();
    }

    public List<Finding> findings() {
        return findings;
    }

    public List<String> issueIds() {
        return issueIds;
    }

    void software(List<Software.Found> found) {
        software = found;
    }

    public List<Software.Found> software() {
        return software;
    }

    public boolean has(Software.Type type) {
        return software.stream().anyMatch(f -> f.type() == type);
    }

    public String names(Software.Type type) {
        StringBuilder sb = new StringBuilder();
        for (Software.Found f : software) {
            if (f.type() != type) continue;
            if (sb.length() > 0) sb.append(", ");
            sb.append(f.name());
        }
        return sb.toString();
    }

    public Facts facts() {
        Facts f = new Facts();
        env.mods.forEach((k, v) -> f.mods.put(k.toLowerCase(java.util.Locale.ROOT), v));
        f.files.addAll(env.modFiles);
        f.packs.addAll(env.packs);
        for (Software.Found s : software) f.software.add(s.id());
        f.put("mc", env.minecraft).put("loader", env.loader).put("helper", env.helper).put("launcher", env.launcher.name()).put("gpu", env.gpu)
                .put("cpu", env.cpu).put("os", System.getProperty("os.name", "")).put("java", System.getProperty("java.version", ""))
                .put("kind", problem.kind.id()).put("reason", problem.reason).put("phase", problem.phase)
                .put("pack", env.pack.status.name().toLowerCase(java.util.Locale.ROOT));
        env.options.forEach((k, v) -> f.put("option." + k, v));
        if (problem.error != null) f.put("error", net.astrum.helper.core.log.Stacks.brief(problem.error));
        for (Check c : checks.values()) f.checks.put(c.id, c.status().name().toLowerCase(java.util.Locale.ROOT));
        for (LogCapture.Entry e : LogCapture.since(logFrom())) {
            if (e.level().isMoreSpecificThan(Level.WARN)) {
                f.log.add(e.message() + (e.thrown() == null ? "" : " " + net.astrum.helper.core.log.Stacks.brief(e.thrown())));
            }
        }
        return f;
    }

    /** С какого места лога судить: строки прошлых неудач не должны объяснять новую. */
    private long logFrom() {
        long offered = env.pack.offeredAt;
        if (problem.kind.category == Kind.Category.PACK && offered > 0) return Math.min(offered, problem.time) - 5_000;
        return problem.time - (problem.kind.category == Kind.Category.CONNECTION ? 90_000 : 10 * 60_000);
    }

    /** Моды, замеченные в ошибках этого случая. Первый вызов читает подробности — звать в фоне. */
    public List<Blame.One> details() {
        if (!detailed) {
            try {
                Extras x = env.extras();
                Blame b = new Blame(env.mods.keySet(), x.modOf).add(problem.error).add(problem.details.get("crash") instanceof String text ? text : null)
                        .add(problem.details.get("threads") instanceof List<?> l ? l.stream().map(String::valueOf).collect(java.util.stream.Collectors.joining("\n")) : null);
                for (LogCapture.Entry e : LogCapture.since(logFrom())) if (e.thrown() != null && e.level().isMoreSpecificThan(Level.WARN)) b.add(e.thrown());
                blame = b.list();
            } catch (Throwable t) {
                System.err.println("[AstrumHelper] моды в ошибке не найдены: " + t);
            }
            detailed = true;
        }
        return blame;
    }

    public List<Blame.One> blame() {
        return blame;
    }

    private synchronized void rethink() {
        List<Finding> out = new Diagnoser(this).findings();
        List<String> ids = new ArrayList<>();
        Facts facts = facts();
        for (Issue i : Kb.get().issues()) {
            boolean own = i.id.equals(problem.issueId);
            if (!own && !i.matches(facts)) continue;
            ids.add(i.id);
            int weight = own ? 120 : i.exact ? 92 : i.level == Issue.Level.ERROR ? 72 : i.level == Issue.Level.WARN ? 48 : 18;
            Finding f = new Finding("kb:" + i.id, i.level, weight, i.title, i.text);
            for (Issue.Step s : i.steps) f.step(s.text(), s.action());
            out.add(f);
        }
        out.sort(Comparator.comparingInt((Finding f) -> -f.weight));
        issueIds = ids;
        findings = out;
    }
}
