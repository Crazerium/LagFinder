package lagfinder.compat;

import java.util.function.BooleanSupplier;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;

import lagfinder.core.ProfileSession;

public record GtTickOwner(BlockEntity tile, BooleanSupplier removed) implements BooleanSupplier {

    @Override
    public boolean getAsBoolean() {
        return removed.getAsBoolean();
    }

    public static BooleanSupplier withOwner(BooleanSupplier removed, BlockEntity tile) {
        return new GtTickOwner(tile, removed);
    }

    public static Runnable withTiming(BooleanSupplier removed, Runnable callback) {
        return removed instanceof GtTickOwner owner && owner.tile.getLevel() instanceof ServerLevel
            ? owner.time(callback) : callback;
    }

    private Runnable time(Runnable callback) {
        return () -> {
            ProfileSession session = ProfileSession.currentServer();
            if (session == null) {
                callback.run();
                return;
            }
            long outer = session.enter();
            long start = System.nanoTime();
            try {
                callback.run();
            } finally {
                session.recordTile(tile, start, outer);
            }
        };
    }
}
