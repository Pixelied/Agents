package com.donutsuite;

import com.donutsuite.core.ModuleManager;
import com.donutsuite.render.EspRenderer;
import com.donutsuite.ui.DonutSuiteConfigScreen;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;

public final class DonutSuiteClient implements ClientModInitializer {
    private static final KeyMapping.Category CATEGORY = KeyMapping.Category.register(
            Identifier.fromNamespaceAndPath("donutsuite", "main"));
    private static KeyMapping openMenu;
    private static boolean smokeRan;
    private static int previewTicks;
    private static boolean settingsShown;

    @Override
    public void onInitializeClient() {
        ModuleManager.initialize();
        EspRenderer.initialize();
        openMenu = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.donutsuite.open_menu",
                InputConstants.Type.KEYBOARD,
                InputConstants.KEY_RSHIFT,
                CATEGORY
        ));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            ModuleManager.tick(client);
            if (!smokeRan && "1".equals(System.getenv("DONUTSUITE_CI_SMOKE"))
                    && client.gui.screen() != null && ++previewTicks >= 80) {
                smokeRan = true;
                if (ModuleManager.all().size() != 35
                        || ModuleManager.all().stream().map(com.donutsuite.core.Module::id).distinct().count() != 35
                        || ModuleManager.all().stream().anyMatch(com.donutsuite.core.Module::enabled)) {
                    throw new IllegalStateException("Donut Suite registry smoke validation failed");
                }
                if (!net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("modmenu")) {
                    throw new IllegalStateException("Mod Menu is absent from the CI smoke test");
                }
                client.gui.setScreen(new com.donutsuite.integration.DonutSuiteModMenu()
                        .getModConfigScreenFactory().create(client.gui.screen()));
                if (!(client.gui.screen() instanceof DonutSuiteConfigScreen)) {
                    throw new IllegalStateException("Donut Suite Mod Menu factory did not open configuration");
                }
                System.out.println("[Donut Suite] CI smoke PASS: 35 unique modules, disabled defaults, Mod Menu configuration opened.");
            }
            if (smokeRan && !settingsShown && "1".equals(System.getenv("DONUTSUITE_CI_SMOKE"))
                    && java.nio.file.Files.exists(java.nio.file.Path.of("preview-settings.flag"))) {
                settingsShown = true;
                client.gui.setScreen(new com.donutsuite.ui.ModuleSettingsScreen(client.gui.screen(),
                        ModuleManager.find("ancient_debris_finder")));
                System.out.println("[Donut Suite] PREVIEW SETTINGS OPEN");
            }
            while (openMenu.consumeClick()) {
                client.gui.setScreen(new DonutSuiteConfigScreen(client.gui.screen()));
            }
        });
        System.out.println("[Donut Suite] Loaded " + ModuleManager.all().size() + " modules for Minecraft 26.3.");
    }
}
