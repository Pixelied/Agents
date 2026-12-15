package com.donutsuite.core;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/** One user-facing owner for several retained implementations and their live settings. */
public class MasterModule extends Module {
    public record Option(String label, List<Module> modules) {
        public Option {
            if (label == null || label.isBlank()) throw new IllegalArgumentException("An option needs a label");
            modules = List.copyOf(modules);
        }
        public Option(String label, Module... modules) { this(label, List.of(modules)); }
    }
    private static final class Family {
        final String id;
        final List<Option> options;
        String selected;
        Family(String id, String selected, List<Option> options) {
            this.id = id; this.selected = selected; this.options = options;
        }
        Option choice() { return options.stream().filter(o -> o.label().equals(selected)).findFirst().orElseThrow(); }
    }
    private final List<Module> members;
    private final LinkedHashMap<String, Family> families = new LinkedHashMap<>();
    private final Map<Module, String> memberLabels = new IdentityHashMap<>();
    private int applying;
    private boolean changingBind;
    private boolean finished;

    public MasterModule(String id, String name, String description, ModuleCategory category, List<Module> members) {
        super(id, name, description, category);
        if (members.isEmpty() || new LinkedHashSet<>(members).size() != members.size())
            throw new IllegalArgumentException("Master members must be nonempty and unique");
        if (members.stream().anyMatch(m -> m instanceof MasterModule))
            throw new IllegalArgumentException("Nested masters are not supported");
        this.members = List.copyOf(members);
    }

    public MasterModule addFamily(String id, String label, String description, String defaultOption, Option... options) {
        if (finished || families.containsKey(id) || options.length == 0)
            throw new IllegalArgumentException("Invalid or duplicate mode family: " + id);
        List<Option> choices = List.of(options);
        if (choices.stream().map(Option::label).distinct().count() != choices.size()
                || choices.stream().noneMatch(o -> o.label().equals(defaultOption)))
            throw new IllegalArgumentException("Invalid default or repeated mode in " + id);
        for (Option option : choices) for (Module member : option.modules()) {
            if (!members.contains(member)) throw new IllegalArgumentException("Foreign member " + member.id());
            if (families.values().stream().anyMatch(f -> f.options.stream().anyMatch(o -> o.modules().contains(member))))
                throw new IllegalArgumentException("Member appears in different mode families: " + member.id());
        }
        Family family = new Family(id, defaultOption, choices);
        families.put(id, family);
        add(new Setting.Bound("mode_" + id, label, description, Setting.Editor.CHOICE, "", 0, 1, 1,
                choices.stream().map(Option::label).toList(), () -> new JsonPrimitive(family.selected),
                json -> { select(id, json.getAsString()); return true; }, () -> true, null));
        return this;
    }

    public MasterModule labelMember(Module member, String label) {
        if (!members.contains(member)) throw new IllegalArgumentException("Not a member");
        memberLabels.put(member, label);
        return this;
    }
    protected String memberSettingGroup(Module member) { return memberLabels.getOrDefault(member, member.name()); }
    protected boolean includeMemberSetting(Module member, Setting<?> setting) { return true; }
    protected boolean memberSettingsVisible(Module member) { return selectedMembers().contains(member); }

    public MasterModule finishSettings() {
        if (finished) throw new IllegalStateException("Settings already bound");
        for (Module member : members) {
            if (families.values().stream().noneMatch(f -> f.options.stream().anyMatch(o -> o.modules().contains(member))))
                throw new IllegalStateException("Unreachable member: " + member.id());
            for (Setting<?> original : member.settings()) {
                if (!includeMemberSetting(member, original)) continue;
                String group = memberSettingGroup(member);
                if (!original.group().isBlank() && !original.group().equals("Gooba")) group += " / " + original.group();
                Setting.Bound bound = new Setting.Bound(member.id() + "__" + original.id(), original.label(),
                        original.description(), original.editor(), group,
                        original.minimum(), original.maximum(), original.increment(), original.options(),
                        original::serialize, value -> { original.deserialize(value); return true; },
                        () -> memberSettingsVisible(member) && original.visible(), original::cycle);
                bound.withOptions(original::options);
                add(bound);
            }
        }
        finished = true;
        return this;
    }

    public final List<Module> members() { return members; }
    public final List<Module> selectedMembers() {
        LinkedHashSet<Module> result = new LinkedHashSet<>();
        for (Family family : families.values()) result.addAll(family.choice().modules());
        return List.copyOf(result);
    }
    public final String familyOption(String id) {
        Family family = families.get(id);
        if (family == null) throw new IllegalArgumentException("Unknown mode family: " + id);
        return family.selected;
    }
    public final Map<String, String> selectedOptions() {
        LinkedHashMap<String, String> values = new LinkedHashMap<>();
        families.forEach((id, family) -> values.put(id, family.selected));
        return Collections.unmodifiableMap(values);
    }
    public static Setting<?> childSetting(Module module, String id) {
        return module.settings().stream().filter(s -> s.id().equals(id)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException(module.id() + " has no setting " + id));
    }

    public final void select(String id, String option) {
        Family family = families.get(id);
        if (family == null || family.options.stream().noneMatch(o -> o.label().equals(option)))
            throw new IllegalArgumentException("Unknown mode: " + id + "/" + option);
        if (family.selected.equals(option)) return;
        family.selected = option;
        for (Module member : selectedMembers()) syncBind(member, keybind());
        if (enabled()) {
            try { reconcile(); }
            catch (RuntimeException | Error problem) { setEnabled(false); throw problem; }
        }
        ModuleManager.configChanged();
    }

    private void reconcile() {
        applying++;
        try {
            List<Module> selected = selectedMembers();
            for (int pass = 0; pass < Math.max(4, members.size() * 2); pass++) {
                Module unselected = members.stream().filter(m -> !selected.contains(m) && m.enabled()).findFirst().orElse(null);
                if (unselected == null) break;
                unselected.setEnabled(false);
            }
            if (members.stream().anyMatch(m -> !selected.contains(m) && m.enabled()))
                throw new IllegalStateException("A source kept restoring an unselected mode in " + name());
            for (Module member : selected) {
                syncBind(member, keybind());
                if (!member.enabled()) member.setEnabled(true);
            }
        } finally { applying--; }
        if (members.stream().noneMatch(Module::enabled) && enabled()) setEnabled(false);
    }

    @Override protected void onEnable() { reconcile(); }
    @Override protected void onDisable() {
        applying++;
        try {
            RuntimeException failure = null;
            // Source cleanup can restore a previously paused peer. Drain those restorations too.
            for (int pass = 0; pass < Math.max(4, members.size() * 2); pass++) {
                Module active = members.stream().filter(Module::enabled).findFirst().orElse(null);
                if (active == null) break;
                try { active.setEnabled(false); }
                catch (RuntimeException problem) { if (failure == null) failure = problem; else failure.addSuppressed(problem); }
            }
            if (members.stream().anyMatch(Module::enabled)) throw new IllegalStateException("A source kept restoring itself in " + name());
            if (failure != null) throw failure;
        } finally { applying--; }
    }
    @Override public void tick(Minecraft client) {
        for (Module member : members) {
            if (!enabled()) break;
            if (member.enabled()) member.tick(client);
        }
        if (enabled() && members.stream().noneMatch(Module::enabled)) setEnabled(false);
    }

    final boolean routeMemberState(Module member, boolean enabled) {
        if (applying > 0) return false;
        if (!enabled) {
            applying++;
            try { member.setEnabled(false); } finally { applying--; }
            if (this.enabled() && members.stream().noneMatch(Module::enabled)) setEnabled(false);
            return true;
        }
        if (!selectedMembers().contains(member)) {
            Family family = families.values().stream().filter(f -> f.options.stream().anyMatch(o -> o.modules().contains(member)))
                    .findFirst().orElseThrow();
            Option option = family.options.stream().filter(o -> o.modules().contains(member))
                    .min(java.util.Comparator.comparingInt(o -> o.modules().size())).orElseThrow();
            select(family.id, option.label());
        }
        if (!this.enabled()) setEnabled(true);
        else if (!member.enabled()) {
            applying++;
            try { member.setEnabled(true); } finally { applying--; }
        }
        return true;
    }
    final boolean routeMemberBind(Module member, int key) {
        if (changingBind || !selectedMembers().contains(member)) return false;
        setKeybind(key);
        return true;
    }
    private void syncBind(Module member, int key) {
        if (member.keybind() == key) return;
        boolean before = changingBind;
        changingBind = true;
        try { member.setKeybind(key); } finally { changingBind = before; }
    }
    @Override protected void onKeybindChanged(int key) {
        for (Module member : selectedMembers()) syncBind(member, key);
    }
    @Override public boolean holdKeybind() {
        List<Module> selected = selectedMembers();
        return !selected.isEmpty() && selected.getFirst().holdKeybind();
    }
    @Override public boolean allowsKeybindWithScreen(Screen screen) {
        List<Module> selected = selectedMembers();
        return !selected.isEmpty() && selected.stream().allMatch(m -> m.allowsKeybindWithScreen(screen));
    }
    @Override public boolean keybindReservedBySetting() {
        return selectedMembers().stream().anyMatch(Module::keybindReservedBySetting);
    }
    @Override public Set<String> conflictGroups() {
        LinkedHashSet<String> groups = new LinkedHashSet<>();
        selectedMembers().forEach(m -> groups.addAll(m.conflictGroups()));
        return Set.copyOf(groups);
    }
    @Override public com.donutsuite.ui.ModulePanel panel() {
        return selectedMembers().stream().map(Module::panel).filter(java.util.Objects::nonNull).findFirst().orElse(null);
    }
    @Override public String stateLabel() {
        if (!enabled()) return "OFF";
        return members.stream().filter(Module::enabled).map(Module::stateLabel).filter(s -> !s.equals("ON"))
                .findFirst().orElse("ON");
    }
    @Override public ModuleStatus displayStatus() {
        List<Module> selected = selectedMembers();
        if (selected.size() == 1) return selected.getFirst().displayStatus();
        long running = selected.stream().filter(Module::enabled).count();
        if (enabled()) {
            ModuleStatus issue = selected.stream().map(Module::displayStatus)
                    .filter(s -> s.tone() == ModuleStatus.Tone.ERROR || s.tone() == ModuleStatus.Tone.WARNING)
                    .findFirst().orElse(null);
            if (issue != null) return issue;
            return ModuleStatus.running(running + " methods active", "Each selected method keeps its original settings.");
        }
        return ModuleStatus.idle(selected.isEmpty() ? "Choose a method below." : selected.size() + " methods selected");
    }
    @Override public String searchText() {
        return super.searchText() + " " + members.stream().map(m -> m.name() + " " + m.id()).collect(java.util.stream.Collectors.joining(" "));
    }

    /** Read old selections before enabling anything. A new master entry takes precedence over legacy entries. */
    public void migrateLegacy(JsonObject entries) {
        boolean anyActive = members.stream().anyMatch(m -> legacyEnabled(entries, m.id()));
        for (Family family : families.values()) {
            int best = 0;
            Option choice = null;
            for (Option option : family.options) {
                int active = 0;
                for (Module member : option.modules()) if (legacyEnabled(entries, member.id())) active++;
                int score = active == 0 ? 0 : active * 100 - option.modules().size();
                if (score > best) { best = score; choice = option; }
            }
            if (choice != null) family.selected = choice.label();
            else if (anyActive && family.options.stream().anyMatch(o -> o.modules().isEmpty())) {
                family.selected = family.options.stream().filter(o -> o.modules().isEmpty()).findFirst().orElseThrow().label();
            }
        }
        Module binding = selectedMembers().stream().filter(m -> m.keybind() != -1).findFirst()
                .orElseGet(() -> members.stream().filter(m -> m.keybind() != -1).findFirst().orElse(null));
        if (binding != null) setKeybind(binding.keybind());
    }
    public final boolean legacyEnabled(JsonObject entries) {
        return selectedMembers().stream().anyMatch(m -> legacyEnabled(entries, m.id()));
    }
    private static boolean legacyEnabled(JsonObject entries, String id) {
        try {
            JsonElement entry = entries.get(id);
            return entry != null && entry.isJsonObject() && entry.getAsJsonObject().has("enabled")
                    && entry.getAsJsonObject().get("enabled").getAsBoolean();
        } catch (RuntimeException malformed) { return false; }
    }
}
