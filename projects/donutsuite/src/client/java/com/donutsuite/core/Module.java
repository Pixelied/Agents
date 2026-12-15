package com.donutsuite.core;

import net.minecraft.client.Minecraft;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;

public abstract class Module {
    private final String id;
    private final String name;
    private final String description;
    private final ModuleCategory category;
    private final List<Setting<?>> settings = new ArrayList<>();
    private boolean enabled;
    private int keybind = -1;

    protected Module(String id, String name, String description, ModuleCategory category) {
        this.id = id;
        this.name = name;
        this.description = description;
        this.category = category;
    }

    protected <T extends Setting<?>> T add(T setting) {
        settings.add(setting);
        return setting;
    }

    public final String id() { return id; }
    public final String name() { return name; }
    public final String description() { return description; }
    public final ModuleCategory category() { return category; }
    public final List<Setting<?>> settings() { return Collections.unmodifiableList(settings); }
    public final boolean enabled() { return enabled; }
    public final int keybind() { return keybind; }
    public final void setKeybind(int key) {
        if (ModuleManager.routeKeybind(this, key)) return;
        keybind = key;
        onKeybindChanged(key);
        ModuleManager.configChanged();
    }
    /** Keep a source module's native binding synchronized with the host configuration. */
    protected void onKeybindChanged(int key) { }
    public JsonElement saveExtraData() { return JsonNull.INSTANCE; }
    public void loadExtraData(JsonElement data) { }
    public void onConfigLoaded() { }
    public boolean holdKeybind() { return false; }
    public boolean allowsKeybindWithScreen(net.minecraft.client.gui.screens.Screen screen) {
        return screen == null;
    }
    /** A source may give an action setting precedence over its module toggle binding. */
    public boolean keybindReservedBySetting() { return false; }
    public boolean settingsOnly() { return false; }
    /** Sources declare the controls they own, allowing the host to release an earlier owner first. */
    public java.util.Set<String> conflictGroups() { return java.util.Set.of(); }
    public boolean conflictsWith(Module other) {
        return conflictGroups().stream().anyMatch(other.conflictGroups()::contains);
    }
    public com.donutsuite.ui.ModulePanel panel() { return null; }
    public String searchText() { return id + " " + name + " " + description; }

    public final void setEnabled(boolean enabled) {
        if (ModuleManager.routeState(this, enabled)) return;
        if (this.enabled == enabled) return;
        if (enabled) ModuleManager.beforeEnable(this);
        this.enabled = enabled;
        try {
            if (enabled) onEnable(); else onDisable();
        } catch (RuntimeException | Error error) {
            this.enabled = false;
            if (enabled) {
                try { onDisable(); } catch (RuntimeException | Error cleanup) { error.addSuppressed(cleanup); }
            }
            throw error;
        }
        ModuleManager.configChanged();
    }

    public final void toggle() { setEnabled(!enabled); }

    protected void onEnable() { }
    protected void onDisable() { }
    public void tick(Minecraft client) { }

    public String stateLabel() { return enabled ? "ON" : "OFF"; }
    public ModuleStatus displayStatus() {
        return enabled ? ModuleStatus.running("Enabled", "") : ModuleStatus.idle("");
    }
}
