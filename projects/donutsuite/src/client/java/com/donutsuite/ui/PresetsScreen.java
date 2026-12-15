package com.donutsuite.ui;

import com.donutsuite.core.ConfigManager;
import com.donutsuite.core.ModuleManager;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

final class PresetsScreen extends Screen implements ThemedScreen {
    private final Screen parent;
    private SuiteUi.Rect box, list, field;
    private EditBox name;
    private List<String> presets = List.of();
    private final List<Row> rows = new ArrayList<>();
    private final SuiteUi.Scroll scroll = new SuiteUi.Scroll();
    private String selected = "", message = "";
    private String draftName = "";
    private boolean failed;
    private long lastFrame;
    PresetsScreen(Screen parent) { super(Component.literal("Presets")); this.parent = parent; }

    @Override protected void init() {
        if (name != null) draftName = name.getValue();
        clearWidgets();
        int w = Math.min(580, width - 32), h = Math.min(440, height - 32);
        box = new SuiteUi.Rect((width - w) / 2, (height - h) / 2, w, h);
        field = new SuiteUi.Rect(box.x() + 16, box.y() + 60, w - 132, 30);
        name = addRenderableWidget(SuiteUi.field(font, field, "Preset name…", draftName));
        name.setMaxLength(64);
        addRenderableWidget(new SuiteUi.Button(new SuiteUi.Rect(field.right() + 8, field.y(), 92, 30), "Save current", true, this::save));
        list = new SuiteUi.Rect(box.x() + 16, field.bottom() + 16, w - 32, Math.max(30, h - 182));
        int buttonW = (w - 44) / 3;
        addRenderableWidget(new SuiteUi.Button(new SuiteUi.Rect(box.x() + 16, box.bottom() - 42, buttonW, 26), "Back", false, this::onClose));
        addRenderableWidget(new SuiteUi.Button(new SuiteUi.Rect(box.x() + 22 + buttonW, box.bottom() - 42, buttonW, 26), "Refresh", false, this::reload));
        addRenderableWidget(new SuiteUi.Button(new SuiteUi.Rect(box.right() - 16 - buttonW, box.bottom() - 42, buttonW, 26), "Load selected", true, this::load));
        reload(); setInitialFocus(name);
    }
    private void reload() { presets = ConfigManager.listPresets(); scroll.clamp(Math.max(0, presets.size() * 34 - list.h())); }
    private void save() {
        try {
            String candidate = name.getValue().strip();
            ConfigManager.savePreset(candidate, ModuleManager.all()); selected = candidate;
            message = "Saved preset: " + candidate; failed = false; reload();
        } catch (Exception error) { message = error.getMessage() == null ? error.getClass().getSimpleName() : error.getMessage(); failed = true; }
    }
    private void load() {
        try {
            String candidate = selected.isBlank() ? name.getValue().strip() : selected;
            ConfigManager.loadPreset(candidate, ModuleManager.all()); ModuleManager.saveNow();
            message = "Loaded preset: " + candidate; failed = false;
        } catch (Exception error) { message = error.getMessage() == null ? error.getClass().getSimpleName() : error.getMessage(); failed = true; }
    }
    @Override public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float dt) {
        long now = System.nanoTime(); scroll.update(lastFrame == 0 ? 1.0 / 60 : Math.min(0.1, (now - lastFrame) / 1.0E9)); lastFrame = now;
        rows.clear();
        try (SuiteUi.ThemeFrame theme = SuiteUi.beginTheme(g, box, mx, my, dt)) {
        theme.background();
        SuiteUi.text(g, "Presets", box.x() + 16, box.y() + 13, 14, SuiteUi.TEXT);
        SuiteUi.text(g, SuiteUi.fit(font, "Module states, keybinds and every setting, saved together.", box.w() - 32), box.x() + 16, box.y() + 36, SuiteUi.MUTED);
        SuiteUi.rounded(g, field.x(), field.y(), field.w(), field.h(), SuiteUi.PANEL);
        g.enableScissor(list.x(), list.y(), list.right(), list.bottom());
        if (presets.isEmpty()) {
            SuiteUi.text(g, "No presets yet", list.x() + 8, list.y() + 18, SuiteUi.TEXT);
            SuiteUi.text(g, "Give your current setup a name above.", list.x() + 8, list.y() + 35, SuiteUi.MUTED);
        }
        for (int i = 0; i < presets.size(); i++) {
            String preset = presets.get(i);
            SuiteUi.Rect row = new SuiteUi.Rect(list.x(), list.y() + i * 34 - (int)scroll.current, list.w() - 6, 29);
            if (row.bottom() <= list.y() || row.y() >= list.bottom()) continue;
            boolean chosen = selected.equals(preset);
            SuiteUi.rounded(g, row.x(), row.y(), row.w(), row.h(), chosen ? SuiteUi.SELECTED : row.contains(mx, my) ? SuiteUi.HOVER : SuiteUi.PANEL);
            SuiteUi.label(g, preset, row, chosen ? SuiteUi.ACCENT : SuiteUi.TEXT);
            rows.add(new Row(row, preset));
        }
        g.disableScissor(); SuiteUi.scrollbar(g, list, scroll.current, presets.size() * 34);
        if (!message.isBlank()) SuiteUi.text(g, SuiteUi.fit(font, message, box.w() - 32), box.x() + 16, box.bottom() - 63, failed ? SuiteUi.ERROR : SuiteUi.GOOD);
        theme.flush();
        super.extractRenderState(g, mx, my, dt);
        theme.foreground();
        }
    }
    @Override public boolean mouseClicked(MouseButtonEvent event, boolean twice) {
        if (super.mouseClicked(event, twice)) return true;
        if (event.button() == 1 && list.contains(event.x(), event.y())) for (Row row : rows) if (row.rect.contains(event.x(), event.y())) {
            selected = row.name; name.setValue(selected); if (twice) load(); return true;
        }
        return false;
    }
    @Override public boolean mouseScrolled(double x, double y, double h, double v) {
        if (list.contains(x, y)) { scroll.wheel(v, Math.max(0, presets.size() * 34 - list.h())); return true; }
        return super.mouseScrolled(x, y, h, v);
    }
    @Override public void removed() { SuiteUi.removed(); super.removed(); }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void onClose() {
        if (parent instanceof DonutSuiteConfigScreen suite) suite.refresh();
        Minecraft.getInstance().gui.setScreen(parent);
    }
    private record Row(SuiteUi.Rect rect, String name) { }
}
