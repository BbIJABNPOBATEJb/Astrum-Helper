package net.astrum.helper.core.log;

import org.apache.logging.log4j.Level;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/** Вырезка лога для отчёта: предупреждения и ошибки плюс немного важных строк, без шума и повторов. */
public final class LogExcerpt {

    private static final Pattern INFO_KEEP = Pattern.compile("^(Connecting to |Reloading ResourceManager|Caught error loading|Client disconnected|"
            + "Pack \\d+ |Downloading |Failed |Stopping!|Backend library|LWJGL Version|Using framebuffer|Resource pack |"
            + "Deleted |Recover|Disconnecting)");
    private static final Pattern NOISE = Pattern.compile("^(Duplicate sprite|Missing texture|Unable to (load|resolve)|Couldn't parse item model|Invalid path in pack|Error loading class|"
            + "Failed to load builder|Received passengers|Received packet for unknown (team|scoreboard)|Not all defined tags|Missing (block )?model|Missing sprite|"
            + "File .* does not exist, but is|Could not decode textures|Couldn't find glyph|Method overwrite conflict|@Mixin target|Reference map|"
            + "Ignoring (player info|chat session)|Failed to (validate profile|retrieve profile|fetch Realms)|Couldn't connect to realms|\\[EMF]|\\[ETF]|Force-disabling mixin|"
            + "Unknown (custom packet|recipe)|Signature is missing|Ambiguity between|Ignored duplicate|Texture .* with size|Mip level|Skipping)");

    private LogExcerpt() {
    }

    public static List<String> build(Sanitizer s, long since, int maxLines) {
        return build(s, since, maxLines, false);
    }

    /** @param all взять и обычные строки INFO (для полного отчёта); чата среди них нет — он не попадает в память мода. */
    public static List<String> build(Sanitizer s, long since, int maxLines, boolean all) {
        SimpleDateFormat tf = new SimpleDateFormat("HH:mm:ss");
        Map<String, int[]> counts = new LinkedHashMap<>();
        List<String> out = new ArrayList<>();
        int noise = 0;
        for (LogCapture.Entry e : LogCapture.since(since)) {
            boolean important = e.level().isMoreSpecificThan(Level.WARN);
            if (!important && !all && !INFO_KEEP.matcher(e.message()).find()) continue;
            if (NOISE.matcher(e.message()).find()) {
                noise++;
                continue;
            }
            String key = e.level() + "|" + e.message().replaceAll("\\d+", "#");
            int[] c = counts.computeIfAbsent(key, k -> new int[1]);
            if (++c[0] > 3) continue;
            StringBuilder sb = new StringBuilder();
            sb.append('[').append(tf.format(new Date(e.time()))).append("] [").append(e.level()).append("] ").append(shortLogger(e.logger())).append(": ");
            sb.append(s.clean(cut(e.message(), 320)));
            if (e.thrown() != null) sb.append(" || ").append(s.clean(Stacks.brief(e.thrown())));
            out.add(sb.toString());
        }
        for (Map.Entry<String, int[]> e : counts.entrySet()) {
            if (e.getValue()[0] > 3) out.add("(ещё ×" + (e.getValue()[0] - 3) + ") " + s.clean(cut(e.getKey(), 140)));
        }
        if (noise > 0) out.add("(скрыто обычного шума: " + noise + ")");
        return out.size() > maxLines ? new ArrayList<>(out.subList(out.size() - maxLines, out.size())) : out;
    }

    private static String shortLogger(String l) {
        int i = l.lastIndexOf('.');
        return i >= 0 ? l.substring(i + 1) : l;
    }

    private static String cut(String s, int n) {
        s = s.replace("\r", "").replace("\n", " ⏎ ");
        return s.length() <= n ? s : s.substring(0, n) + "…";
    }
}
