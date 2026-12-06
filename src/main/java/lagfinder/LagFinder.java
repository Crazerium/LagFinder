package lagfinder;

import org.slf4j.Logger;

import com.mojang.logging.LogUtils;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLEnvironment;

import lagfinder.client.ClientSetup;
import lagfinder.network.Net;
import lagfinder.server.ServerEvents;

@Mod(LagFinder.MODID)
public final class LagFinder {

    public static final String MODID = "lagfinder";
    public static final String NAME = "LagFinder";
    public static final Logger LOG = LogUtils.getLogger();
    public static String version = "";

    public LagFinder(FMLJavaModLoadingContext context) {
        IEventBus modBus = context.getModEventBus();
        version = ModList.get().getModContainerById(MODID)
            .orElseThrow().getModInfo().getVersion().toString();
        Config.register(context, modBus);
        Net.register();
        MinecraftForge.EVENT_BUS.register(ServerEvents.class);
        if (FMLEnvironment.dist == Dist.CLIENT) {
            ClientSetup.init(modBus);
        }
    }
}
