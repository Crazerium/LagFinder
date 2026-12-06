package lagfinder.mixins;

import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.chunk.LevelChunk;

import org.apache.commons.lang3.mutable.MutableObject;
import org.spongepowered.asm.mixin.Mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

import lagfinder.core.Category;
import lagfinder.core.ProfileSession;
import lagfinder.core.ServerPart;

@Mixin(ChunkMap.class)
public abstract class MixinChunkMap {

    @WrapMethod(method = "playerLoadedChunk")
    private void lagfinder$timeChunkSending(ServerPlayer player, MutableObject<ClientboundLevelChunkWithLightPacket> packet,
        LevelChunk chunk, Operation<Void> original) {
        ProfileSession session = ProfileSession.currentServer();
        if (session == null) {
            original.call(player, packet, chunk);
            return;
        }
        long outer = session.enter();
        long start = System.nanoTime();
        try {
            original.call(player, packet, chunk);
        } finally {
            session.record(Category.SERVER, ServerPart.CHUNK_SENDING, start, outer);
        }
    }
}
