package net.astrum.helper.core.diag;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Атласы текстур после последней загрузки ресурсов: размер, сколько картинок, предел видеокарты и что пришлось уменьшить.
 * <p>
 * Игра склеивает картинки пака в большие текстуры-атласы. Атлас больше, чем принимает видеокарта, не собирается
 * («Unable to fit»), и пак не включается целиком. Тогда мод уменьшает крупные картинки и собирает атлас ещё раз.
 */
public final class Atlases {

    /** Атлас собран. {@code cap} — до скольких пикселей по большей стороне уменьшены картинки (0 — не уменьшались). */
    public record Atlas(int width, int height, int sprites, int max, int cap, int shrunk) {
    }

    private static final Map<String, Atlas> ATLASES = new ConcurrentHashMap<>();
    private static volatile int max;
    private static volatile int glMax;
    private static volatile String failed = "";

    private Atlases() {
    }

    public static void stitched(String id, int width, int height, int sprites, int maxSize, int cap, int shrunk) {
        ATLASES.put(id, new Atlas(width, height, sprites, maxSize, cap, shrunk));
        max = maxSize;
        if (id.equals(failed)) failed = "";
    }

    /** Атлас не собрался даже с уменьшенными картинками. */
    public static void failed(String id, int maxSize) {
        failed = id;
        max = maxSize;
    }

    /** Предел, с которым игра собирает атласы (проверен ею самой на видеокарте). */
    public static void limit(int size) {
        max = size;
    }

    /** Предел, который сообщил драйвер (OpenGL), — игра могла взять меньше, если проверка размера не прошла. */
    public static void glMax(int size) {
        glMax = size;
    }

    public static int max() {
        return max;
    }

    public static int glMax() {
        return glMax;
    }

    public static String failed() {
        return failed;
    }

    /** Сколько картинок уменьшено во всех атласах и до какого размера (самый сильный). */
    public static int shrunk() {
        return ATLASES.values().stream().mapToInt(Atlas::shrunk).sum();
    }

    public static int cap() {
        return ATLASES.values().stream().filter(a -> a.cap > 0).mapToInt(Atlas::cap).min().orElse(0);
    }

    /** Для отчёта: предел видеокарты и атласы крупнее 1024. */
    public static Map<String, Object> describe() {
        Map<String, Object> out = new LinkedHashMap<>();
        if (max > 0) out.put("max", max);
        if (glMax > 0) out.put("gl_max", glMax);
        if (!failed.isEmpty()) out.put("failed", failed);
        Map<String, Object> list = new LinkedHashMap<>();
        ATLASES.entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(e -> {
            Atlas a = e.getValue();
            if (a.width * a.height <= 1024 * 1024 && a.shrunk == 0) return;
            list.put(e.getKey().replace("minecraft:textures/atlas/", "").replace(".png", ""),
                    a.width + "x" + a.height + ", " + a.sprites + (a.shrunk > 0 ? ", уменьшено " + a.shrunk + " до " + a.cap : ""));
        });
        if (!list.isEmpty()) out.put("atlases", list);
        return out;
    }
}
