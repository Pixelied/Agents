package com.donutsuite;

import com.donutsuite.core.ModuleManager;
import com.donutsuite.ui.DonutSuiteConfigScreen;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.controls.KeyBindsScreen;
import net.minecraft.network.chat.Component;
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
        openMenu = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.donutsuite.open_menu",
                InputConstants.Type.KEYBOARD,
                InputConstants.KEY_RSHIFT,
                CATEGORY
        ));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            ModuleManager.tick(client);
            boolean requested = false;
            while (openMenu.consumeClick()) requested = true;
            // Drain stale/repeated presses while another screen owns keyboard input.
            // In particular, a Controls capture must never open the menu it is rebinding.
            if (requested && client.gui.screen() == null) {
                client.gui.setScreen(new DonutSuiteConfigScreen(null));
            }
        });
        System.out.println("[Donut Suite] Loaded " + ModuleManager.all().size() + " modules for Minecraft 26.3.");
    }

    /** The live, localized Minecraft Controls binding; do not cache this in a screen. */
    public static Component guiShortcutLabel() {
        return openMenu == null
                ? InputConstants.Type.KEYBOARD.getOrCreate(InputConstants.KEY_RSHIFT).getDisplayName()
                : openMenu.getTranslatedKeyMessage();
    }

    public static boolean guiShortcutUnbound() {
        return openMenu != null && openMenu.isUnbound();
    }

    /** Opens the native Controls editor, which owns rebinding, conflicts and options persistence. */
    public static void openGuiShortcutControls(Screen parent) {
        Minecraft client = Minecraft.getInstance();
        client.gui.setScreen(new KeyBindsScreen(parent, client.options));
    }
}
