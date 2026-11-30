package net.astrum.helper.compat;

import lombok.experimental.UtilityClass;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.resources.Identifier;

@UtilityClass
public class Mc {

    public Identifier id(String id) {
        return Identifier.parse(id);
    }

    public MutableComponent literal(String text) {
        return Component.literal(text);
    }

    public MutableComponent translatable(String key, Object... args) {
        return Component.translatable(key, args);
    }

    public Style font(String id) {
        return withFont(Style.EMPTY, id);
    }

    public Style withFont(Style style, String id) {
        return style.withFont(new FontDescription.Resource(id(id)));
    }

    public String fontId(Style style) {
        return style.getFont() instanceof FontDescription.Resource r ? r.id().toString() : null;
    }

    public net.minecraft.sounds.SoundEvent sound(String id) {
        return net.minecraft.sounds.SoundEvent.createVariableRangeEvent(id(id));
    }

    public void textInput(Object owner, boolean on) {
        //? if >=26.3 {
        /*com.mojang.blaze3d.platform.TextInputManager m = net.minecraft.client.Minecraft.getInstance().textInputManager();
        if (on) m.startTextInput(owner);
        else m.stopTextInput(owner);
        *///?} else if >=26.1 {
        /*com.mojang.blaze3d.platform.TextInputManager m = net.minecraft.client.Minecraft.getInstance().textInputManager();
        if (on) m.startTextInput();
        else m.stopTextInput();
        *///?}
    }

    public String clipboard() {
        String s = net.minecraft.client.Minecraft.getInstance().keyboardHandler.getClipboard();
        return s == null ? "" : s;
    }

    public void setClipboard(String s) {
        net.minecraft.client.Minecraft.getInstance().keyboardHandler.setClipboard(s);
    }
}
