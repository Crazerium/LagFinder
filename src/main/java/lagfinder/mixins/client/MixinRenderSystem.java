package lagfinder.mixins.client;

import net.minecraft.client.Minecraft;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.systems.RenderSystem;

import lagfinder.core.ProfileSession;

@Mixin(value = RenderSystem.class, remap = false)
public abstract class MixinRenderSystem {

    @WrapOperation(method = "flipFrame", at = @At(value = "INVOKE", target = "Lorg/lwjgl/glfw/GLFW;glfwSwapBuffers(J)V"))
    private static void lagfinder$vsync(long window, Operation<Void> original) {
        ProfileSession session = ProfileSession.current();
        if (session == null || !Minecraft.getInstance().options.enableVsync().get()) {
            original.call(window);
            return;
        }
        long start = System.nanoTime();
        original.call(window);
        session.addWait(System.nanoTime() - start);
    }
}
