package net.astrum.helper.ui;

import lombok.experimental.UtilityClass;
import net.astrum.helper.Helper;
import net.astrum.helper.compat.Mc;
import net.astrum.helper.config.Settings;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;

import java.util.HashMap;
import java.util.Map;

@UtilityClass
public class Sounds {

    private final Map<String, SoundEvent> EVENTS = new HashMap<>();
    private final Map<String, Long> LAST = new HashMap<>();

    public void play(String name) {
        play(name, 1f);
    }

    public void play(String name, float pitch) {
        Settings.Helper h = Settings.get().helper;
        if (!h.sounds || h.volume <= 0.01f) return;
        long now = System.currentTimeMillis();
        long gap = switch (name) {
            case "hover" -> 45;
            case "tick" -> 35;
            default -> 0;
        };
        Long last = LAST.get(name);
        if (gap > 0 && last != null && now - last < gap) return;
        LAST.put(name, now);
        SoundEvent ev = EVENTS.computeIfAbsent(name, n -> Mc.sound(Helper.ID + ":ui." + n));
        float vol = h.volume * (name.equals("hover") || name.equals("tick") ? 0.55f : 1f);
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(ev, pitch, vol));
    }
}
