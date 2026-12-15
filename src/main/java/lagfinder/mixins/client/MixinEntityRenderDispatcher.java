package lagfinder.mixins.client;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.world.entity.Entity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;

import lagfinder.core.Category;
import lagfinder.core.ProfileSession;

@Mixin(EntityRenderDispatcher.class)
public abstract class MixinEntityRenderDispatcher {

    @WrapOperation(
        method = "render",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/entity/EntityRenderer;render(Lnet/minecraft/world/entity/Entity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V"))
    private void lagfinder$render(EntityRenderer<?> renderer, Entity entity, float yaw, float partial,
        PoseStack pose, MultiBufferSource buffers, int light, Operation<Void> original) {
        ProfileSession session = ProfileSession.current();
        if (session == null) {
            original.call(renderer, entity, yaw, partial, pose, buffers, light);
            return;
        }
        long outer = session.enter();
        long start = System.nanoTime();
        try {
            original.call(renderer, entity, yaw, partial, pose, buffers, light);
        } finally {
            session.record(Category.ENTITY_RENDER, entity, start, outer);
        }
    }
}
