package com.donutsuite.core;

import com.donutsuite.modules.DonutModules;
import net.minecraft.client.Minecraft;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

public final class ModuleManager {
    private static final List<Module> MODULES = new ArrayList<>();
    private static final AtomicBoolean CONFIG_DIRTY = new AtomicBoolean(false);
    private static int saveCooldown;
    private static boolean loading;

    private ModuleManager() { }

    public static void initialize() {
        MODULES.clear();
        DonutModules.registerAll(MODULES);
        loading = true;
        ConfigManager.load(MODULES);
        loading = false;
    }

    public static List<Module> all() { return Collections.unmodifiableList(MODULES); }

    public static List<Module> byCategory(ModuleCategory category) {
        return MODULES.stream().filter(module -> module.category() == category).toList();
    }

    public static Module find(String id) {
        return MODULES.stream().filter(module -> module.id().equals(id)).findFirst().orElse(null);
    }

    public static void tick(Minecraft client) {
        int activeScanners = (int) MODULES.stream()
                .filter(module -> module.enabled() && module instanceof com.donutsuite.modules.BlockScannerModule scanner
                        && scanner.canScan(client))
                .count();
        WorldScanBudget.beginTick(activeScanners);
        for (Module module : MODULES) {
            if (!module.enabled()) continue;
            try {
                module.tick(client);
            } catch (Throwable error) {
                module.setEnabled(false);
                if (client.player != null) {
                    client.player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                            "[Donut Suite] Disabled " + module.name() + " after an error: " + error.getClass().getSimpleName()));
                }
            }
        }
        if (CONFIG_DIRTY.get() && ++saveCooldown >= 20) {
            saveCooldown = 0;
            ConfigManager.save(MODULES);
            CONFIG_DIRTY.set(false);
        }
    }

    public static void configChanged() {
        if (!loading) CONFIG_DIRTY.set(true);
    }

    public static void saveNow() {
        ConfigManager.save(MODULES);
        CONFIG_DIRTY.set(false);
    }
}
