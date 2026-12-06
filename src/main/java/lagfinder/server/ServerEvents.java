package lagfinder.server;

import net.minecraft.server.level.ServerLevel;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.event.server.ServerStartingEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.event.TickEvent.LevelTickEvent;
import net.minecraftforge.event.TickEvent.Phase;
import net.minecraftforge.event.TickEvent.ServerTickEvent;
import net.minecraftforge.server.permission.events.PermissionGatherEvent;

/** The server's events LagFinder follows: its start and stop, and the ticks where their mixins didn't apply. */
public final class ServerEvents {

    private ServerEvents() {}

    @SubscribeEvent
    public static void onGatherPermissions(PermissionGatherEvent.Nodes event) {
        event.addNodes(Permissions.SCAN, Permissions.TELEPORT);
    }

    @SubscribeEvent
    public static void onServerStarting(ServerStartingEvent event) {
        ServerScanner.INSTANCE.reset();
    }

    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        ServerScanner.INSTANCE.reset();
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onTickStart(ServerTickEvent event) {
        if (event.phase == Phase.START) {
            ServerScanner.INSTANCE.tickEventStarts();
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onTickEnd(ServerTickEvent event) {
        if (event.phase == Phase.END) {
            ServerScanner.INSTANCE.tickEventEnds();
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLevelTickStart(LevelTickEvent event) {
        if (event.phase == Phase.START && event.level instanceof ServerLevel level) {
            ServerScanner.INSTANCE.worldEventStarts(level);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onLevelTickEnd(LevelTickEvent event) {
        if (event.phase == Phase.END && event.level instanceof ServerLevel level) {
            ServerScanner.INSTANCE.worldEventEnds(level);
        }
    }
}
