package net.astrum.helper.mc;

import net.astrum.helper.Helper;
import net.astrum.helper.core.diag.Kind;
import net.astrum.helper.core.diag.Problem;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/** Замечает, что прошлый запуск кончился вылетом во время игры на Astrum. */
public final class CrashWatch {

    private static final Pattern MIXIN_MOD = Pattern.compile("\\$[a-z0-9]{6}\\$([a-z0-9_-]{2,40})\\$");
    private static Path file;
    private static long startedAt;
    private static boolean astrum;

    private CrashWatch() {
    }

    public static void init(Path dir) {
        file = dir.resolve("session.txt");
        startedAt = System.currentTimeMillis();
        try {
            if (Files.exists(file)) {
                String[] p = Files.readString(file, StandardCharsets.UTF_8).trim().split(" ");
                if (p.length >= 3 && p[0].equals("run") && p[2].equals("astrum")) look(Long.parseLong(p[1]));
            }
        } catch (Exception ignored) {
        }
        write("run");
    }

    private static void write(String state) {
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, state + " " + startedAt + " " + (astrum ? "astrum" : "other"), StandardCharsets.UTF_8);
        } catch (IOException ignored) {
        }
    }

    public static void onAstrum(boolean on) {
        if (astrum == on) return;
        astrum = on;
        write("run");
    }

    /** Игра закрыта нормально. */
    public static void closed() {
        write("closed");
    }

    private static void look(long since) {
        Path game = Helper.platform().gameDir();
        Path newest = null;
        long best = since;
        List<Path> candidates = new ArrayList<>();
        for (Path dir : new Path[]{game.resolve("crash-reports"), game}) {
            if (!Files.isDirectory(dir)) continue;
            try (Stream<Path> s = Files.list(dir)) {
                s.filter(x -> {
                    String n = x.getFileName().toString();
                    return n.startsWith("crash-") && n.endsWith(".txt") || n.startsWith("hs_err_pid") && n.endsWith(".log");
                }).forEach(candidates::add);
            } catch (IOException ignored) {
            }
        }
        for (Path p : candidates) {
            try {
                long t = Files.getLastModifiedTime(p).toMillis();
                if (t > best) {
                    best = t;
                    newest = p;
                }
            } catch (IOException ignored) {
            }
        }
        if (newest == null) return;
        Problem p = read(newest);
        if (p != null) Helper.later(p);
    }

    static Problem read(Path f) {
        try {
            List<String> all = new String(Files.readAllBytes(f), StandardCharsets.UTF_8).lines().limit(400).toList();
            boolean jvm = f.getFileName().toString().startsWith("hs_err");
            StringBuilder text = new StringBuilder();
            String head = "", mod = "";
            if (jvm) {
                for (String l : all) {
                    if (text.length() > 4500) break;
                    if (l.startsWith("Command Line") || l.startsWith("java_command") || l.startsWith("Environment Variables") || l.startsWith("Dynamic libraries")) break;
                    if (l.startsWith("#") && l.length() > 3 && head.isEmpty()) head = l.substring(1).trim();
                    if (l.startsWith("# C ") || l.startsWith("# V ")) head += " | " + l.substring(1).trim();
                    text.append(l).append('\n');
                }
            } else {
                boolean stack = false;
                int frames = 0;
                for (String l : all) {
                    if (l.startsWith("-- System Details --") || l.startsWith("-- Affected level") || l.startsWith("-- Last reload")) break;
                    if (text.length() > 4500) break;
                    if (l.startsWith("Description:")) text.append(l).append('\n');
                    if (head.isEmpty() && l.matches("^[\\w.$]+(Exception|Error|Throwable)\\b.*")) {
                        head = l;
                        stack = true;
                    }
                    if (stack && !l.isBlank() && frames++ < 60) text.append(l).append('\n');
                    Matcher m = MIXIN_MOD.matcher(l);
                    if (mod.isEmpty() && m.find() && !m.group(1).startsWith("fabric")) mod = m.group(1);
                }
            }
            Problem p = new Problem(Kind.CRASH).phase("play").reason("", head.length() > 200 ? head.substring(0, 200) : head);
            p.put("crash_type", jvm ? "jvm" : "game").put("crash_head", head).put("crash", text.toString());
            if (!mod.isEmpty()) p.put("crash_mod", mod);
            return p;
        } catch (IOException e) {
            return null;
        }
    }
}
