package lagfinder.mixins.client;

import net.minecraft.client.Minecraft;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import lagfinder.client.ClientScanner;
import lagfinder.core.ProfileSession;

@Mixin(Minecraft.class)
public abstract class MixinMinecraft {

    @Inject(method = "runTick", at = @At("HEAD"), require = 1)
    private void lagfinder$frameStart(boolean renderLevel, CallbackInfo ci) {
        ClientScanner.INSTANCE.onFrameStart();
    }

    @WrapOperation(
        method = "runTick",
        at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/systems/RenderSystem;limitDisplayFPS(I)V", remap = false))
    private void lagfinder$limit(int fps, Operation<Void> original) {
        ProfileSession session = ProfileSession.current();
        if (session == null) {
            original.call(fps);
            return;
        }
        long start = System.nanoTime();
        original.call(fps);
        session.addWait(System.nanoTime() - start);
    }
}
