package com.donutsuite.ui;

import com.donutsuite.core.ConfigManager;
import com.donutsuite.core.InputBindings;
import com.donutsuite.core.Module;
import com.donutsuite.core.ModuleCategory;
import com.donutsuite.core.ModuleManager;
import com.donutsuite.core.ModuleProvider.UiAction;
import com.donutsuite.core.Setting;
import com.google.gson.JsonPrimitive;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.InputQuirks;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** Public, independently authored host for source modules and their live settings. */
public class DonutSuiteConfigScreen extends Screen implements ThemedScreen {
    protected final Screen parent;
    private Module selectedModule;
    private Module hoveredModule;
    private ModuleCategory selectedCategory;
    private String query = "", settingQuery = "", status = "";
    private EditBox search, settingSearch;
    private SuiteUi.Rect frame, searchBounds, listBounds, detailBounds, settingBounds, settingSearchBounds, panelBounds;
    private final SuiteUi.Scroll moduleScroll = new SuiteUi.Scroll(), settingScroll = new SuiteUi.Scroll();
    private final List<Hit> hits = new ArrayList<>();
    private List<Module> shownModules = List.of();
    private double settingsContent;
    private long lastFrame;
    private boolean narrowDetails;
    private boolean narrow;
    private Setting<?> draggedNumber;
    private SuiteUi.Rect draggedTrack;
    private ModulePanel activePanel;
    private boolean hasPanelLayout;

    public DonutSuiteConfigScreen(Screen parent) { this(parent, null); }
    public DonutSuiteConfigScreen(Screen parent, Module selectedModule) {
        super(Component.literal("Donut Suite"));
        this.parent = parent; this.selectedModule = ModuleManager.displayModule(selectedModule);
        if (this.selectedModule != null) { selectedCategory = this.selectedModule.category(); narrowDetails = true; }
    }

    /** Compatibility entry point for source settings which alter their visibility or content. */
    public void refresh() {
        if (search != null) query = search.getValue();
        if (settingSearch != null) settingQuery = settingSearch.getValue();
        if (width > 0 && height > 0) init();
    }

    @Override protected void init() {
        clearWidgets();
        frame = new SuiteUi.Rect(10, 10, Math.max(180, width - 20), Math.max(160, height - 20));
        int headerY = frame.y() + 12;
        int closeWidth = width < 440 ? 50 : 70;
        addRenderableWidget(new SuiteUi.Button(new SuiteUi.Rect(frame.right() - closeWidth - 12, headerY, closeWidth, 24), "Close", false, this::onClose));
        addRenderableWidget(new SuiteUi.Button(new SuiteUi.Rect(frame.right() - closeWidth - 84, headerY, 66, 24), "Presets", false,
                () -> Minecraft.getInstance().gui.setScreen(new PresetsScreen(this))));
        narrow = frame.w() < 460;
        int categories = frame.w() >= 820 ? 126 : 0;
        int top = frame.y() + 82, bottom = frame.bottom() - 28;
        int listX = frame.x() + 12 + categories;
        int listW = narrow ? frame.w() - 24 : Math.min(225, Math.max(158, (frame.w() - categories) / 3));
        listBounds = new SuiteUi.Rect(listX, top, listW, Math.max(60, bottom - top));
        int detailX = narrow ? listX : listBounds.right() + 12;
        detailBounds = new SuiteUi.Rect(detailX, top, narrow ? listW : frame.right() - detailX - 12, listBounds.h());
        searchBounds = new SuiteUi.Rect(listX, frame.y() + 46, narrow ? listW - 88 : listW, 28);
        search = addRenderableWidget(SuiteUi.field(font, searchBounds, "Search modules…", query));
        search.setResponder(value -> { query = value; moduleScroll.reset(); });
        if (selectedModule == null && !ModuleManager.all().isEmpty()) selectedModule = ModuleManager.all().getFirst();
        layoutSettings();
        setInitialFocus(search);
    }

    private void layoutSettings() {
        hasPanelLayout = selectedModule != null && selectedModule.panel() != null;
        int panelWidth = hasPanelLayout && detailBounds.w() >= 460 ? Math.min(250, detailBounds.w() / 2) : 0;
        settingBounds = new SuiteUi.Rect(detailBounds.x(), detailBounds.y() + 91,
                detailBounds.w() - (panelWidth == 0 ? 0 : panelWidth + 12), Math.max(30, detailBounds.h() - 91));
        settingSearchBounds = new SuiteUi.Rect(settingBounds.x(), detailBounds.y() + 57, settingBounds.w(), 28);
        panelBounds = panelWidth == 0 ? null : new SuiteUi.Rect(settingBounds.right() + 12, detailBounds.y(), panelWidth, detailBounds.h());
        if (settingSearch != null) removeWidget(settingSearch);
        settingSearch = addRenderableWidget(SuiteUi.field(font, settingSearchBounds, "Filter settings…", settingQuery));
        settingSearch.setResponder(value -> { settingQuery = value; settingScroll.reset(); });
        settingSearch.setVisible(!narrow || narrowDetails);
    }

    private boolean matches(Module module) {
        String term = query.strip().toLowerCase(Locale.ROOT);
        if (term.isEmpty()) return selectedCategory == null || module.category() == selectedCategory;
        return (module.searchText() + " " + module.category().title()).toLowerCase(Locale.ROOT).contains(term)
                || module.settings().stream().anyMatch(s -> (s.label() + " " + s.description()).toLowerCase(Locale.ROOT).contains(term));
    }

    private void select(Module module) {
        if (module != selectedModule || (narrow && !narrowDetails)) ModuleManager.uiAction(UiAction.MODULE_OPEN, module);
        selectedModule = module; settingQuery = ""; settingScroll.reset(); narrowDetails = true;
        layoutSettings();
    }

    private void category(ModuleCategory category) {
        if (selectedCategory != category) ModuleManager.uiAction(UiAction.CATEGORY, null);
        selectedCategory = category; query = ""; search.setValue(""); moduleScroll.reset(); narrowDetails = false;
        settingSearch.setVisible(!narrow);
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        long now = System.nanoTime();
        double dt = lastFrame == 0 ? 1.0 / 60 : Math.min(0.1, (now - lastFrame) / 1.0E9);
        lastFrame = now; moduleScroll.update(dt); settingScroll.update(dt);
        if ((selectedModule != null && selectedModule.panel() != null) != hasPanelLayout) layoutSettings();
        hits.clear(); activePanel = null;
        try (SuiteUi.ThemeFrame theme = SuiteUi.beginTheme(g, frame, mouseX, mouseY, partialTick)) {
        theme.background();
        SuiteUi.text(g, "DONUT SUITE", frame.x() + 16, frame.y() + 15, SuiteUi.TEXT);
        SuiteUi.text(g, "Your tools, in one place", frame.x() + 16, frame.y() + 29, SuiteUi.MUTED);
        g.fill(frame.x() + 12, frame.y() + 40, frame.right() - 12, frame.y() + 41, SuiteUi.BORDER);
        SuiteUi.rounded(g, searchBounds.x(), searchBounds.y(), searchBounds.w(), searchBounds.h(), SuiteUi.PANEL);
        shownModules = ModuleManager.all().stream().filter(this::matches).toList();
        drawCategories(g, mouseX, mouseY);
        if (!narrow || !narrowDetails) drawModules(g, mouseX, mouseY);
        if (!narrow || narrowDetails) drawSettings(g, mouseX, mouseY, partialTick);
        settingSearch.setVisible(!narrow || narrowDetails);
        long active = ModuleManager.all().stream().filter(module -> !module.settingsOnly() && module.enabled()).count();
        String bottom = ConfigManager.lastError() != null ? ConfigManager.lastError()
                : !status.isEmpty() ? status : ModuleManager.all().size() + " modules  ·  " + active + " enabled  ·  Changes save automatically";
        SuiteUi.text(g, SuiteUi.fit(font, bottom, frame.w() - 28), frame.x() + 14, frame.bottom() - 17,
                ConfigManager.lastError() == null ? SuiteUi.MUTED : SuiteUi.ERROR);
        super.extractRenderState(g, mouseX, mouseY, partialTick);
        theme.foreground();
        }
    }

    private void drawCategories(GuiGraphicsExtractor g, int mx, int my) {
        if (frame.w() >= 820) {
            int y = frame.y() + 52;
            categoryRow(g, "All modules", null, new SuiteUi.Rect(frame.x() + 12, y, 112, 26), mx, my);
            y += 34;
            for (ModuleCategory category : ModuleCategory.values()) {
                categoryRow(g, category.title(), category, new SuiteUi.Rect(frame.x() + 12, y, 112, 26), mx, my); y += 31;
            }
            int count = (int) ModuleManager.all().stream().filter(module -> !module.settingsOnly() && module.enabled()).count();
            if (y + 48 < frame.bottom()) SuiteUi.text(g, count + " active", frame.x() + 20, y + 20, SuiteUi.GOOD);
        } else {
            SuiteUi.Rect r = narrow ? new SuiteUi.Rect(searchBounds.right() + 6, searchBounds.y(), 82, 28)
                    : new SuiteUi.Rect(detailBounds.x(), searchBounds.y(), detailBounds.w(), 28);
            String title = narrow && narrowDetails ? "Modules" : selectedCategory == null ? "All categories" : selectedCategory.title();
            rowButton(g, r, title + (narrow && narrowDetails ? "" : "  ›"), false, mx, my, () -> {
                if (narrow && narrowDetails) { narrowDetails = false; return; }
                ModuleCategory[] categories = ModuleCategory.values();
                category(selectedCategory == null ? categories[0] : selectedCategory.ordinal() + 1 == categories.length ? null : categories[selectedCategory.ordinal() + 1]);
            });
            if (r.contains(mx, my)) g.setTooltipForNextFrame(Component.literal("Click to cycle categories. Search looks across every category."), mx, my);
        }
    }

    private void categoryRow(GuiGraphicsExtractor g, String title, ModuleCategory category, SuiteUi.Rect r, int mx, int my) {
        boolean selected = query.isBlank() && selectedCategory == category;
        if (selected || r.contains(mx, my)) SuiteUi.rounded(g, r.x(), r.y(), r.w(), r.h(), selected ? SuiteUi.SELECTED : SuiteUi.HOVER);
        SuiteUi.label(g, title, r, selected ? SuiteUi.ACCENT : SuiteUi.MUTED);
        hits.add(new Hit(r, () -> category(category), null));
    }

    private void drawModules(GuiGraphicsExtractor g, int mx, int my) {
        Module hovered = null;
        double content = shownModules.size() * 45.0;
        moduleScroll.clamp(Math.max(0, content - listBounds.h()));
        g.enableScissor(listBounds.x(), listBounds.y(), listBounds.right(), listBounds.bottom());
        if (shownModules.isEmpty()) {
            SuiteUi.text(g, "No matching modules", listBounds.x() + 8, listBounds.y() + 15, SuiteUi.MUTED);
            SuiteUi.text(g, "Try a different search", listBounds.x() + 8, listBounds.y() + 29, SuiteUi.MUTED);
        }
        for (int i = 0; i < shownModules.size(); i++) {
            Module module = shownModules.get(i);
            SuiteUi.Rect r = new SuiteUi.Rect(listBounds.x(), listBounds.y() + i * 45 - (int)moduleScroll.current, listBounds.w() - 7, 40);
            if (r.bottom() <= listBounds.y() || r.y() >= listBounds.bottom()) continue;
            if (r.contains(mx, my) && listBounds.contains(mx, my)) hovered = module;
            SuiteUi.rounded(g, r.x(), r.y(), r.w(), r.h(), module == selectedModule ? SuiteUi.SELECTED : r.contains(mx, my) ? SuiteUi.HOVER : SuiteUi.PANEL);
            if (module == selectedModule) SuiteUi.rounded(g, r.x(), r.y() + 8, 3, 24, SuiteUi.ACCENT);
            SuiteUi.text(g, SuiteUi.fit(font, module.name(), r.w() - (module.settingsOnly() ? 72 : 56)), r.x() + 10, r.y() + 8, SuiteUi.TEXT);
            SuiteUi.text(g, SuiteUi.fit(font, module.category().title(), r.w() - 55), r.x() + 10, r.y() + 23, SuiteUi.MUTED);
            if (module.settingsOnly()) {
                SuiteUi.Rect label = new SuiteUi.Rect(r.right() - 58, r.y() + 10, 53, 20);
                SuiteUi.label(g, "Settings", label, SuiteUi.MUTED);
            } else {
                SuiteUi.Rect toggle = new SuiteUi.Rect(r.right() - 42, r.y() + 10, 36, 20);
                SuiteUi.rounded(g, toggle.x(), toggle.y(), toggle.w(), toggle.h(), module.enabled() ? 0xFF315447 : 0xFF2C3039);
                SuiteUi.label(g, module.enabled() ? "ON" : "OFF", toggle, module.enabled() ? SuiteUi.GOOD : SuiteUi.MUTED);
                hits.add(new Hit(clipped(toggle, listBounds), () -> toggleModule(module), null));
            }
            hits.add(new Hit(clipped(r, listBounds), () -> select(module), module.settingsOnly() ? null : () -> toggleModule(module)));
        }
        g.disableScissor();
        if (hovered != hoveredModule) {
            hoveredModule = hovered;
            if (hovered != null) ModuleManager.uiAction(UiAction.HOVER, hovered);
        }
        SuiteUi.scrollbar(g, listBounds, moduleScroll.current, content);
    }

    private void drawSettings(GuiGraphicsExtractor g, int mx, int my, float partialTick) {
        if (selectedModule == null) {
            SuiteUi.text(g, "Choose a module to see its settings", detailBounds.x() + 10, detailBounds.y() + 20, SuiteUi.MUTED);
            return;
        }
        Module module = selectedModule;
        int availableHeader = panelBounds == null ? detailBounds.w() : settingBounds.w();
        SuiteUi.text(g, SuiteUi.fit(font, module.name(), availableHeader - 78), detailBounds.x() + 2, detailBounds.y() + 3, SuiteUi.TEXT);
        SuiteUi.Rect state = new SuiteUi.Rect(detailBounds.x() + availableHeader - 68, detailBounds.y() - 1, 68, 22);
        if (module.settingsOnly()) {
            SuiteUi.rounded(g, state.x(), state.y(), state.w(), state.h(), SuiteUi.PANEL);
            SuiteUi.label(g, "Settings", state, SuiteUi.MUTED);
        } else rowButton(g, state, module.enabled() ? "Enabled" : "Disabled", module.enabled(), mx, my, () -> toggleModule(module));
        SuiteUi.text(g, SuiteUi.fit(font, module.description(), availableHeader - 4), detailBounds.x() + 2, detailBounds.y() + 25, SuiteUi.MUTED);
        if (new SuiteUi.Rect(detailBounds.x(), detailBounds.y() + 22, availableHeader, 15).contains(mx, my)) {
            g.setTooltipForNextFrame(Component.literal(module.description()), mx, my);
        }
        SuiteUi.Rect binding = new SuiteUi.Rect(detailBounds.x(), detailBounds.y() + 39, availableHeader - (panelBounds == null && module.panel() != null ? 76 : 0), 15);
        String bind = module.settingsOnly() ? "Global settings" : (module.holdKeybind() ? "Hold: " : "Keybind: ") + InputBindings.label(module.keybind());
        SuiteUi.text(g, SuiteUi.fit(font, bind, binding.w() - 2), binding.x() + 2, binding.y(), SuiteUi.ACCENT);
        if (!module.settingsOnly()) hits.add(new Hit(binding, () -> openBind(module), null));
        if (module.panel() != null && panelBounds == null) {
            rowButton(g, new SuiteUi.Rect(detailBounds.x() + availableHeader - 72, detailBounds.y() + 34, 72, 20), "Preview", false, mx, my,
                    () -> Minecraft.getInstance().gui.setScreen(new ModulePanelScreen(this, module)));
        }
        SuiteUi.rounded(g, settingSearchBounds.x(), settingSearchBounds.y(), settingSearchBounds.w(), settingSearchBounds.h(), SuiteUi.PANEL);
        List<Setting<?>> settings = module.settings().stream().filter(Setting::visible)
                .filter(s -> (s.label() + " " + s.group() + " " + s.description()).toLowerCase(Locale.ROOT).contains(settingQuery.strip().toLowerCase(Locale.ROOT))).toList();
        settingsContent = settings.size() * 48.0;
        settingScroll.clamp(Math.max(0, settingsContent - settingBounds.h()));
        g.enableScissor(settingBounds.x(), settingBounds.y(), settingBounds.right(), settingBounds.bottom());
        if (settings.isEmpty()) SuiteUi.text(g, settingQuery.isBlank() ? "This module has no visible settings" : "No matching settings", settingBounds.x() + 8, settingBounds.y() + 15, SuiteUi.MUTED);
        for (int i = 0; i < settings.size(); i++) {
            Setting<?> setting = settings.get(i);
            SuiteUi.Rect r = new SuiteUi.Rect(settingBounds.x(), settingBounds.y() + i * 48 - (int)settingScroll.current, settingBounds.w() - 7, 43);
            if (r.bottom() <= settingBounds.y() || r.y() >= settingBounds.bottom()) continue;
            drawSetting(g, setting, r, mx, my);
        }
        g.disableScissor();
        SuiteUi.scrollbar(g, settingBounds, settingScroll.current, settingsContent);
        if (panelBounds != null && module.panel() != null) {
            activePanel = module.panel();
            g.enableScissor(panelBounds.x(), panelBounds.y(), panelBounds.right(), panelBounds.bottom());
            activePanel.extract(g, panelBounds.x(), panelBounds.y(), panelBounds.w(), panelBounds.h(), mx, my, partialTick);
            g.disableScissor();
        }
    }

    private void drawSetting(GuiGraphicsExtractor g, Setting<?> setting, SuiteUi.Rect r, int mx, int my) {
        boolean hovered = r.contains(mx, my) && settingBounds.contains(mx, my);
        SuiteUi.rounded(g, r.x(), r.y(), r.w(), r.h(), hovered ? SuiteUi.HOVER : SuiteUi.PANEL);
        String group = setting.group().isBlank() ? "" : setting.group() + " / ";
        SuiteUi.text(g, SuiteUi.fit(font, group + setting.label(), r.w() - 18), r.x() + 9, r.y() + 7, SuiteUi.TEXT);
        if (hovered && !setting.description().isBlank()) g.setTooltipForNextFrame(Component.literal(setting.description()), mx, my);
        String value = SuiteUi.value(setting);
        switch (setting.editor()) {
            case BOOLEAN -> {
                boolean on = setting.serialize().getAsBoolean();
                SuiteUi.text(g, on ? "On" : "Off", r.x() + 9, r.y() + 25, on ? SuiteUi.ACCENT : SuiteUi.MUTED);
                SuiteUi.Rect toggle = new SuiteUi.Rect(r.right() - 38, r.y() + 22, 28, 12);
                if (SuiteUi.modernToggles) {
                    SuiteUi.rounded(g, toggle.x(), toggle.y(), toggle.w(), toggle.h(), on ? SuiteUi.PRIMARY : SuiteUi.BORDER);
                    SuiteUi.rounded(g, toggle.x() + (on ? 16 : 2), toggle.y() + 2, 10, 8, on ? SuiteUi.ACCENT : SuiteUi.MUTED);
                } else {
                    g.outline(toggle.x() + 14, toggle.y(), 12, 12, on ? SuiteUi.ACCENT : SuiteUi.MUTED);
                    if (on) g.fill(toggle.x() + 17, toggle.y() + 3, toggle.x() + 23, toggle.y() + 9, SuiteUi.ACCENT);
                }
                hits.add(new Hit(clipped(r, settingBounds), () -> invoke(() -> SuiteUi.write(setting, new JsonPrimitive(!setting.serialize().getAsBoolean()))), null));
            }
            case NUMBER -> {
                SuiteUi.Rect track = new SuiteUi.Rect(r.x() + 10, r.y() + 28, Math.max(20, r.w() - 91), 6);
                double min = setting.minimum(), max = setting.maximum();
                double fraction = max <= min ? 0 : Math.max(0, Math.min(1, (setting.serialize().getAsDouble() - min) / (max - min)));
                SuiteUi.rounded(g, track.x(), track.y(), track.w(), track.h(), SuiteUi.BORDER);
                SuiteUi.rounded(g, track.x(), track.y(), (int)Math.round(fraction * track.w()), track.h(), SuiteUi.ACCENT);
                SuiteUi.text(g, SuiteUi.fit(font, value, 67), track.right() + 9, r.y() + 25, SuiteUi.ACCENT);
                SuiteUi.Rect dragHit = new SuiteUi.Rect(track.x(), r.y() + 21, track.w(), 18);
                hits.add(new Hit(clipped(dragHit, settingBounds), () -> { draggedNumber = setting; draggedTrack = track; setDragged(mx); }, null));
                hits.add(new Hit(clipped(r, settingBounds), () -> openEditor(setting), null));
            }
            case KEYBIND -> {
                SuiteUi.text(g, SuiteUi.fit(font, InputBindings.label(setting.serialize().getAsInt()) + "  ·  click to change", r.w() - 18), r.x() + 9, r.y() + 25, SuiteUi.ACCENT);
                hits.add(new Hit(clipped(r, settingBounds), () -> Minecraft.getInstance().gui.setScreen(new KeybindCaptureScreen(this, setting.label(), setting.serialize().getAsInt(), bind -> SuiteUi.write(setting, new JsonPrimitive(bind)))), null));
            }
            case ACTION -> {
                SuiteUi.text(g, "Run action  ›", r.x() + 9, r.y() + 25, SuiteUi.ACCENT);
                hits.add(new Hit(clipped(r, settingBounds), () -> invoke(setting::cycle), null));
            }
            default -> {
                if (setting.editor() == Setting.Editor.COLOR) {
                    try { SuiteUi.rounded(g, r.right() - 28, r.y() + 23, 18, 12, SuiteUi.color(setting.serialize())); }
                    catch (RuntimeException ignored) { }
                }
                SuiteUi.text(g, SuiteUi.fit(font, value.isBlank() ? "Click to edit" : value, r.w() - 43), r.x() + 9, r.y() + 25, SuiteUi.MUTED);
                hits.add(new Hit(clipped(r, settingBounds), () -> openEditor(setting), null));
            }
        }
    }

    private void rowButton(GuiGraphicsExtractor g, SuiteUi.Rect r, String title, boolean active, int mx, int my, Runnable action) {
        SuiteUi.rounded(g, r.x(), r.y(), r.w(), r.h(), active ? SuiteUi.SELECTED : r.contains(mx, my) ? SuiteUi.HOVER : SuiteUi.PANEL);
        SuiteUi.label(g, title, r, active ? SuiteUi.ACCENT : SuiteUi.MUTED);
        hits.add(new Hit(r, action, null));
    }
    private void openBind(Module module) {
        Minecraft.getInstance().gui.setScreen(new KeybindCaptureScreen(this, module.name(), module.keybind(), module::setKeybind));
    }
    private void toggleModule(Module module) {
        invoke(() -> { module.toggle(); ModuleManager.uiAction(UiAction.TOGGLE, module); });
    }
    private void openEditor(Setting<?> setting) {
        Minecraft.getInstance().gui.setScreen(setting.editor() == Setting.Editor.ITEMS
                ? new ItemSelectionScreen(this, setting) : new SettingEditorScreen(this, setting));
    }
    private void invoke(Runnable action) {
        try { action.run(); status = ""; }
        catch (RuntimeException error) { status = error.getMessage() == null ? error.getClass().getSimpleName() : error.getMessage(); }
    }
    private void setDragged(double mouseX) {
        if (draggedNumber == null || draggedTrack == null) return;
        double fraction = Math.max(0, Math.min(1, (mouseX - draggedTrack.x()) / draggedTrack.w()));
        invoke(() -> SuiteUi.number(draggedNumber, draggedNumber.minimum() + fraction * (draggedNumber.maximum() - draggedNumber.minimum())));
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean twice) {
        if (super.mouseClicked(event, twice)) return true;
        if (activePanel != null && panelBounds.contains(event.x(), event.y()) && activePanel.mouseClicked(event, twice)) return true;
        for (Hit hit : hits) {
            if (hit.rect.contains(event.x(), event.y())) {
                if (event.button() == 1) { clearFocus(); hit.left.run(); return true; }
                if (event.button() == 3 && hit.right != null) { clearFocus(); hit.right.run(); return true; }
            }
        }
        return false;
    }
    @Override public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (draggedNumber != null) { setDragged(event.x()); return true; }
        if (activePanel != null && activePanel.mouseDragged(event, dx, dy)) return true;
        return super.mouseDragged(event, dx, dy);
    }
    @Override public boolean mouseReleased(MouseButtonEvent event) {
        if (draggedNumber != null) { draggedNumber = null; draggedTrack = null; ModuleManager.saveNow(); return true; }
        if (activePanel != null && activePanel.mouseReleased(event)) return true;
        return super.mouseReleased(event);
    }
    @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (activePanel != null && panelBounds.contains(x, y) && activePanel.mouseScrolled(x, y, horizontal, vertical)) return true;
        if ((!narrow || narrowDetails) && settingBounds.contains(x, y)) { settingScroll.wheel(vertical, Math.max(0, settingsContent - settingBounds.h())); return true; }
        if ((!narrow || !narrowDetails) && listBounds.contains(x, y)) { moduleScroll.wheel(vertical, Math.max(0, shownModules.size() * 45 - listBounds.h())); return true; }
        return super.mouseScrolled(x, y, horizontal, vertical);
    }
    @Override public boolean keyPressed(KeyEvent event) {
        if ((event.modifiers() & InputQuirks.EDIT_SHORTCUT_KEY_MODIFIER) != 0 && event.key() == InputConstants.KEY_F) {
            setFocused(search); search.setFocused(true); return true;
        }
        if (!(getFocused() instanceof EditBox)) {
            if (event.key() == InputConstants.KEY_RETURN && selectedModule != null && !selectedModule.settingsOnly()) { toggleModule(selectedModule); return true; }
            if ((event.key() == InputConstants.KEY_UP || event.key() == InputConstants.KEY_DOWN) && !shownModules.isEmpty()) {
                int at = shownModules.indexOf(selectedModule);
                at = Math.max(0, Math.min(shownModules.size() - 1, at + (event.key() == InputConstants.KEY_UP ? -1 : 1)));
                select(shownModules.get(at));
                moduleScroll.target = Math.max(0, Math.min(at * 45, shownModules.size() * 45 - listBounds.h()));
                return true;
            }
        }
        return super.keyPressed(event);
    }
    @Override public void removed() { SuiteUi.removed(); super.removed(); }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void onClose() { ModuleManager.saveNow(); Minecraft.getInstance().gui.setScreen(parent); }
    private static SuiteUi.Rect clipped(SuiteUi.Rect rect, SuiteUi.Rect viewport) {
        int left = Math.max(rect.x(), viewport.x()), top = Math.max(rect.y(), viewport.y());
        return new SuiteUi.Rect(left, top, Math.max(0, Math.min(rect.right(), viewport.right()) - left), Math.max(0, Math.min(rect.bottom(), viewport.bottom()) - top));
    }
    private record Hit(SuiteUi.Rect rect, Runnable left, Runnable right) { }
}
