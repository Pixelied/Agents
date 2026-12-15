package com.donutsuite.ci;

import com.donutsuite.core.ModuleManager;
import com.donutsuite.integration.DonutSuiteModMenu;
import com.donutsuite.ui.DonutSuiteConfigScreen;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.screens.TitleScreen;

/** Public CI verifies the actual host after resource loading, without proprietary source providers. */
public final class HostClientGameTest implements FabricClientGameTest {
    @Override public void runTest(ClientGameTestContext context) {
        context.waitForScreen(TitleScreen.class);
        context.runOnClient(client -> {
            if (ModuleManager.all().stream().map(m -> m.id()).distinct().count() != ModuleManager.all().size())
                throw new AssertionError("Duplicate provider IDs");
            client.gui.setScreen(new DonutSuiteModMenu().getModConfigScreenFactory().create(client.gui.screen()));
        });
        context.waitForScreen(DonutSuiteConfigScreen.class);
        context.waitTicks(20);
        context.takeScreenshot("donutsuite-host-mod-menu");
        context.runOnClient(client -> {
            if (!(client.gui.screen() instanceof DonutSuiteConfigScreen)) throw new AssertionError("Config screen closed unexpectedly");
            System.out.println("[HOST TEST] PASS loaded resources, provider registry, Mod Menu and 20 rendered GUI ticks; source modules=" + ModuleManager.all().size());
        });
        context.setScreen(TitleScreen::new);
        try (var world = context.worldBuilder().setUseConsistentSettings(true).create()) {
            GuiShortcutClientTest.runInWorld(context);
        }
        context.waitForScreen(TitleScreen.class);
    }
}
