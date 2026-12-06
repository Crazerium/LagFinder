package lagfinder.client;

import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;

import lagfinder.network.Net;

/** Puts the client's part in place: the key, the HUD, the highlights, and what is done with the server's messages. */
public final class ClientSetup {

    private ClientSetup() {}

    public static void init(IEventBus modBus) {
        modBus.addListener(KeyHandler::register);
        MinecraftForge.EVENT_BUS.addListener((TickEvent.ClientTickEvent event) -> {
            if (event.phase == TickEvent.Phase.START) {
                ClientScanner.INSTANCE.onClientTick();
                KeyHandler.onClientTick();
            }
        });
        MinecraftForge.EVENT_BUS.addListener((TickEvent.RenderTickEvent event) -> {
            if (event.phase == TickEvent.Phase.START) {
                ClientScanner.INSTANCE.onFrameStart();
            }
        });
        MinecraftForge.EVENT_BUS.addListener(
            (ClientPlayerNetworkEvent.LoggingIn event) -> {
                ClientScanner.INSTANCE.onConnect();
                WorldMsOverlay.INSTANCE.serverChanged();
            });
        MinecraftForge.EVENT_BUS.addListener(
            (ClientPlayerNetworkEvent.LoggingOut event) -> {
                ClientScanner.INSTANCE.onDisconnect();
                WorldMsOverlay.INSTANCE.serverChanged();
            });
        MinecraftForge.EVENT_BUS.addListener(HudOverlay.INSTANCE::onOverlay);
        MinecraftForge.EVENT_BUS.addListener(Highlighter.INSTANCE::onRenderLevel);
        MinecraftForge.EVENT_BUS.addListener(WorldMsOverlay.INSTANCE::onRenderLevel);
        Net.onStatus = ClientScanner.INSTANCE::onStatus;
        Net.onReportPart = ClientScanner.INSTANCE::onReportPart;
        Net.onArchiveCatalog = ClientReports.INSTANCE::onCatalog;
        Net.onArchivePart = ClientReports.INSTANCE::onPart;
    }
}
