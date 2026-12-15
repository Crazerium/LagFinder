package lagfinder.mixins.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.chunk.ChunkRenderDispatcher;
import net.minecraft.client.renderer.chunk.ChunkRenderDispatcher.RenderChunk;
import net.minecraft.client.renderer.chunk.RenderRegionCache;
import net.minecraft.world.level.lighting.LevelLightEngine;

import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import lagfinder.client.ClientDescriber.Task;
import lagfinder.core.Category;
import lagfinder.core.ProfileSession;

@Mixin(LevelRenderer.class)
public abstract class MixinLevelRenderer {

    @Shadow
    private ClientLevel level;

    @WrapOperation(
        method = "compileChunks",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/chunk/ChunkRenderDispatcher;rebuildChunkSync(Lnet/minecraft/client/renderer/chunk/ChunkRenderDispatcher$RenderChunk;Lnet/minecraft/client/renderer/chunk/RenderRegionCache;)V"))
    private void lagfinder$rebuild(ChunkRenderDispatcher dispatcher, RenderChunk chunk, RenderRegionCache cache,
        Operation<Void> original) {
        ProfileSession session = ProfileSession.current();
        if (session == null) {
            original.call(dispatcher, chunk, cache);
            return;
        }
        long outer = session.enter();
        long start = System.nanoTime();
        try {
            original.call(dispatcher, chunk, cache);
        } finally {
            session.recordSection(level, Task.REBUILD, chunk.getOrigin(), start, outer);
        }
    }

    @WrapOperation(
        method = "compileChunks",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/chunk/ChunkRenderDispatcher$RenderChunk;rebuildChunkAsync(Lnet/minecraft/client/renderer/chunk/ChunkRenderDispatcher;Lnet/minecraft/client/renderer/chunk/RenderRegionCache;)V"))
    private void lagfinder$schedule(RenderChunk chunk, ChunkRenderDispatcher dispatcher, RenderRegionCache cache,
        Operation<Void> original) {
        ProfileSession session = ProfileSession.current();
        if (session == null) {
            original.call(chunk, dispatcher, cache);
            return;
        }
        long outer = session.enter();
        long start = System.nanoTime();
        try {
            original.call(chunk, dispatcher, cache);
        } finally {
            session.recordSection(level, Task.SCHEDULE, chunk.getOrigin(), start, outer);
        }
    }

    @WrapOperation(
        method = "compileChunks",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/chunk/ChunkRenderDispatcher;uploadAllPendingUploads()V"))
    private void lagfinder$upload(ChunkRenderDispatcher dispatcher, Operation<Void> original) {
        ProfileSession session = ProfileSession.current();
        if (session == null) {
            original.call(dispatcher);
            return;
        }
        long outer = session.enter();
        long start = System.nanoTime();
        try {
            original.call(dispatcher);
        } finally {
            session.record(Category.CHUNK_UPDATES, Task.UPLOAD, start, outer);
        }
    }

    @WrapOperation(
        method = "renderLevel",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/ClientLevel;pollLightUpdates()V"))
    private void lagfinder$lightQueue(ClientLevel world, Operation<Void> original) {
        ProfileSession session = ProfileSession.current();
        if (session == null || world.isLightUpdateQueueEmpty()) {
            original.call(world);
            return;
        }
        long outer = session.enter();
        long start = System.nanoTime();
        try {
            original.call(world);
        } finally {
            session.record(Category.LIGHTING, Task.LIGHT_QUEUE, start, outer);
        }
    }

    @WrapOperation(
        method = "renderLevel",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/lighting/LevelLightEngine;runLightUpdates()I"))
    private int lagfinder$lighting(LevelLightEngine engine, Operation<Integer> original) {
        ProfileSession session = ProfileSession.current();
        if (session == null || !engine.hasLightWork()) {
            return original.call(engine);
        }
        long outer = session.enter();
        long start = System.nanoTime();
        try {
            return original.call(engine);
        } finally {
            session.record(Category.LIGHTING, Task.LIGHT_ENGINE, start, outer);
        }
    }
}
