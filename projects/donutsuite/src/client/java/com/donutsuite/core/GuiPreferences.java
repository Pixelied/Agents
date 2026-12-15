package com.donutsuite.core;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.LinkedHashSet;
import java.util.Set;

/** Interface preferences are stored beside modules and never change their settings. */
public final class GuiPreferences {
    public enum Appearance { DONUT, ORIGINAL }
    private static Appearance appearance = Appearance.DONUT;
    private static final Set<String> favorites = new LinkedHashSet<>(), collapsed = new LinkedHashSet<>();
    private static String selectedModule = "auto_sell";
    private GuiPreferences() { }
    public static Appearance appearance() { return appearance; }
    public static boolean originalTheme() { return appearance == Appearance.ORIGINAL; }
    public static void toggleAppearance() { appearance = originalTheme() ? Appearance.DONUT : Appearance.ORIGINAL; ModuleManager.configChanged(); }
    public static boolean favorite(String id) { return favorites.contains(id); }
    public static void toggleFavorite(String id) { if (!favorites.remove(id)) favorites.add(id); ModuleManager.configChanged(); }
    public static boolean collapsed(String key) { return collapsed.contains(key); }
    public static void toggleGroup(String key) { if (!collapsed.remove(key)) collapsed.add(key); ModuleManager.configChanged(); }
    public static String selectedModule() { return selectedModule; }
    public static void selectModule(String id) { if (!selectedModule.equals(id)) { selectedModule = id; ModuleManager.configChanged(); } }

    static void load(JsonElement value) {
        if (value == null || !value.isJsonObject()) return;
        JsonObject data = value.getAsJsonObject();
        try { if (data.has("appearance")) appearance = Appearance.valueOf(data.get("appearance").getAsString()); }
        catch (RuntimeException ignored) { }
        loadSet(data.get("favorites"), favorites);
        loadSet(data.get("collapsedGroups"), collapsed);
        if (data.has("selectedModule") && data.get("selectedModule").isJsonPrimitive()
                && data.get("selectedModule").getAsJsonPrimitive().isString()) selectedModule = data.get("selectedModule").getAsString();
    }
    private static void loadSet(JsonElement data, Set<String> target) {
        if (data == null || !data.isJsonArray()) return;
        LinkedHashSet<String> next = new LinkedHashSet<>();
        for (JsonElement entry : data.getAsJsonArray()) {
            if (entry.isJsonPrimitive() && entry.getAsJsonPrimitive().isString()) {
                String value = entry.getAsString();
                if (value.length() <= 256 && next.size() < 2048) next.add(value);
            }
        }
        target.clear(); target.addAll(next);
    }
    static JsonObject snapshot(JsonElement previous) {
        JsonObject data = previous != null && previous.isJsonObject() ? previous.getAsJsonObject().deepCopy() : new JsonObject();
        data.addProperty("appearance", appearance.name());
        data.addProperty("selectedModule", selectedModule);
        JsonArray pinned = new JsonArray(); favorites.forEach(pinned::add); data.add("favorites", pinned);
        JsonArray groups = new JsonArray(); collapsed.forEach(groups::add); data.add("collapsedGroups", groups);
        return data;
    }
}
