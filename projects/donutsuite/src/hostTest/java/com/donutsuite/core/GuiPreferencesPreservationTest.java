package com.donutsuite.core;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;

/** Independent review fixture for the new interface section and existing source configuration. */
public final class GuiPreferencesPreservationTest {
    private static int assertions;

    public static void main(String[] args) throws Exception {
        Source source = new Source();
        ModuleManager.installModules(List.of(source), List.of(source));
        source.setKeybind(71);
        source.setEnabled(true);
        JsonObject defaults = json("""
            {"appearance":"DONUT","selectedModule":"auto_sell","favorites":[],"collapsedGroups":[]}
            """);
        GuiPreferences.load(defaults);
        Path directory = Files.createTempDirectory("donutsuite-gui-preferences-");
        try {
            JsonObject previous = json("""
                {"futureRoot":{"keep":[1,2,3]},
                 "interface":{"futureUi":{"keep":"unknown"}},
                 "modules":{"future_module":{"enabled":true,"settings":{"futureValue":["retained"]}}}}
                """);
            JsonObject original = previous.deepCopy();
            GuiPreferences.toggleAppearance();
            GuiPreferences.toggleFavorite("source_fixture");
            GuiPreferences.toggleFavorite("future_module");
            GuiPreferences.toggleGroup("source_fixture:Materials");
            GuiPreferences.selectModule("source_fixture");
            JsonObject written = ConfigManager.snapshot(List.of(source), previous);
            check(previous.equals(original), "Snapshot mutated the retained input tree");
            check(written.get("futureRoot").equals(original.get("futureRoot")), "Unknown root metadata was lost");
            check(written.getAsJsonObject("interface").get("futureUi").equals(original.getAsJsonObject("interface").get("futureUi")), "Unknown interface metadata was lost");
            check(written.getAsJsonObject("modules").get("future_module").equals(original.getAsJsonObject("modules").get("future_module")), "An unavailable module was lost");
            check(written.getAsJsonObject("modules").getAsJsonObject("source_fixture").getAsJsonObject("settings").get("amount").getAsInt() == 17, "UI snapshot changed a source setting");
            check(source.enabled() && source.keybind() == 71 && source.enables == 1 && source.disables == 0, "Editing interface preferences changed source lifecycle or binding");
            written.getAsJsonObject("interface").getAsJsonObject("futureUi").addProperty("keep", "copy");
            check(previous.equals(original), "Snapshot aliases unknown nested interface metadata");
            written.getAsJsonObject("interface").getAsJsonObject("futureUi").addProperty("keep", "unknown");

            AtomicJsonStore store = new AtomicJsonStore(directory.resolve("preferences.json"));
            store.write(written);
            GuiPreferences.load(defaults);
            JsonObject loaded = store.read();
            ConfigManager.apply(loaded, List.of(source));
            check(GuiPreferences.originalTheme(), "Appearance did not survive storage and configuration apply");
            check(GuiPreferences.favorite("source_fixture") && GuiPreferences.favorite("future_module"), "Current or unavailable favorites were lost");
            check(GuiPreferences.collapsed("source_fixture:Materials"), "Collapsed group did not survive storage");
            check(GuiPreferences.selectedModule().equals("source_fixture"), "Selection did not survive storage");
            check(ConfigManager.snapshot(List.of(source), loaded).equals(written), "Preferences/module round-trip changed stored data");

            JsonObject savedUi = GuiPreferences.snapshot(null);
            ConfigManager.apply(json("{\"modules\":{}}"), List.of(source));
            check(GuiPreferences.snapshot(null).equals(savedUi), "A legacy preset without interface data cleared GUI preferences");
            int disables = source.disables;
            ConfigManager.apply(json("{\"interface\":{\"appearance\":\"DONUT\"}}"), List.of(source));
            check(!GuiPreferences.originalTheme(), "A partial interface update did not change its selected field");
            check(GuiPreferences.favorite("future_module") && GuiPreferences.collapsed("source_fixture:Materials"), "A partial interface update cleared omitted fields");
            check(source.enabled() && source.amount.get() == 17 && source.keybind() == 71 && source.disables == disables, "An interface-only update interrupted source automation");

            JsonObject valid = GuiPreferences.snapshot(null);
            GuiPreferences.load(json("{\"appearance\":\"UNKNOWN_FUTURE_THEME\",\"favorites\":false,\"collapsedGroups\":{},\"selectedModule\":7}"));
            check(GuiPreferences.snapshot(null).equals(valid), "Malformed fields overwrote the last valid preferences");
            GuiPreferences.load(json("{\"favorites\":[\"source_fixture\",\"future_module\",\"source_fixture\",4,null,{}]}"));
            check(GuiPreferences.snapshot(null).getAsJsonArray("favorites").size() == 2, "Favorite validation did not retain distinct valid IDs");
            GuiPreferences.load(json("{\"favorites\":[],\"collapsedGroups\":[]}"));
            check(!GuiPreferences.favorite("source_fixture") && !GuiPreferences.collapsed("source_fixture:Materials"), "Explicit empty preference lists did not clear the lists");
            System.out.println("[HOST TEST] PASS GUI preferences: storage round-trip, unknown-data retention, legacy/partial/malformed input and source-state isolation; assertions=" + assertions);
        } finally {
            source.setEnabled(false);
            GuiPreferences.load(defaults);
            try (var paths = Files.walk(directory)) {
                for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) Files.delete(path);
            }
        }
    }

    private static JsonObject json(String value) { return JsonParser.parseString(value).getAsJsonObject(); }
    private static void check(boolean value, String message) { assertions++; if (!value) throw new AssertionError(message); }

    private static final class Source extends Module {
        private final Setting.Int amount = add(new Setting.Int("amount", "Amount", "Source setting", 17, 1, 100, 1));
        private int enables, disables;
        private Source() { super("source_fixture", "Source fixture", "Preservation fixture", ModuleCategory.UTILITY); }
        @Override protected void onEnable() { enables++; }
        @Override protected void onDisable() { disables++; }
    }
}
