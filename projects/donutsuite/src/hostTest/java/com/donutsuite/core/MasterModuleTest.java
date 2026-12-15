package com.donutsuite.core;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.client.Minecraft;

/** Public host contracts exercised with independent stateful implementations, without a game client. */
public final class MasterModuleTest {
    private static int scenarios;

    public static void main(String[] args) throws Exception {
        run("one visible owner and complete live settings", MasterModuleTest::registryAndLiveSettings);
        run("mode handoff, native activation and completion", MasterModuleTest::lifecycle);
        run("one keybinding including an explicitly cleared binding", MasterModuleTest::keybindings);
        run("cleanup drains restored siblings before handing off", MasterModuleTest::restoration);
        run("enable and cleanup failures release all resources", MasterModuleTest::failureCleanup);
        run("immediate source completion and empty selections", MasterModuleTest::immediateCompletion);
        run("actual child conflict exceptions across masters", MasterModuleTest::conflicts);
        run("conflicting children fail without leaving a partial master", MasterModuleTest::internalConflict);
        run("invalid registry ownership is rejected", MasterModuleTest::invalidRegistries);
        run("legacy 0.3 settings, filters, state and binding migration", MasterModuleTest::legacyMigration);
        run("new master metadata overrides legacy entries", MasterModuleTest::masterPrecedence);
        run("snapshot retains unknown data and every hidden source setting", MasterModuleTest::snapshotRetention);
        run("active preset round-trip releases old workflows before writes", MasterModuleTest::activePresetRoundTrip);
        System.out.println("[HOST TEST] PASS " + scenarios + " master-module scenarios: live settings, ownership, lifecycle, conflicts, migration and preset persistence");
    }

    private static void registryAndLiveSettings() {
        Source a = new Source("first"), b = new Source("second");
        MasterModule master = master("combined", a, b);
        ModuleManager.installModules(List.of(a, b), List.of(master));
        same(ModuleManager.all(), List.of(master), "The UI must contain one consolidated entry");
        same(ModuleManager.implementations(), List.of(a, b), "Source objects must stay registered for native hooks");
        check(ModuleManager.find(a.id()) == a && ModuleManager.find(b.id()) == b, "Legacy IDs must resolve to the original instances");
        check(ModuleManager.find(master.id()) == master && ModuleManager.ownerOf(a) == master, "Master ID/owner lookup lost");
        check(ModuleManager.displayModule(b) == master, "Source notifications and controls must resolve to their master");
        same(ConfigManager.configurationEntries(ModuleManager.all()), List.of(a, b, master), "Durable entries must include hidden originals");
        expect(UnsupportedOperationException.class, () -> ModuleManager.all().clear());
        expect(UnsupportedOperationException.class, () -> master.members().clear());
        check(master.searchText().contains(a.name()) && master.searchText().contains(b.id()), "Old names and IDs must remain searchable");

        Setting<?> delay = child(master, a, "delay");
        check(delay.editor() == Setting.Editor.NUMBER && delay.minimum() == 2 && delay.maximum() == 20 && delay.increment() == 2,
                "Numeric editor metadata must come from the original setting");
        delay.deserialize(new JsonPrimitive(500));
        check(a.delay.get() == 20, "A wrapper must invoke the original range validation");
        a.delay.set(8);
        check(delay.serialize().getAsInt() == 8, "External source changes must appear immediately in the master");
        Setting<?> filter = child(master, a, "items");
        check(filter.editor() == Setting.Editor.ITEMS, "Item selection must retain its structured editor");
        JsonArray requested = items("minecraft:stone", "example:custom_item");
        filter.deserialize(requested);
        requested.add("minecraft:dirt");
        same(a.items, items("minecraft:stone", "example:custom_item"), "The bound writer must not retain caller-owned mutable JSON");
        JsonElement read = filter.serialize(); read.getAsJsonArray().add("minecraft:gravel");
        same(a.items, items("minecraft:stone", "example:custom_item"), "Serialized setting values must be isolated snapshots");
        check(filter.group().equals(a.name() + " / Materials"), "Source setting groups must remain distinguishable");

        Setting<?> hidden = child(master, a, "conditional");
        check(!hidden.visible(), "Original conditional visibility must be preserved");
        a.showConditional = true;
        check(hidden.visible(), "Conditional visibility must remain live");
        master.select("engine", "Second");
        check(!hidden.visible() && child(master, b, "delay").visible(), "Inactive engine settings must be hidden without being removed");
        check(master.settings().size() == 1 + a.settings().size() + b.settings().size(), "Every original setting must be bound, including hidden controls");
        a.choices = List.of("Winter", "Spring", "Summer");
        same(child(master, a, "palette").options(), a.choices, "Dynamic source choices must not freeze at construction");
        child(master, a, "action").cycle();
        check(a.actions == 1, "An original action must execute exactly once through its wrapper");
        check(!master.enabled() && !a.enabled() && !b.enabled(), "Editing settings must not start an automation");
    }

    private static void lifecycle() {
        List<String> events = new ArrayList<>();
        Source a = new Source("a", events), b = new Source("b", events);
        MasterModule master = master("owner", a, b);
        ModuleManager.installModules(List.of(a, b), List.of(master));
        master.setEnabled(true);
        check(master.enabled() && a.enabled() && !b.enabled(), "Only the selected engine may start");
        a.delay.set(12); events.clear();
        master.select("engine", "Second");
        same(events, List.of("a:stop", "b:start"), "A mode change must finish the old engine cleanup before starting the next");
        check(!a.resource && b.resource && a.delay.get() == 12, "Mode switches must release controls and preserve source values");
        master.tick(null);
        check(a.ticks == 0 && b.ticks == 1, "A hidden, stopped engine must not receive a master tick");
        a.setEnabled(true);
        check(master.enabled() && master.familyOption("engine").equals("First") && a.enabled() && !b.enabled(),
                "Native source activation must select its method and route through the visible owner");
        a.setEnabled(false);
        check(!master.enabled() && !a.enabled() && !b.enabled(), "Native completion must switch the visible owner off");
        master.select("engine", "Both"); master.setEnabled(true);
        a.selfStopOnTick = true; master.tick(null);
        check(master.enabled() && !a.enabled() && b.enabled(), "One completed feature must not stop a remaining compatible feature");
        b.selfStopOnTick = true; master.tick(null);
        check(!master.enabled() && !a.resource && !b.resource, "Completing the final feature must release the entire owner");
    }

    private static void keybindings() {
        Source a = new Source("a"), b = new Source("b");
        MasterModule master = master("owner", a, b);
        ModuleManager.installModules(List.of(a, b), List.of(master));
        master.setKeybind(65); master.setEnabled(true);
        check(a.keybind() == 65, "A selected source must receive the master keybinding");
        a.setKeybind(66);
        check(master.keybind() == 66 && a.keybind() == 66, "A native source binding change must update the owner");
        master.select("engine", "Second");
        check(b.keybind() == 66, "A new method must inherit the existing owner keybinding");
        master.setKeybind(-1);
        check(b.keybind() == -1, "Clearing the owner binding must clear the current source binding");
        master.select("engine", "First");
        check(a.keybind() == -1, "A cleared owner binding must not resurrect the inactive source's stale binding");
        master.select("engine", "Both"); master.setKeybind(67);
        check(a.keybind() == 67 && b.keybind() == 67, "Compatible selected features must share one parent key");
        check(ModuleManager.all().stream().filter(m -> m.keybind() == 67).count() == 1, "Only one visible keybinding target may exist");
        a.held = true;
        check(master.holdKeybind(), "The selected source's hold behavior must remain intact");
        a.reserved = true;
        check(master.keybindReservedBySetting(), "Source action bindings must retain precedence over the module toggle");
    }

    private static void restoration() {
        List<String> events = new ArrayList<>();
        Source a = new Source("a", events), b = new Source("b", events), c = new Source("c", events);
        MasterModule master = new MasterModule("owner", "Owner", "", ModuleCategory.AUTOMATION, List.of(a, b, c));
        master.addFamily("engine", "Engine", "", "Initial", new MasterModule.Option("Initial", a, b), new MasterModule.Option("Next", c)).finishSettings();
        ModuleManager.installModules(List.of(a, b, c), List.of(master));
        master.setEnabled(true);
        AtomicBoolean restored = new AtomicBoolean();
        b.afterStop = () -> { if (restored.compareAndSet(false, true)) a.setEnabled(true); };
        c.beforeStart = () -> check(!a.resource && !b.resource, "A restored sibling still owned controls when the new method started");
        events.clear(); master.select("engine", "Next");
        check(restored.get() && !a.enabled() && !b.enabled() && c.enabled(), "Mode handoff must drain source cleanup restorations");
        check(events.indexOf("b:stop") < events.lastIndexOf("a:stop") && events.lastIndexOf("a:stop") < events.indexOf("c:start"),
                "The restored earlier sibling must be stopped before the replacement starts");
        c.afterStop = () -> b.setEnabled(true);
        master.setEnabled(false);
        check(!a.resource && !b.resource && !c.resource, "Stopping the master must drain restorations too");
    }

    private static void failureCleanup() {
        Source a = new Source("a"), b = new Source("b");
        MasterModule master = master("owner", a, b);
        ModuleManager.installModules(List.of(a, b), List.of(master));
        master.select("engine", "Both"); b.failStart = true;
        expect(IllegalStateException.class, () -> master.setEnabled(true));
        check(!master.enabled() && !a.enabled() && !b.enabled() && !a.resource && !b.resource,
                "A partial enable failure must release both completed and partially started sources");
        check(a.stops == 1 && b.stops == 1, "Each acquired resource needs exactly one cleanup after a failed start");
        b.failStart = false; master.setEnabled(true); a.failStop = true; b.failStop = true;
        IllegalStateException failure = expect(IllegalStateException.class, () -> master.setEnabled(false));
        check(!master.enabled() && !a.resource && !b.resource && !a.enabled() && !b.enabled(),
                "One cleanup exception must not skip the other source cleanup");
        check(failure.getSuppressed().length == 1, "Additional cleanup failures must remain diagnosable");
        a.failStop = false; b.failStop = false;
        master.select("engine", "First"); master.setEnabled(true); b.failStart = true;
        expect(IllegalStateException.class, () -> master.select("engine", "Second"));
        check(!master.enabled() && !a.resource && !b.resource, "Failed active mode changes must leave a stopped owner");
    }

    private static void immediateCompletion() {
        Source a = new Source("a"), b = new Source("b");
        MasterModule master = master("owner", a, b);
        ModuleManager.installModules(List.of(a, b), List.of(master));
        a.selfStopOnStart = true;
        master.setEnabled(true);
        check(!master.enabled() && !a.enabled() && !a.resource, "An engine that rejects or completes enable must not leave a false ON master");
        master.select("engine", "Off"); master.setEnabled(true);
        check(!master.enabled() && !a.enabled() && !b.enabled(), "An empty feature selection must stay off");
    }

    private static void conflicts() {
        Source a = new Source("exclusive"), b = new Source("compatible"), other = new Source("peer");
        a.groups.add("movement"); b.groups.add("movement"); other.groups.add("movement");
        b.exemptions.add(other); other.exemptions.add(b);
        MasterModule owner = master("main", a, b), peer = single("peer_owner", other);
        ModuleManager.installModules(List.of(a, b, other), List.of(owner, peer));
        owner.select("engine", "Second"); owner.setEnabled(true); peer.setEnabled(true);
        check(owner.enabled() && peer.enabled() && b.enabled() && other.enabled(),
                "The actual selected child exception must win over aggregate conflict groups");
        owner.select("engine", "First");
        check(owner.enabled() && a.enabled() && !peer.enabled() && !other.enabled() && !other.resource,
                "Selecting a conflicting child must release the other visible owner");
        owner.select("engine", "Second"); peer.setEnabled(true);
        check(owner.enabled() && peer.enabled(), "Returning to compatible methods must restore coexistence");
        owner.setEnabled(false); peer.setEnabled(false);
        a.groups.clear(); b.groups.clear(); other.groups.clear();
        a.explicitConflicts.add(other); owner.select("engine", "First"); owner.setEnabled(true); peer.setEnabled(true);
        check(!owner.enabled() && peer.enabled(), "A one-sided original conflict rule must be checked in both directions");
    }

    private static void internalConflict() {
        Source a = new Source("a"), b = new Source("b"); a.groups.add("inventory"); b.groups.add("inventory");
        MasterModule master = master("owner", a, b);
        ModuleManager.installModules(List.of(a, b), List.of(master)); master.select("engine", "Both");
        IllegalStateException failure = expect(IllegalStateException.class, () -> master.setEnabled(true));
        check(failure.getMessage().contains("Conflicting methods"), "Conflicting internal selections should explain their invalid ownership");
        check(!master.enabled() && !a.resource && !b.resource, "An invalid combined mode must not leave the first source running");
    }

    private static void invalidRegistries() {
        Source a = new Source("a"), b = new Source("b");
        MasterModule master = master("owner", a, b);
        expect(IllegalStateException.class, () -> ModuleManager.installModules(List.of(a, b), List.of(master, a)));
        expect(IllegalStateException.class, () -> ModuleManager.installModules(List.of(a, b), List.of(master, single("other", a))));
        expect(IllegalStateException.class, () -> ModuleManager.installModules(List.of(a, b), List.of(a)));
        expect(IllegalStateException.class, () -> ModuleManager.installModules(List.of(a, new Source("a")), List.of(a)));
        expect(IllegalStateException.class, () -> ModuleManager.installModules(List.of(a, b), List.of(master("a", a, b))));
        expect(IllegalArgumentException.class, () -> new MasterModule("nested", "Nested", "", ModuleCategory.UTILITY, List.of(master)));
        ModuleManager.installModules(List.of(), List.of());
    }

    private static void legacyMigration() {
        Source a = new Source("legacy_a"), b = new Source("legacy_b"), labels = new Source("legacy_labels");
        MasterModule master = new MasterModule("combined", "Combined", "", ModuleCategory.SCANNERS, List.of(a, b, labels));
        master.addFamily("engine", "Engine", "", "First", new MasterModule.Option("First", a), new MasterModule.Option("Second", b),
                new MasterModule.Option("Both", a, b), new MasterModule.Option("Off"));
        master.addFamily("labels", "Labels", "", "On", new MasterModule.Option("On", labels), new MasterModule.Option("Off")).finishSettings();
        ModuleManager.installModules(List.of(a, b, labels), List.of(master));
        JsonObject root = root(2), entries = root.getAsJsonObject("modules");
        JsonObject oldA = entry(false, 66), oldB = entry(true, 77);
        oldA.getAsJsonObject("settings").add("items", items("minecraft:stone"));
        oldB.getAsJsonObject("settings").add("items", items("minecraft:amethyst_shard", "example:ore"));
        oldB.getAsJsonObject("settings").addProperty("delay", 16);
        JsonObject extra = new JsonObject(); extra.addProperty("selectedPreset", "survival"); extra.add("path", items("a", "b")); oldB.add("extra", extra);
        entries.add(a.id(), oldA); entries.add(b.id(), oldB);
        ConfigManager.apply(root, ModuleManager.all());
        check(master.enabled() && b.enabled() && !a.enabled() && !labels.enabled(), "Legacy activation must select only the previously active features");
        same(master.familyOption("engine"), "Second", "Legacy engine selection lost"); same(master.familyOption("labels"), "Off", "Previously absent optional features must stay off");
        check(master.keybind() == 77 && b.keybind() == 77 && b.delay.get() == 16, "Selected legacy binding/settings did not migrate");
        same(a.items, items("minecraft:stone"), "Inactive original filters must be preserved");
        same(b.items, items("minecraft:amethyst_shard", "example:ore"), "Active original filters must remain exact registry-ID arrays");
        same(b.extra, extra, "Original extra-state shape must survive migration");
        JsonObject stored = ConfigManager.snapshot(ModuleManager.all(), root);
        check(stored.get("schema").getAsInt() == 3 && stored.getAsJsonObject("modules").has(master.id()), "First migrated save must add a schema3 master entry");
        check(stored.getAsJsonObject("modules").has(a.id()) && stored.getAsJsonObject("modules").has(b.id()), "Migration must retain old source entries");
    }

    private static void masterPrecedence() {
        Source a = new Source("a"), b = new Source("b"); MasterModule master = master("owner", a, b);
        ModuleManager.installModules(List.of(a, b), List.of(master));
        JsonObject root = root(3), entries = root.getAsJsonObject("modules");
        JsonObject rawA = entry(true, 70); rawA.getAsJsonObject("settings").add("items", items("minecraft:dirt"));
        entries.add(a.id(), rawA); entries.add(b.id(), entry(true, 71));
        JsonObject consolidated = entry(false, -1); consolidated.getAsJsonObject("settings").addProperty("mode_engine", "Second");
        consolidated.getAsJsonObject("settings").add(a.id() + "__items", items("minecraft:stone")); entries.add(master.id(), consolidated);
        ConfigManager.apply(root, ModuleManager.all());
        check(!master.enabled() && !a.enabled() && !b.enabled(), "Explicit new OFF must override stale legacy ON flags");
        same(master.familyOption("engine"), "Second", "Explicit new mode must override legacy activation");
        same(a.items, items("minecraft:stone"), "Live master values must override duplicate legacy metadata");
        check(master.keybind() == -1 && b.keybind() == -1, "An explicitly cleared new binding must override legacy bindings");
        consolidated.addProperty("enabled", true); consolidated.addProperty("keybind", 72);
        ConfigManager.apply(root, ModuleManager.all());
        check(master.enabled() && b.enabled() && !a.enabled() && b.keybind() == 72, "Only the new selected mode may restart after applying schema3 data");
    }

    private static void snapshotRetention() {
        Source a = new Source("a"), b = new Source("b"); MasterModule master = master("owner", a, b);
        ModuleManager.installModules(List.of(a, b), List.of(master));
        JsonObject previous = root(2); previous.addProperty("futureRoot", "preserve");
        JsonObject entries = previous.getAsJsonObject("modules"), old = entry(false, -1);
        old.addProperty("futureModule", 42); old.getAsJsonObject("settings").addProperty("futureSetting", "preserve");
        entries.add(a.id(), old); JsonObject unknown = new JsonObject(); unknown.addProperty("payload", "untouched"); entries.add("uninstalled_source", unknown);
        a.items = items("minecraft:stone"); b.items = items("minecraft:dirt"); a.extra.addProperty("data", "source-owned");
        JsonObject before = previous.deepCopy(), saved = ConfigManager.snapshot(ModuleManager.all(), previous);
        same(previous, before, "Snapshot must not mutate the retained input object");
        same(saved.get("futureRoot"), before.get("futureRoot"), "Unknown root metadata must survive");
        JsonObject savedEntries = saved.getAsJsonObject("modules");
        same(savedEntries.get("uninstalled_source"), unknown, "Unknown source entries must survive");
        check(savedEntries.getAsJsonObject(a.id()).get("futureModule").getAsInt() == 42, "Unknown module metadata lost");
        same(savedEntries.getAsJsonObject(a.id()).getAsJsonObject("settings").get("futureSetting"), new JsonPrimitive("preserve"), "Unknown source setting lost");
        JsonObject masterSettings = savedEntries.getAsJsonObject(master.id()).getAsJsonObject("settings");
        check(masterSettings.has(b.id() + "__conditional") && masterSettings.has(b.id() + "__items"), "Inactive or conditionally hidden settings must still be serialized");
        same(savedEntries.getAsJsonObject(a.id()).get("extra"), a.extra, "Original extra data must remain on its original entry");
    }

    private static void activePresetRoundTrip() throws Exception {
        List<String> events = new ArrayList<>(); Source a = new Source("a", events), b = new Source("b", events);
        MasterModule master = master("owner", a, b); ModuleManager.installModules(List.of(a, b), List.of(master));
        a.guardWrites = b.guardWrites = () -> check(!a.resource && !b.resource, "Preset metadata was written while an engine still owned controls");
        master.select("engine", "Second"); master.setKeybind(80);
        b.items = items("minecraft:iron_ingot", "minecraft:gold_ingot"); b.delay.set(18); b.extra.addProperty("phase", "saved"); master.setEnabled(true);
        JsonObject saved = ConfigManager.snapshot(ModuleManager.all(), root(3));
        Path dir = Files.createTempDirectory("donutsuite-master-preset-");
        try {
            AtomicJsonStore preset = new AtomicJsonStore(dir.resolve("preset.json")); preset.write(saved);
            master.select("engine", "First"); a.items = items("minecraft:cobblestone"); b.items = items("minecraft:dirt"); b.delay.set(2); b.extra.addProperty("phase", "changed");
            master.setKeybind(81); events.clear();
            ConfigManager.apply(preset.read(), ModuleManager.all());
            check(master.enabled() && b.enabled() && !a.enabled() && !a.resource && b.resource, "An active preset must resume only its selected source");
            same(b.items, items("minecraft:iron_ingot", "minecraft:gold_ingot"), "The persisted item filter did not round-trip");
            check(b.delay.get() == 18 && b.extra.get("phase").getAsString().equals("saved") && master.keybind() == 80 && b.keybind() == 80,
                    "Preset metadata, extra state or binding did not round-trip");
            int stopped = events.indexOf("a:stop"), firstWrite = firstIndexEnding(events, ":write"), started = events.indexOf("b:start");
            check(stopped >= 0 && firstWrite > stopped && started > firstWrite, "Preset cleanup/write/restart order is wrong: " + events);
            check(events.subList(started + 1, events.size()).stream().noneMatch(s -> s.endsWith(":write")), "Some preset metadata was applied after the new source started");
            same(ConfigManager.snapshot(ModuleManager.all(), saved), saved, "Applying a saved preset must be idempotent, including raw source state");
        } finally {
            try (var paths = Files.walk(dir)) { for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) Files.delete(path); }
        }
    }

    private static int firstIndexEnding(List<String> values, String suffix) {
        for (int i = 0; i < values.size(); i++) if (values.get(i).endsWith(suffix)) return i;
        return -1;
    }
    private static MasterModule master(String id, Source a, Source b) {
        return new MasterModule(id, "Combined " + id, "Independent regression owner", ModuleCategory.AUTOMATION, List.of(a, b))
                .addFamily("engine", "Method", "Select the retained implementation", "First", new MasterModule.Option("First", a),
                        new MasterModule.Option("Second", b), new MasterModule.Option("Both", a, b), new MasterModule.Option("Off"))
                .finishSettings();
    }
    private static MasterModule single(String id, Source source) {
        return new MasterModule(id, id, "", ModuleCategory.UTILITY, List.of(source))
                .addFamily("feature", "Feature", "", "On", new MasterModule.Option("On", source), new MasterModule.Option("Off")).finishSettings();
    }
    private static Setting<?> child(MasterModule master, Source source, String id) { return MasterModule.childSetting(master, source.id() + "__" + id); }
    private static JsonArray items(String... values) { JsonArray array = new JsonArray(); for (String value : values) array.add(value); return array; }
    private static JsonObject root(int schema) { JsonObject root = new JsonObject(); root.addProperty("schema", schema); root.add("modules", new JsonObject()); return root; }
    private static JsonObject entry(boolean enabled, int key) {
        JsonObject entry = new JsonObject(); entry.addProperty("enabled", enabled); entry.addProperty("keybind", key); entry.add("settings", new JsonObject()); return entry;
    }
    private static void run(String name, Checked test) throws Exception {
        ModuleManager.installModules(List.of(), List.of());
        try { test.run(); scenarios++; System.out.println("[HOST TEST] PASS master: " + name); }
        finally {
            for (Module module : List.copyOf(ModuleManager.all())) if (module.enabled()) module.setEnabled(false);
            ModuleManager.installModules(List.of(), List.of());
        }
    }
    private static void check(boolean valid, String reason) { if (!valid) throw new AssertionError(reason); }
    private static void same(Object actual, Object expected, String reason) { check(java.util.Objects.equals(actual, expected), reason + ": expected " + expected + ", got " + actual); }
    private static <T extends Throwable> T expect(Class<T> type, Runnable action) {
        try { action.run(); }
        catch (Throwable problem) { if (type.isInstance(problem)) return type.cast(problem); throw new AssertionError("Expected " + type.getSimpleName() + ", got " + problem, problem); }
        throw new AssertionError("Expected " + type.getSimpleName() + " but the operation succeeded");
    }
    @FunctionalInterface private interface Checked { void run() throws Exception; }

    /** Tracks observable resources and original validation, not the master implementation's internals. */
    private static final class Source extends Module {
        final List<String> events;
        final Setting.Int delay;
        final Set<String> groups = new HashSet<>();
        final Set<Module> exemptions = new HashSet<>(), explicitConflicts = new HashSet<>();
        JsonArray items = items("minecraft:stone");
        JsonObject extra = new JsonObject();
        List<String> choices = List.of("Winter", "Spring");
        String palette = "Winter";
        boolean showConditional, resource, failStart, failStop, selfStopOnStart, selfStopOnTick, held, reserved;
        int starts, stops, ticks, actions;
        Runnable beforeStart = () -> { }, afterStop = () -> { }, guardWrites = () -> { };
        Source(String id) { this(id, new ArrayList<>()); }
        Source(String id, List<String> events) {
            super(id, "Original " + id, "Independent test implementation", ModuleCategory.AUTOMATION); this.events = events;
            delay = add(new Setting.Int("delay", "Delay", "Original bounded delay", 4, 2, 20, 2));
            add(new Setting.Bound("items", "Items", "Original item filter", Setting.Editor.ITEMS, "Materials", 0, 1, 1, List.of(),
                    () -> items, json -> {
                        if (!json.isJsonArray() || json.getAsJsonArray().asList().stream().anyMatch(v -> !v.isJsonPrimitive() || !v.getAsJsonPrimitive().isString()))
                            throw new IllegalArgumentException("Expected item ID strings");
                        guardWrites.run(); events.add(id() + ":write"); items = json.getAsJsonArray().deepCopy(); return true;
                    }, () -> true, null));
            add(new Setting.Bound("conditional", "Conditional", "Visible only in its original condition", Setting.Editor.BOOLEAN, "", 0, 1, 1,
                    List.of(), () -> new JsonPrimitive(false), json -> true, () -> showConditional, null));
            add(new Setting.Bound("palette", "Palette", "Original dynamic choices", Setting.Editor.CHOICE, "", 0, 1, 1, choices,
                    () -> new JsonPrimitive(palette), json -> { if (!choices.contains(json.getAsString())) return false; palette = json.getAsString(); return true; },
                    () -> true, null).withOptions(() -> choices));
            add(new Setting.Bound("action", "Action", "Original action", Setting.Editor.ACTION, "", 0, 1, 1, List.of(),
                    () -> JsonNull.INSTANCE, null, () -> true, () -> actions++));
        }
        @Override protected void onEnable() {
            beforeStart.run(); events.add(id() + ":start"); starts++; resource = true;
            if (failStart) throw new IllegalStateException(id() + " start failed");
            if (selfStopOnStart) setEnabled(false);
        }
        @Override protected void onDisable() {
            events.add(id() + ":stop"); stops++; resource = false; afterStop.run();
            if (failStop) throw new IllegalStateException(id() + " stop failed");
        }
        @Override public void tick(Minecraft client) { ticks++; if (selfStopOnTick) setEnabled(false); }
        @Override public Set<String> conflictGroups() { return Set.copyOf(groups); }
        @Override public boolean conflictsWith(Module other) { return !exemptions.contains(other) && (explicitConflicts.contains(other) || super.conflictsWith(other)); }
        @Override public boolean holdKeybind() { return held; }
        @Override public boolean keybindReservedBySetting() { return reserved; }
        @Override public JsonElement saveExtraData() { return extra.deepCopy(); }
        @Override public void loadExtraData(JsonElement json) { guardWrites.run(); events.add(id() + ":write"); extra = json.getAsJsonObject().deepCopy(); }
    }
}
