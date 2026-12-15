package lagfinder.mixins.client;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.world.level.block.entity.BlockEntity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;

import lagfinder.core.Category;
import lagfinder.core.ProfileSession;

@Mixin(BlockEntityRenderDispatcher.class)
public abstract class MixinBlockEntityRenderDispatcher {

    @WrapOperation(
        method = "setupAndRender",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/blockentity/BlockEntityRenderer;render(Lnet/minecraft/world/level/block/entity/BlockEntity;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;II)V"))
    private static void lagfinder$render(BlockEntityRenderer<?> renderer, BlockEntity tile, float partial,
        PoseStack pose, MultiBufferSource buffers, int light, int overlay, Operation<Void> original) {
        ProfileSession session = ProfileSession.current();
        if (session == null) {
            original.call(renderer, tile, partial, pose, buffers, light, overlay);
            return;
        }
        long outer = session.enter();
        long start = System.nanoTime();
        try {
            original.call(renderer, tile, partial, pose, buffers, light, overlay);
        } finally {
            session.record(Category.TILE_RENDER, tile, start, outer);
        }
    }
}
