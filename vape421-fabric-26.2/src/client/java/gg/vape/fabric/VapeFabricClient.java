package gg.vape.fabric;

import gg.vape.fabric.platform.FabricPlatformServices;
import gg.vape.fabric.screen.VapeFabricMenuScreen;
import gg.vape.fabric.render.FabricFontAtlasServices;
import gg.vape.fabric.render.FabricProjectionServices;
import gg.vape.fabric.render.FabricRenderBridge;
import gg.vape.fabric.render.FabricRenderServices;
import gg.vape.runtime.FontAtlasServices;
import gg.vape.runtime.PlatformServices;
import gg.vape.runtime.ProjectionServices;
import gg.vape.runtime.RenderServices;
import net.fabricmc.api.ClientModInitializer;
import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class VapeFabricClient implements ClientModInitializer {
    private static final String MOD_ID = "vape421";
    private static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    @Override
    public void onInitializeClient() {
        var loader = FabricLoader.getInstance();
        var configDir = loader.getConfigDir().resolve(MOD_ID).toAbsolutePath().normalize();
        PlatformServices.install(new FabricPlatformServices(configDir, LOGGER));

        var renderServices = new FabricRenderServices();
        RenderServices.install(renderServices);
        FontAtlasServices.install(new FabricFontAtlasServices(renderServices));
        FabricRenderBridge.installRenderServices(renderServices);

        var projectionServices = new FabricProjectionServices();
        ProjectionServices.install(projectionServices);
        FabricRenderBridge.installProjectionServices(projectionServices);

        HudElementRegistry.addLast(
                Identifier.fromNamespaceAndPath(MOD_ID, "hud"),
                FabricRenderBridge::extractHud);
        LevelExtractionEvents.END_EXTRACTION.register(FabricRenderBridge::extractLevel);
        LevelRenderEvents.END_MAIN.register(FabricRenderBridge::renderLevel);

        ClientLifecycleEvents.CLIENT_STARTED.register(
                client -> {
                    LOGGER.info("Vape active graphics backend: {}", RenderSystem.getDevice().getDeviceInfo().backendName());
                    RecoveredCoreLauncher.startIfPresent(client, LOGGER);
                });

        // Minecraft's dynamic enchantment registry is world-scoped. Vape may
        // initialize in the main menu, so populate the recovered cache once
        // the first client world has a live registry provider.
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.level != null && RecoveredCoreLauncher.isCoreStarted()) {
                try {
                    gg.vape.utils.EnchantmentUtil.B();
                } catch (Throwable registryNotReadyYet) {
                    LOGGER.debug("Vape enchantment registry is not ready yet; retrying next tick",
                            registryNotReadyYet);
                }
            }
        });

        // CI-only interaction smoke: actually instantiate and open the native
        // Screen on the real 26.2 render thread. Off in ordinary game sessions.
        if ("1".equals(System.getenv("VAPE421_GUI_SMOKE"))) {
            ClientLifecycleEvents.CLIENT_STARTED.register(client ->
                    client.execute(() -> {
                        try {
                            int loadedModules = VapeFabricMenuScreen.requireModulesReady();
                            client.gui.setScreen(new VapeFabricMenuScreen(client.gui.screen()));
                            if (client.gui.screen() instanceof VapeFabricMenuScreen) {
                                LOGGER.info("Vape native GUI smoke opened successfully.");
                                LOGGER.info("Vape native GUI verified {} accessible modules.", loadedModules);
                            } else {
                                LOGGER.error("Vape native GUI smoke failed to open.");
                            }
                        } catch (Throwable error) {
                            LOGGER.error("Vape native GUI smoke failed to enumerate modules.", error);
                        }
                    }));
        }

        var mcVersion = loader.getModContainer("minecraft")
                .map(c -> c.getMetadata().getVersion().getFriendlyString())
                .orElse("unknown");
        LOGGER.info("Vape 4.21 Fabric bootstrap on Minecraft {}, Java {}, OS {}/{}",
                mcVersion, Runtime.version(), System.getProperty("os.name"), System.getProperty("os.arch"));
        LOGGER.info("Legacy EXE/DLL/JVMTI injection bootstrap is disabled.");
    }
}
