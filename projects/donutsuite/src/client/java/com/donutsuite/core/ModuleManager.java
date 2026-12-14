package com.donutsuite.core;

import net.minecraft.client.Minecraft;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.HashSet;
import java.util.Set;
import java.util.ServiceLoader;
import org.slf4j.LoggerFactory;

public final class ModuleManager {
    private static final List<Module> MODULES = new ArrayList<>();
    private static List<ModuleProvider> providers = List.of();
    private static final AtomicBoolean CONFIG_DIRTY = new AtomicBoolean(false);
    private static int saveCooldown;
    private static boolean loading;
    private static final Set<Integer> DOWN_KEYS = new HashSet<>();

    private ModuleManager() { }

    public static void initialize() {
        MODULES.clear();
        providers = ServiceLoader.load(ModuleProvider.class).stream()
                .map(ServiceLoader.Provider::get).toList();
        for (ModuleProvider provider : providers) provider.register(MODULES);
        if (MODULES.stream().map(Module::id).distinct().count() != MODULES.size()) {
            throw new IllegalStateException("Duplicate module IDs in source providers");
        }
        applyConfiguration(() -> ConfigManager.load(MODULES));
        for (Module module : MODULES) module.onConfigLoaded();
        for (ModuleProvider provider : providers) provider.installHooks();
    }

    public static void beforeEnable(Module next) {
        // Source cleanup may restore a module paused earlier in the registry, so rescan.
        int limit = Math.max(8, MODULES.size() * 2);
        for (int attempt = 0; attempt < limit; attempt++) {
            Module owner = MODULES.stream().filter(current -> current != next && current.enabled()
                    && (next.conflictsWith(current) || current.conflictsWith(next))).findFirst().orElse(null);
            if (owner == null) return;
            owner.setEnabled(false);
            LoggerFactory.getLogger("DonutSuite").info("Released {} controls before enabling {}", owner.id(), next.id());
        }
        throw new IllegalStateException("Cyclic module restoration prevents control handoff to " + next.id());
    }

    public static List<Module> all() { return Collections.unmodifiableList(MODULES); }

    public static com.donutsuite.ui.GuiTheme guiTheme() {
        for (ModuleProvider provider : providers) {
            com.donutsuite.ui.GuiTheme theme = provider.guiTheme();
            if (theme != null) return theme;
        }
        return null;
    }

    public static void uiAction(ModuleProvider.UiAction action, Module module) {
        for (ModuleProvider provider : providers) {
            try { provider.onUiAction(action, module); }
            catch (RuntimeException error) {
                LoggerFactory.getLogger("DonutSuite").warn("Source UI feedback failed for {}", action, error);
            }
        }
    }

    public static List<Module> byCategory(ModuleCategory category) {
        return MODULES.stream().filter(module -> module.category() == category).toList();
    }

    public static Module find(String id) {
        return MODULES.stream().filter(module -> module.id().equals(id)).findFirst().orElse(null);
    }

    public static void tick(Minecraft client) {
        pollKeybinds(client);
        for (Module module : MODULES) {
            if (!module.enabled()) continue;
            try {
                module.tick(client);
            } catch (Exception | LinkageError error) {
                LoggerFactory.getLogger("DonutSuite").error("Module {} failed", module.id(), error);
                try { module.setEnabled(false); }
                catch (Exception cleanup) { error.addSuppressed(cleanup); }
                if (client.player != null) {
                    client.player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                            "[Donut Suite] Disabled " + module.name() + " after an error: " + error.getClass().getSimpleName()));
                }
            }
        }
        if (CONFIG_DIRTY.get() && ++saveCooldown >= 20) {
            saveCooldown = 0;
            if (ConfigManager.save(MODULES)) CONFIG_DIRTY.set(false);
        }
    }

    private static void pollKeybinds(Minecraft client) {
        Set<Integer> current = new HashSet<>();
        for (Module module : MODULES) {
            if (module.settingsOnly()) continue;
            int key = module.keybind();
            if (key == -1) continue;
            boolean down = InputBindings.isDown(key);
            if (down) current.add(key);
            boolean inGame = client.player != null
                    && module.allowsKeybindWithScreen(client.gui.screen())
                    && !module.keybindReservedBySetting();
            if (module.holdKeybind()) {
                module.setEnabled(down && inGame);
            } else if (down && !DOWN_KEYS.contains(key) && inGame) {
                module.toggle();
            }
        }
        DOWN_KEYS.clear();
        DOWN_KEYS.addAll(current);
    }

    public static void applyConfiguration(Runnable action) {
        boolean previous = loading;
        loading = true;
        try { action.run(); }
        finally { loading = previous; }
    }

    public static void configChanged() {
        if (!loading) CONFIG_DIRTY.set(true);
    }

    public static void saveNow() {
        if (ConfigManager.save(MODULES)) CONFIG_DIRTY.set(false);
    }
}
