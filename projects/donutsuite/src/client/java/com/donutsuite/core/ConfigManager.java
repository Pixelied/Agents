package com.donutsuite.core;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.fabricmc.loader.api.FabricLoader;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.LinkedHashMap;

/** Persists every setting plus original extra state, keybinds, and named presets. */
public final class ConfigManager {
    private static final class Filesystem {
        private static final Path ROOT = FabricLoader.getInstance().getConfigDir();
        private static final AtomicJsonStore STORE = new AtomicJsonStore(ROOT.resolve("donutsuite.json"));
        private static final Path PRESETS = ROOT.resolve("donutsuite/presets");
    }
    private static JsonObject retained = new JsonObject();
    private static String lastError;
    private static boolean readable = true;
    private ConfigManager() { }

    public static String lastError() { return lastError; }

    public static void load(List<Module> modules) {
        lastError = null;
        try {
            retained = Filesystem.STORE.read();
            readable = true;
            apply(retained, modules);
        } catch (IOException error) {
            readable = false;
            report("load configuration", error);
        }
    }

    static void apply(JsonObject root, List<Module> modules) {
        GuiPreferences.load(root.get("interface"));
        if (!root.has("modules") || !root.get("modules").isJsonObject()) return;
        ModuleManager.applyConfiguration(() -> applyEntries(root.getAsJsonObject("modules"), modules));
    }

    /** Both old source IDs and the consolidated entry are durable; new master values win. */
    public static List<Module> configurationEntries(List<Module> modules) {
        LinkedHashMap<String, Module> entries = new LinkedHashMap<>();
        for (Module module : modules) {
            if (module instanceof MasterModule master) for (Module member : master.members()) entries.put(member.id(), member);
            entries.put(module.id(), module);
        }
        return List.copyOf(entries.values());
    }

    private static void applyEntries(JsonObject moduleData, List<Module> modules) {
        // Release live workflows before altering selection, material lists or source extra data.
        for (Module module : modules) {
            boolean affected = moduleData.has(module.id()) || module instanceof MasterModule master
                    && master.members().stream().anyMatch(m -> moduleData.has(m.id()));
            if (affected && module.enabled()) {
                try { module.setEnabled(false); }
                catch (RuntimeException failed) { report(module.id() + " cleanup before configuration", failed); }
            }
        }
        for (Module module : configurationEntries(modules)) {
            JsonElement entry = moduleData.get(module.id());
            if (entry == null || !entry.isJsonObject()) continue;
            JsonObject data = entry.getAsJsonObject();
            if (data.has("settings") && data.get("settings").isJsonObject()) {
                JsonObject settings = data.getAsJsonObject("settings");
                for (Setting<?> setting : module.settings()) {
                    JsonElement value = settings.get(setting.id());
                    if (value == null) continue;
                    try { setting.deserialize(value); }
                    catch (RuntimeException malformed) { report(module.id() + "/" + setting.id(), malformed); }
                }
            }
            if (data.has("keybind")) {
                try { module.setKeybind(data.get("keybind").getAsInt()); }
                catch (RuntimeException malformed) { report(module.id() + " keybind", malformed); }
            }
            if (data.has("extra")) {
                try { module.loadExtraData(data.get("extra").deepCopy()); }
                catch (RuntimeException malformed) { report(module.id() + " extra state", malformed); }
            }
        }
        for (Module module : modules) {
            JsonElement entry = moduleData.get(module.id());
            if (module instanceof MasterModule master && (entry == null || !entry.isJsonObject())) {
                try {
                    master.migrateLegacy(moduleData);
                    if (master.legacyEnabled(moduleData)) master.setEnabled(true);
                } catch (RuntimeException failed) { report(master.id() + " legacy migration", failed); }
            } else if (entry != null && entry.isJsonObject() && entry.getAsJsonObject().has("enabled")) {
                try { module.setEnabled(entry.getAsJsonObject().get("enabled").getAsBoolean()); }
                catch (RuntimeException failed) { report(module.id() + " enabled state", failed); }
            }
        }
    }

    static JsonObject snapshot(List<Module> modules, JsonObject previous) {
        JsonObject root = previous.deepCopy();
        root.addProperty("schema", 3);
        root.add("interface", GuiPreferences.snapshot(previous.get("interface")));
        JsonObject moduleData = root.has("modules") && root.get("modules").isJsonObject()
                ? root.getAsJsonObject("modules") : new JsonObject();
        for (Module module : configurationEntries(modules)) {
            JsonElement old = moduleData.get(module.id());
            JsonObject data = old != null && old.isJsonObject() ? old.getAsJsonObject().deepCopy() : new JsonObject();
            data.addProperty("enabled", module.enabled());
            data.addProperty("keybind", module.keybind());
            JsonObject settings = data.has("settings") && data.get("settings").isJsonObject()
                    ? data.getAsJsonObject("settings").deepCopy() : new JsonObject();
            for (Setting<?> setting : module.settings()) settings.add(setting.id(), setting.serialize());
            data.add("settings", settings);
            data.add("extra", module.saveExtraData());
            moduleData.add(module.id(), data);
        }
        root.add("modules", moduleData);
        return root;
    }

    public static boolean save(List<Module> modules) {
        if (!readable) return false; // Preserve a damaged file until a valid config is loaded.
        try {
            JsonObject next = snapshot(modules, retained);
            Filesystem.STORE.write(next);
            retained = next;
            lastError = null;
            return true;
        } catch (IOException | RuntimeException error) {
            report("save configuration", error);
            return false;
        }
    }

    private static Path presetPath(String name) {
        String clean = name.strip();
        if (clean.isEmpty() || clean.length() > 64 || !clean.matches("[A-Za-z0-9 _.-]+")
                || clean.equals(".") || clean.equals("..")) {
            throw new IllegalArgumentException("Use 1-64 letters, numbers, spaces, dots, underscores or hyphens.");
        }
        Path path = Filesystem.PRESETS.resolve(clean + ".json").normalize();
        if (!path.getParent().equals(Filesystem.PRESETS)) throw new IllegalArgumentException("Invalid preset name");
        return path;
    }

    public static List<String> listPresets() {
        if (!Files.isDirectory(Filesystem.PRESETS)) return List.of();
        try (var files = Files.list(Filesystem.PRESETS)) {
            return files.filter(Files::isRegularFile).map(path -> path.getFileName().toString())
                    .filter(name -> name.toLowerCase(Locale.ROOT).endsWith(".json"))
                    .map(name -> name.substring(0, name.length() - 5)).sorted(String.CASE_INSENSITIVE_ORDER).toList();
        } catch (IOException error) {
            report("list presets", error);
            return List.of();
        }
    }

    public static void savePreset(String name, List<Module> modules) throws IOException {
        new AtomicJsonStore(presetPath(name)).write(snapshot(modules, retained));
    }

    public static void loadPreset(String name, List<Module> modules) throws IOException {
        Path path = presetPath(name);
        if (!Files.isRegularFile(path)) throw new IOException("Preset does not exist: " + name);
        JsonObject data = new AtomicJsonStore(path).read();
        ModuleManager.applyConfiguration(() -> apply(data, modules));
        for (Module module : configurationEntries(modules)) module.onConfigLoaded();
        retained = data;
        readable = true;
        ModuleManager.configChanged();
    }

    private static void report(String operation, Exception error) {
        lastError = "Could not " + operation + ": " + error.getMessage();
        System.err.println("[Donut Suite] " + lastError);
    }
}
