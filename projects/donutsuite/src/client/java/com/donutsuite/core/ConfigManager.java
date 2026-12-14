package com.donutsuite.core;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

public final class ConfigManager {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("donutsuite.json");

    private ConfigManager() { }

    public static void load(List<Module> modules) {
        if (!Files.exists(FILE)) return;
        try {
            JsonObject root = GSON.fromJson(Files.readString(FILE, StandardCharsets.UTF_8), JsonObject.class);
            if (root == null || !root.has("modules") || !root.get("modules").isJsonObject()) return;
            JsonObject moduleData = root.getAsJsonObject("modules");
            for (Module module : modules) {
                if (!moduleData.has(module.id()) || !moduleData.get(module.id()).isJsonObject()) continue;
                JsonObject data = moduleData.getAsJsonObject(module.id());
                if (data.has("settings") && data.get("settings").isJsonObject()) {
                    JsonObject settings = data.getAsJsonObject("settings");
                    for (Setting<?> setting : module.settings()) {
                        JsonElement value = settings.get(setting.id());
                        if (value != null) setting.deserialize(value);
                    }
                }
                if (data.has("enabled")) module.setEnabled(data.get("enabled").getAsBoolean());
            }
        } catch (Exception exception) {
            System.err.println("[Donut Suite] Could not load config: " + exception.getMessage());
        }
    }

    public static void save(List<Module> modules) {
        JsonObject root = new JsonObject();
        root.addProperty("schema", 1);
        JsonObject moduleData = new JsonObject();
        for (Module module : modules) {
            JsonObject data = new JsonObject();
            data.addProperty("enabled", module.enabled());
            JsonObject settings = new JsonObject();
            for (Setting<?> setting : module.settings()) settings.add(setting.id(), setting.serialize());
            data.add("settings", settings);
            moduleData.add(module.id(), data);
        }
        root.add("modules", moduleData);
        try {
            Files.createDirectories(FILE.getParent());
            Files.writeString(FILE, GSON.toJson(root), StandardCharsets.UTF_8);
        } catch (IOException exception) {
            System.err.println("[Donut Suite] Could not save config: " + exception.getMessage());
        }
    }
}
