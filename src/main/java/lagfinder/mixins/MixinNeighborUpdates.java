package lagfinder.mixins;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

import lagfinder.core.ProfileSession;

@Mixin(BlockBehaviour.BlockStateBase.class)
public abstract class MixinNeighborUpdates {

    @Shadow
    public abstract Block getBlock();

    @WrapMethod(method = "neighborChanged")
    private void lagfinder$timeNeighborUpdate(Level level, BlockPos pos, Block neighbor, BlockPos from, boolean moving,
        Operation<Void> original) {
        ProfileSession session = ProfileSession.currentServer();
        if (session == null) {
            original.call(level, pos, neighbor, from, moving);
            return;
        }
        long outer = session.enter();
        long start = System.nanoTime();
        try {
            original.call(level, pos, neighbor, from, moving);
        } finally {
            session.recordNeighborUpdate(level, getBlock(), pos.getX(), pos.getY(), pos.getZ(), start, outer);
        }
    }
}
