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
            while (openMenu.consumeClick()) {
                client.gui.setScreen(new DonutSuiteConfigScreen(client.gui.screen()));
            }
        });
        System.out.println("[Donut Suite] Loaded " + ModuleManager.all().size() + " modules for Minecraft 26.3.");
    }
}
