package net.astrum.helper;

import net.astrum.helper.core.diag.Blame;
import net.astrum.helper.core.diag.PackScan;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PackScanTest {

    @Test
    void groups() {
        assertEquals(PackScan.Group.SHADERS, PackScan.group("minecraft:shaders/core/text.vsh"));
        assertEquals(PackScan.Group.SHADERS, PackScan.group("minecraft:shaders/include/fog.glsl"));
        assertEquals(PackScan.Group.FONT, PackScan.group("minecraft:font/default.json"));
        assertEquals(PackScan.Group.FONT, PackScan.group("minecraft:textures/font/ascii.png"));
        assertEquals(PackScan.Group.GUI, PackScan.group("minecraft:textures/gui/sprites/hud/hotbar.png"));
        assertEquals(PackScan.Group.ITEMS, PackScan.group("minecraft:items/diamond_sword.json"));
        assertEquals(PackScan.Group.OTHER, PackScan.group("minecraft:textures/block/stone.png"));
    }

    @Test
    void conflictsOnlyAboveServer() {
        Set<String> server = Set.of("minecraft:shaders/core/text.vsh", "minecraft:font/default.json");
        PackScan.Pack top = new PackScan.Pack("file/a.zip", "A", "file", true, true);
        PackScan.Pack low = new PackScan.Pack("file/b.zip", "B", "file", false, false);
        for (PackScan.Pack p : List.of(top, low)) {
            for (String f : List.of("minecraft:shaders/core/text.vsh", "minecraft:textures/block/stone.png", "minecraft:textures/gui/x.png")) p.file(f, server::contains);
        }
        PackScan s = new PackScan();
        s.packs.addAll(List.of(top, low));
        assertEquals(List.of(top), s.conflicting());
        assertEquals(2, s.shaderPacks().size());
        assertEquals("шейдеры: 1", PackScan.words(top.conflicts));
        assertEquals(List.of("minecraft:shaders/core/text.vsh"), top.conflictFiles);
        assertEquals(List.of("minecraft:shaders/core/text.vsh"), low.important, "обычные текстуры поимённо не нужны");
        assertTrue(low.describe().containsKey("compatible"));
        assertTrue(top.describe().get("files").toString().contains("gui=1"));
    }

    @Test
    void blameFromStack() {
        Throwable t = new IllegalStateException("x");
        t.setStackTrace(new StackTraceElement[]{
                new StackTraceElement("net.minecraft.client.gui.Gui", "handler$zbc000$coolhud$draw", "Gui.java", 10),
                new StackTraceElement("net.minecraft.client.gui.Gui", "render", "Gui.java", 20),
                new StackTraceElement("com.example.net.Pinger$Inner", "run", "Pinger.java", 5),
                new StackTraceElement("com.example.net.Pinger", "lambda$run$0", "Pinger.java", 6),
                new StackTraceElement("java.lang.Thread", "run", "Thread.java", 1)});
        List<Blame.One> list = new Blame(Set.of("coolhud", "pinger"), c -> c.equals("com.example.net.Pinger") ? "pinger" : null).add(t).list();
        assertEquals(2, list.size());
        assertEquals("pinger", list.get(0).mod());
        assertEquals(2, list.get(0).frames());
        assertEquals("coolhud", list.get(1).mod());
        assertEquals("com.example.net.Pinger$Inner.run", list.get(0).first());
    }

    @Test
    void blameFromCrashText() {
        String text = "java.lang.NullPointerException\n\tat knot//com.bad.Mod.tick(Mod.java:12)\n\tat knot//net.minecraft.client.Minecraft.tick(Minecraft.java:1)\n"
                + "\tat knot//net.minecraft.client.Minecraft.handler$abc000$other-mod$onTick(Minecraft.java:9)\n";
        List<Blame.One> list = new Blame(Set.of("bad", "other-mod"), c -> c.startsWith("com.bad") ? "bad" : null).add(text).list();
        assertEquals(Set.of("bad", "other-mod"), Set.of(list.get(0).mod(), list.get(1).mod()));
    }
}
