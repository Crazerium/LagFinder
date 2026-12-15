package lagfinder.mixins.client;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

import lagfinder.client.ClientDescriber.Task;
import lagfinder.core.Category;
import lagfinder.core.ProfileSession;

@Pseudo
@Mixin(targets = "me.jellysquid.mods.sodium.client.render.chunk.RenderSectionManager", remap = false)
public abstract class MixinRenderSectionManager {

    @WrapMethod(method = "updateChunks(Z)V")
    private void lagfinder$update(boolean immediate, Operation<Void> original) {
        ProfileSession session = ProfileSession.current();
        if (session == null) {
            original.call(immediate);
            return;
        }
        long outer = session.enter();
        long start = System.nanoTime();
        try {
            original.call(immediate);
        } finally {
            session.record(Category.CHUNK_UPDATES, Task.UPDATE_CHUNKS, start, outer);
        }
    }

    @WrapMethod(method = "uploadChunks()V")
    private void lagfinder$upload(Operation<Void> original) {
        ProfileSession session = ProfileSession.current();
        if (session == null) {
            original.call();
            return;
        }
        long outer = session.enter();
        long start = System.nanoTime();
        try {
            original.call();
        } finally {
            session.record(Category.CHUNK_UPDATES, Task.UPLOAD_CHUNKS, start, outer);
        }
    }
}
