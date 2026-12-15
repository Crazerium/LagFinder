package lagfinder.mixins.client;

import net.minecraft.core.SectionPos;
import net.minecraft.world.level.Level;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalLongRef;

import lagfinder.client.ClientDescriber.Task;
import lagfinder.core.ProfileSession;

@Pseudo
@Mixin(targets = "me.jellysquid.mods.sodium.client.world.WorldSlice", remap = false)
public abstract class MixinWorldSlice {

    @Inject(method = "prepare", at = @At("HEAD"))
    private static void lagfinder$start(Level level, SectionPos section, @Coerce Object cache, CallbackInfoReturnable<?> ci,
        @Share("outer") LocalLongRef outer, @Share("start") LocalLongRef start) {
        ProfileSession session = ProfileSession.current();
        if (session != null) {
            outer.set(session.enter());
            start.set(System.nanoTime());
        }
    }

    @Inject(method = "prepare", at = @At("RETURN"))
    private static void lagfinder$finish(Level level, SectionPos section, @Coerce Object cache, CallbackInfoReturnable<?> ci,
        @Share("outer") LocalLongRef outer, @Share("start") LocalLongRef start) {
        ProfileSession session = ProfileSession.current();
        if (session != null && start.get() != 0) {
            session.recordSection(level, Task.PREPARE, section.origin(), start.get(), outer.get());
        }
    }
}
