package com.donutsuite.ui;

import com.donutsuite.core.ModuleManager;
import com.donutsuite.core.Setting;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Registry-backed item selection. Editing a draft never changes a running module. */
public final class ItemSelectionScreen extends Screen implements ThemedScreen {
    private static final int ROW_HEIGHT = 42;
    private static final int GAP = 6;
    private final Screen parent;
    private final Setting<?> setting;
    private final LinkedHashSet<String> selected = new LinkedHashSet<>();
    private final List<Entry> catalog = new ArrayList<>();
    private final List<Entry> filtered = new ArrayList<>();
    private final SuiteUi.Scroll scroll = new SuiteUi.Scroll();
    private EditBox search;
    private SuiteUi.Button selectedButton, clearButton;
    private ItemGrid grid;
    private SuiteUi.Rect box, searchBounds, viewport;
    private String query = "", error = "";
    private boolean selectedOnly, malformed;
    private int columns = 1, cellWidth, cursor;
    private long lastFrame;

    public ItemSelectionScreen(Screen parent, Setting<?> setting) {
        super(Component.literal(setting.label()));
        this.parent = parent;
        this.setting = setting;
        JsonElement initial = setting.serialize();
        if (initial != null && initial.isJsonArray()) {
            for (JsonElement element : initial.getAsJsonArray()) {
                if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isString()) selected.add(element.getAsString());
                else malformed = true;
            }
        } else malformed = true;
        if (malformed) error = "The saved value contains invalid entries. Clear to replace it, or Cancel.";

        Set<String> known = new LinkedHashSet<>();
        for (Item item : BuiltInRegistries.ITEM) {
            String id = BuiltInRegistries.ITEM.getKey(item).toString();
            ItemStack stack = item.getDefaultInstance();
            if (stack.isEmpty()) continue;
            String name = item.getName(stack).getString();
            catalog.add(new Entry(id, name, stack, false));
            known.add(id);
        }
        // Keep removed mod items editable instead of silently discarding a user's stored selection.
        for (String id : selected) if (!known.contains(id)) catalog.add(new Entry(id, "Unavailable item", ItemStack.EMPTY, true));
        catalog.sort(Comparator.comparing(Entry::name, String.CASE_INSENSITIVE_ORDER).thenComparing(Entry::id));
    }

    @Override protected void init() {
        boolean focusGrid = grid != null && grid.isFocused();
        if (search != null) query = search.getValue();
        clearWidgets();
        int margin = width < 360 || height < 280 ? 8 : 16;
        int w = Math.max(1, Math.min(860, width - margin * 2));
        int h = Math.max(1, Math.min(620, height - margin * 2));
        box = new SuiteUi.Rect((width - w) / 2, (height - h) / 2, w, h);
        int inset = 12, innerWidth = Math.max(1, w - inset * 2);
        int controlsY = box.y() + (h < 300 ? 34 : 52);
        boolean oneControlRow = innerWidth >= 480;
        searchBounds = new SuiteUi.Rect(box.x() + inset, controlsY, oneControlRow ? innerWidth - 218 : innerWidth, 28);
        search = addRenderableWidget(SuiteUi.field(font, searchBounds, "Search names or item IDs…", query));
        search.setResponder(value -> { query = value; rebuildVisible(true); });

        int filterY = oneControlRow ? controlsY : controlsY + 34;
        int filterX = oneControlRow ? searchBounds.right() + GAP : box.x() + inset;
        int filterWidth = oneControlRow ? 140 : Math.min(160, Math.max(70, innerWidth - 78));
        selectedButton = addRenderableWidget(new SuiteUi.Button(new SuiteUi.Rect(filterX, filterY, filterWidth, 28),
                selectionLabel(), false, () -> {
                    selectedOnly = !selectedOnly;
                    selectedButton.setMessage(Component.literal(selectionLabel()));
                    rebuildVisible(true);
                }));
        clearButton = addRenderableWidget(new SuiteUi.Button(new SuiteUi.Rect(filterX + filterWidth + GAP, filterY, 66, 28),
                "Clear", false, () -> {
                    selected.clear(); malformed = false; error = ""; rebuildVisible(false);
                }));

        int listTop = filterY + 36, listBottom = box.bottom() - 64;
        viewport = new SuiteUi.Rect(box.x() + inset, listTop, innerWidth, Math.max(1, listBottom - listTop));
        columns = Math.max(1, Math.min(3, (viewport.w() - 7 + GAP) / 232));
        cellWidth = Math.max(1, (viewport.w() - 7 - (columns - 1) * GAP) / columns);
        grid = addRenderableWidget(new ItemGrid());
        int buttonWidth = Math.max(48, Math.min(140, (innerWidth - GAP) / 2));
        addRenderableWidget(new SuiteUi.Button(new SuiteUi.Rect(box.right() - inset - buttonWidth * 2 - GAP,
                box.bottom() - 36, buttonWidth, 24), "Cancel", false, this::onClose));
        addRenderableWidget(new SuiteUi.Button(new SuiteUi.Rect(box.right() - inset - buttonWidth,
                box.bottom() - 36, buttonWidth, 24), "Apply", true, this::apply));
        rebuildVisible(false);
        setInitialFocus(focusGrid ? grid : search);
        lastFrame = 0;
    }

    private String selectionLabel() { return selectedOnly ? "Selected only: On" : "Selected only: Off"; }

    private void rebuildVisible(boolean resetScroll) {
        String focusedId = cursor >= 0 && cursor < filtered.size() ? filtered.get(cursor).id() : null;
        String normalized = query.strip().toLowerCase(Locale.ROOT);
        String[] words = normalized.isEmpty() ? new String[0] : normalized.split("\\s+");
        filtered.clear();
        for (Entry entry : catalog) {
            if (selectedOnly && !selected.contains(entry.id())) continue;
            boolean matches = true;
            for (String word : words) if (!entry.searchText().contains(word)) { matches = false; break; }
            if (matches) filtered.add(entry);
        }
        if (resetScroll) { scroll.reset(); cursor = 0; }
        else if (focusedId != null) {
            for (int i = 0; i < filtered.size(); i++) if (filtered.get(i).id().equals(focusedId)) { cursor = i; break; }
        }
        cursor = Math.max(0, Math.min(cursor, filtered.size() - 1));
        if (viewport != null) scroll.clamp(maxScroll());
        if (clearButton != null) clearButton.active = !selected.isEmpty() || malformed;
    }

    private double contentHeight() { return Math.max(0, ((filtered.size() + columns - 1) / columns) * (ROW_HEIGHT + GAP) - GAP); }
    private double maxScroll() { return Math.max(0, contentHeight() - viewport.h()); }
    private SuiteUi.Rect cell(int index) {
        return new SuiteUi.Rect(viewport.x() + index % columns * (cellWidth + GAP),
                viewport.y() + index / columns * (ROW_HEIGHT + GAP) - (int)scroll.current, cellWidth, ROW_HEIGHT);
    }
    private int hit(double x, double y) {
        if (!viewport.contains(x, y) || x >= viewport.right() - 7) return -1;
        int column = (int)(x - viewport.x()) / (cellWidth + GAP);
        int row = (int)(y - viewport.y() + (int)scroll.current) / (ROW_HEIGHT + GAP);
        int index = row * columns + column;
        return column < columns && index >= 0 && index < filtered.size() && cell(index).contains(x, y) ? index : -1;
    }
    private void toggle(int index) {
        if (index < 0 || index >= filtered.size()) return;
        String id = filtered.get(index).id();
        if (!selected.remove(id)) selected.add(id);
        cursor = index;
        if (!malformed) error = "";
        rebuildVisible(false);
    }
    private void revealCursor() {
        double top = cursor / columns * (ROW_HEIGHT + GAP), bottom = top + ROW_HEIGHT;
        if (top < scroll.target) scroll.target = top;
        else if (bottom > scroll.target + viewport.h()) scroll.target = bottom - viewport.h();
        scroll.clamp(maxScroll());
        // Keyboard focus should be visible immediately, not wait for a long scroll animation.
        scroll.current = scroll.target;
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float partial) {
        long now = System.nanoTime();
        scroll.update(lastFrame == 0 ? 1.0 / 60 : Math.min(0.1, (now - lastFrame) / 1.0E9));
        lastFrame = now;
        try (SuiteUi.ThemeFrame theme = SuiteUi.beginTheme(g, box, mx, my, partial)) {
            theme.background();
            SuiteUi.text(g, SuiteUi.fit(setting.label(), box.w() - 24, 13), box.x() + 12, box.y() + 11, 13, SuiteUi.TEXT);
            if (box.h() >= 300) SuiteUi.text(g, SuiteUi.fit(font, "Choose items, then Apply. Search also accepts registry IDs.", box.w() - 24),
                    box.x() + 12, box.y() + 31, SuiteUi.MUTED);
            SuiteUi.rounded(g, searchBounds.x(), searchBounds.y(), searchBounds.w(), searchBounds.h(), SuiteUi.PANEL);
            String status = error.isEmpty() ? selected.size() + " selected · " + filtered.size() + " shown" : error;
            SuiteUi.text(g, SuiteUi.fit(font, status, box.w() - 24), box.x() + 12, box.bottom() - 53, error.isEmpty() ? SuiteUi.MUTED : SuiteUi.ERROR);
            theme.flush();
        super.extractRenderState(g, mx, my, partial);
            theme.foreground();
        }
    }

    private void apply() {
        if (malformed) { error = "Clear the invalid saved entries before applying a new selection."; return; }
        JsonArray next = new JsonArray();
        selected.stream().sorted().forEach(next::add);
        JsonElement before = setting.serialize().deepCopy();
        try {
            // A single source writer invocation commits the whole list, never individual toggles.
            SuiteUi.write(setting, next);
        } catch (RuntimeException problem) {
            try {
                if (!before.equals(setting.serialize())) setting.deserialize(before);
            } catch (RuntimeException rollback) { problem.addSuppressed(rollback); }
            error = problem.getMessage() == null ? "This selection is not valid." : problem.getMessage();
            return;
        }
        ModuleManager.saveNow();
        onClose();
    }

    @Override public boolean keyPressed(KeyEvent event) {
        if (event.hasControlDownWithQuirk() && event.shortcutKey() == 'f') {
            setFocused(search); search.setCursorPosition(search.getValue().length()); search.setHighlightPos(0); return true;
        }
        if (event.hasControlDownWithQuirk() && event.isConfirmation()) { apply(); return true; }
        if (search.isFocused() && event.isDown() && !filtered.isEmpty()) {
            setFocused(grid); revealCursor(); return true;
        }
        return super.keyPressed(event);
    }

    @Override public void onClose() {
        if (parent instanceof DonutSuiteConfigScreen config) config.refresh();
        Minecraft.getInstance().gui.setScreen(parent);
    }
    @Override public void removed() { SuiteUi.removed(); }
    @Override public boolean isPauseScreen() { return false; }

    private final class ItemGrid extends AbstractWidget {
        private boolean draggingScrollbar;
        private double dragOffset;
        ItemGrid() { super(viewport.x(), viewport.y(), viewport.w(), viewport.h(), Component.literal("Items")); }

        @Override protected void extractWidgetRenderState(GuiGraphicsExtractor g, int mx, int my, float partial) {
            int hovered = hit(mx, my);
            int firstRow = Math.max(0, (int)scroll.current / (ROW_HEIGHT + GAP));
            int lastRow = Math.min((filtered.size() + columns - 1) / columns,
                    ((int)scroll.current + viewport.h()) / (ROW_HEIGHT + GAP) + 1);
            g.enableScissor(viewport.x(), viewport.y(), viewport.right(), viewport.bottom());
            try {
                for (int i = firstRow * columns; i < Math.min(filtered.size(), lastRow * columns); i++) {
                    SuiteUi.Rect cell = cell(i);
                    boolean chosen = selected.contains(filtered.get(i).id());
                    int background = chosen ? SuiteUi.SELECTED : i == hovered ? SuiteUi.HOVER : SuiteUi.PANEL;
                    if (isFocused() && i == cursor) SuiteUi.bordered(g, cell, background, SuiteUi.ACCENT);
                    else SuiteUi.rounded(g, cell.x(), cell.y(), cell.w(), cell.h(), background);
                }
                // Native items have a separate renderer. Keep their models after every row background.
                SuiteUi.flush(g);
                g.nextStratum();
                for (int i = firstRow * columns; i < Math.min(filtered.size(), lastRow * columns); i++) {
                    Entry entry = filtered.get(i);
                    SuiteUi.Rect cell = cell(i);
                    if (!entry.stack().isEmpty()) g.item(entry.stack(), cell.x() + 8, cell.y() + 13);
                    else if (entry.unavailable()) SuiteUi.text(g, "?", cell.x() + 13, cell.y() + 17, SuiteUi.ERROR);
                    int textWidth = Math.max(0, cell.w() - 62);
                    SuiteUi.text(g, SuiteUi.fit(font, entry.name(), textWidth), cell.x() + 32, cell.y() + 10, entry.unavailable() ? SuiteUi.ERROR : SuiteUi.TEXT);
                    SuiteUi.text(g, SuiteUi.fit(font, entry.id(), textWidth), cell.x() + 32, cell.y() + 24, SuiteUi.MUTED);
                    int checkX = cell.right() - 22, checkY = cell.y() + 14;
                    SuiteUi.bordered(g, new SuiteUi.Rect(checkX, checkY, 13, 13), SuiteUi.PANEL, selected.contains(entry.id()) ? SuiteUi.ACCENT : SuiteUi.BORDER);
                    if (selected.contains(entry.id())) SuiteUi.rounded(g, checkX + 3, checkY + 3, 7, 7, 2, SuiteUi.ACCENT);
                }
                if (filtered.isEmpty()) SuiteUi.text(g, SuiteUi.fit(font,
                        selectedOnly ? "No selected items match this search." : "No items match this search.", viewport.w() - 16),
                        viewport.x() + 8, viewport.y() + 14, SuiteUi.MUTED);
            } finally { g.disableScissor(); }
            SuiteUi.scrollbar(g, viewport, scroll.current, contentHeight());
            if (hovered >= 0) {
                Entry entry = filtered.get(hovered);
                List<Component> lines = new ArrayList<>();
                lines.add(Component.literal(entry.name())); lines.add(Component.literal(entry.id()));
                if (entry.unavailable()) lines.add(Component.literal("Not in the current item registry. Kept from the saved selection."));
                g.setComponentTooltipForNextFrame(font, lines, mx, my);
            }
        }

        @Override public void onClick(MouseButtonEvent event, boolean twice) {
            if (event.x() >= viewport.right() - 7 && contentHeight() > viewport.h()) {
                double thumb = Math.min(viewport.h(), Math.max(16, viewport.h() * viewport.h() / contentHeight()));
                double thumbY = viewport.y() + (viewport.h() - thumb) * scroll.current / maxScroll();
                dragOffset = event.y() >= thumbY && event.y() < thumbY + thumb ? event.y() - thumbY : thumb / 2;
                draggingScrollbar = true; dragTo(event.y());
            } else toggle(hit(event.x(), event.y()));
        }
        private void dragTo(double y) {
            double thumb = Math.min(viewport.h(), Math.max(16, viewport.h() * viewport.h() / contentHeight()));
            scroll.target = (y - viewport.y() - dragOffset) / Math.max(1, viewport.h() - thumb) * maxScroll();
            scroll.clamp(maxScroll()); scroll.current = scroll.target;
        }
        @Override protected void onDrag(MouseButtonEvent event, double dx, double dy) { if (draggingScrollbar) dragTo(event.y()); }
        @Override public void onRelease(MouseButtonEvent event) { draggingScrollbar = false; }
        @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
            if (!viewport.contains(x, y)) return false;
            scroll.wheel(vertical, maxScroll()); return true;
        }
        @Override public boolean keyPressed(KeyEvent event) {
            if (!isFocused() || filtered.isEmpty()) return false;
            int next = cursor;
            switch (event.key()) {
                case InputConstants.KEY_LEFT -> next--;
                case InputConstants.KEY_RIGHT -> next++;
                case InputConstants.KEY_UP -> next -= columns;
                case InputConstants.KEY_DOWN -> next += columns;
                case InputConstants.KEY_HOME -> next = 0;
                case InputConstants.KEY_END -> next = filtered.size() - 1;
                case InputConstants.KEY_PAGEUP -> next -= Math.max(1, viewport.h() / (ROW_HEIGHT + GAP)) * columns;
                case InputConstants.KEY_PAGEDOWN -> next += Math.max(1, viewport.h() / (ROW_HEIGHT + GAP)) * columns;
                default -> {
                    if (event.isSelection()) { toggle(cursor); revealCursor(); return true; }
                    return false;
                }
            }
            cursor = Math.max(0, Math.min(next, filtered.size() - 1)); revealCursor(); return true;
        }
        @Override protected void updateWidgetNarration(NarrationElementOutput output) {
            if (filtered.isEmpty()) output.add(NarratedElementType.TITLE, "No matching items");
            else {
                Entry entry = filtered.get(cursor);
                output.add(NarratedElementType.TITLE, entry.name() + ", " + entry.id() + (selected.contains(entry.id()) ? ", selected" : ", not selected"));
                output.add(NarratedElementType.POSITION, "Item " + (cursor + 1) + " of " + filtered.size());
            }
            output.add(NarratedElementType.USAGE, "Arrow keys move. Space or Enter selects. Tab moves to the next control.");
        }
    }

    private record Entry(String id, String name, ItemStack stack, boolean unavailable) {
        String searchText() { return (name + " " + id + " " + id.replace('_', ' ')).toLowerCase(Locale.ROOT); }
    }
}
