package net.astrum.helper.mixin;

import net.astrum.helper.compat.ReloadTasks;
import net.minecraft.client.Minecraft;
import net.minecraft.server.packs.resources.ReloadableResourceManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import java.util.concurrent.Executor;

@Mixin(ReloadableResourceManager.class)
public abstract class ReloadableResourceManagerMixin {

    /** Второй исполнитель — поток игры. */
    @ModifyVariable(method = "createReload", at = @At("HEAD"), argsOnly = true, ordinal = 1, require = 0)
    private Executor astrumhelper$steps(Executor game) {
        return game instanceof Minecraft ? ReloadTasks.guard(game) : game;
    }
}
