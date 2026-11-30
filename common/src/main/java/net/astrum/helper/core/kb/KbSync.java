package net.astrum.helper.core.kb;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.astrum.helper.core.report.Endpoint;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;

/**
 * Свежая база решений с сервера. Принимается только с верной подписью (Ed25519, открытый ключ вшит в мод)
 * и только новее той, что уже есть. Копия хранится на диске, чтобы база была и без сети.
 */
public final class KbSync {

    private static Path cache;
    private static volatile String etag;
    private static volatile long checkedAt;
    private static volatile Runnable onUpdate = () -> {
    };

    private KbSync() {
    }

    public static void init(Path dir, Runnable updated) {
        cache = dir.resolve("kb.signed.json");
        onUpdate = updated;
        Kb.loadBuiltin();
        try {
            if (Files.exists(cache)) apply(Files.readString(cache, StandardCharsets.UTF_8), false);
        } catch (Exception e) {
            System.err.println("[AstrumHelper] сохранённая база решений не подошла: " + e);
        }
    }

    public static long checkedAt() {
        return checkedAt;
    }

    /** Скачивает базу; вызывать не из потока игры. */
    public static boolean refresh() {
        try {
            Endpoint.Response r = Endpoint.get("/v1/kb", etag);
            checkedAt = System.currentTimeMillis();
            if (r.code() == 304) return true;
            if (r.code() != 200) return false;
            apply(r.text(), true);
            etag = r.etag();
            return true;
        } catch (Exception e) {
            System.err.println("[AstrumHelper] база решений не обновилась: " + e);
            return false;
        }
    }

    private static void apply(String envelope, boolean save) throws Exception {
        JsonObject kb = verify(envelope, publicKey());
        if (kb.get("schema").getAsInt() > Kb.SCHEMA) return;
        int rev = kb.has("revision") ? kb.get("revision").getAsInt() : 0;
        if (rev < Kb.get().revision()) return;
        Kb.set(kb);
        if (save) {
            Files.createDirectories(cache.getParent());
            Files.writeString(cache, envelope, StandardCharsets.UTF_8);
        }
        onUpdate.run();
    }

    static JsonObject verify(String envelope, PublicKey key) throws Exception {
        JsonObject o = JsonParser.parseString(envelope).getAsJsonObject();
        byte[] payload = Base64.getDecoder().decode(o.get("payload").getAsString());
        Signature s = Signature.getInstance("Ed25519");
        s.initVerify(key);
        s.update(payload);
        if (!s.verify(Base64.getDecoder().decode(o.get("sig").getAsString()))) throw new SecurityException("подпись базы неверна");
        return JsonParser.parseString(new String(payload, StandardCharsets.UTF_8)).getAsJsonObject();
    }

    static PublicKey publicKey() throws Exception {
        try (InputStream in = KbSync.class.getResourceAsStream("/astrumhelper/kb_public.txt")) {
            if (in == null) throw new IllegalStateException("нет ключа базы");
            byte[] der = Base64.getDecoder().decode(new String(in.readAllBytes(), StandardCharsets.US_ASCII).trim());
            return KeyFactory.getInstance("Ed25519").generatePublic(new X509EncodedKeySpec(der));
        }
    }
}
