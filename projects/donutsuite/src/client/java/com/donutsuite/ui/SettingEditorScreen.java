package com.donutsuite.ui;

import com.donutsuite.core.ModuleManager;
import com.donutsuite.core.Setting;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** Typed editors keep every host or source setting accessible, including structured values. */
final class SettingEditorScreen extends Screen implements ThemedScreen {
    private final Screen parent;
    private final Setting<?> setting;
    private final JsonElement original;
    private final boolean listMode;
    private final boolean rangeMode;
    private String error = "";
    private final String originalDraft;
    private String draft;
    private EditBox input, upperInput;
    private String lowerDraft, upperDraft;
    private MultiLineEditBox multiline;
    private SuiteUi.Rect box, field, choices, slider, upperSlider;
    private final List<ChoiceHit> choiceHits = new ArrayList<>();
    private final List<SuiteUi.Rect> colorBars = new ArrayList<>();
    private final SuiteUi.Scroll scroll = new SuiteUi.Scroll();
    private int drag = -1, previewColor = 0xFFFFFFFF;
    private long lastFrame;
    private int choiceCount;

    SettingEditorScreen(Screen parent, Setting<?> setting) {
        super(Component.literal(setting.label())); this.parent = parent; this.setting = setting;
        original = setting.serialize().deepCopy();
        listMode = original.isJsonArray() && original.getAsJsonArray().asList().stream().allMatch(v -> v.isJsonPrimitive() && v.getAsJsonPrimitive().isString());
        rangeMode = original.isJsonObject() && original.getAsJsonObject().size() == 2
                && numeric(original.getAsJsonObject().get("min")) && numeric(original.getAsJsonObject().get("max"));
        if (rangeMode) {
            lowerDraft = original.getAsJsonObject().get("min").getAsString();
            upperDraft = original.getAsJsonObject().get("max").getAsString();
        }
        if (setting.editor() == Setting.Editor.COLOR) {
            try { previewColor = SuiteUi.color(original); } catch (RuntimeException ignored) { }
            draft = String.format(Locale.ROOT, "#%08X", previewColor);
        } else if (listMode) {
            draft = String.join("\n", original.getAsJsonArray().asList().stream().map(JsonElement::getAsString).toList());
        } else if (setting.editor() == Setting.Editor.JSON || !original.isJsonPrimitive()) {
            draft = new GsonBuilder().setPrettyPrinting().create().toJson(original);
        } else draft = original.getAsString();
        originalDraft = draft;
    }

    @Override protected void init() {
        if (rangeMode && input != null && upperInput != null) { lowerDraft = input.getValue(); upperDraft = upperInput.getValue(); }
        if (multiline != null) draft = multiline.getValue();
        else if (input != null) draft = input.getValue();
        clearWidgets();
        input = null; upperInput = null; multiline = null; choices = null; slider = null; upperSlider = null; drag = -1;
        int w = Math.min(680, width - 32), h = Math.min(520, height - 32);
        box = new SuiteUi.Rect((width - w) / 2, (height - h) / 2, w, h);
        int buttonWidth = Math.max(60, (w - 44) / 3);
        addRenderableWidget(new SuiteUi.Button(new SuiteUi.Rect(box.x() + 16, box.bottom() - 40, buttonWidth, 24), "Cancel", false, this::onClose));
        addRenderableWidget(new SuiteUi.Button(new SuiteUi.Rect(box.x() + 22 + buttonWidth, box.bottom() - 40, buttonWidth, 24), "Restore value", false, () -> {
            if (rangeMode) {
                input.setValue(original.getAsJsonObject().get("min").getAsString());
                upperInput.setValue(original.getAsJsonObject().get("max").getAsString());
            } else if (input != null) input.setValue(setting.editor() == Setting.Editor.CHOICE ? "" : originalDraft);
            if (multiline != null) multiline.setValue(originalDraft);
            error = "";
        }));
        addRenderableWidget(new SuiteUi.Button(new SuiteUi.Rect(box.right() - 16 - buttonWidth, box.bottom() - 40, buttonWidth, 24), "Apply", true, this::apply));
        field = new SuiteUi.Rect(box.x() + 16, box.y() + 62, w - 32, 30);
        if (setting.editor() == Setting.Editor.CHOICE) {
            input = addRenderableWidget(SuiteUi.field(font, field, "Find an option…", draft.equals(originalDraft) ? "" : draft));
            input.setResponder(value -> scroll.reset());
            choices = new SuiteUi.Rect(field.x(), field.bottom() + 10, field.w(), Math.max(35, box.bottom() - 82 - field.bottom()));
        } else if (rangeMode) {
            int half = (field.w() - 12) / 2;
            input = addRenderableWidget(SuiteUi.field(font, new SuiteUi.Rect(field.x(), field.y() + 12, half, 30), "Minimum", lowerDraft));
            upperInput = addRenderableWidget(SuiteUi.field(font, new SuiteUi.Rect(field.x() + half + 12, field.y() + 12, half, 30), "Maximum", upperDraft));
            if (h >= 310) {
                slider = new SuiteUi.Rect(field.x() + 4, field.y() + 76, field.w() - 8, 12);
                upperSlider = new SuiteUi.Rect(field.x() + 4, field.y() + 119, field.w() - 8, 12);
            }
        } else if (setting.editor() == Setting.Editor.JSON || listMode || !original.isJsonPrimitive()) {
            field = new SuiteUi.Rect(box.x() + 16, box.y() + 76, w - 32, Math.max(40, h - 150));
            multiline = addRenderableWidget(MultiLineEditBox.builder().setX(field.x() + 6).setY(field.y() + 6)
                    .setTextColor(SuiteUi.TEXT).setTextShadow(false).setShowBackground(false).setShowDecorations(false)
                    .build(font, field.w() - 12, field.h() - 12, Component.literal(setting.label())));
            multiline.setCharacterLimit(1_000_000);
            multiline.setValue(draft);
            setInitialFocus(multiline);
        } else {
            input = addRenderableWidget(SuiteUi.field(font, field, "Value", draft));
            if (setting.editor() == Setting.Editor.NUMBER) slider = new SuiteUi.Rect(field.x() + 4, field.bottom() + 24, field.w() - 8, 14);
            if (setting.editor() == Setting.Editor.COLOR) input.setResponder(value -> { try { previewColor = SuiteUi.color(new JsonPrimitive(value)); } catch (RuntimeException ignored) { } });
        }
        if (input != null) setInitialFocus(input);
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float partial) {
        long now = System.nanoTime(); scroll.update(lastFrame == 0 ? 1.0 / 60 : Math.min(0.1, (now - lastFrame) / 1.0E9)); lastFrame = now;
        try (SuiteUi.ThemeFrame theme = SuiteUi.beginTheme(g, box, mx, my, partial)) {
        theme.background();
        SuiteUi.text(g, SuiteUi.fit(setting.label(), box.w() - 32, 13), box.x() + 16, box.y() + 13, 13, SuiteUi.TEXT);
        String hint = rangeMode ? "Set both limits. The original setting validates and bounds the range."
                : listMode ? "One entry per line. Empty lines are ignored."
                : setting.editor() == Setting.Editor.JSON ? "Structured setting · edit valid JSON; its original validation still applies."
                : setting.description().isBlank() ? setting.editor().name().toLowerCase(Locale.ROOT) + " setting" : setting.description();
        SuiteUi.text(g, SuiteUi.fit(font, hint, box.w() - 32), box.x() + 16, box.y() + 36, SuiteUi.MUTED);
        if (rangeMode) drawRange(g);
        else SuiteUi.rounded(g, field.x(), field.y(), field.w(), field.h(), SuiteUi.PANEL);
        if (setting.editor() == Setting.Editor.CHOICE) drawChoices(g, mx, my);
        if (setting.editor() == Setting.Editor.NUMBER && slider != null) drawNumber(g);
        if (setting.editor() == Setting.Editor.COLOR) drawColors(g);
        if (multiline != null && listMode) {
            long count = multiline.getValue().lines().filter(line -> !line.isBlank()).count();
            SuiteUi.text(g, count + " entries", field.x(), field.y() - 14, SuiteUi.ACCENT);
        }
        if (!error.isEmpty()) SuiteUi.text(g, SuiteUi.fit(font, error, box.w() - 32), box.x() + 16, box.bottom() - 58, SuiteUi.ERROR);
        theme.flush();
        super.extractRenderState(g, mx, my, partial);
        theme.foreground();
        }
    }

    private void drawChoices(GuiGraphicsExtractor g, int mx, int my) {
        choiceHits.clear();
        List<String> values = setting.options().stream().filter(v -> v.toLowerCase(Locale.ROOT).contains(input.getValue().toLowerCase(Locale.ROOT))).toList();
        choiceCount = values.size(); scroll.clamp(Math.max(0, values.size() * 30 - choices.h()));
        g.enableScissor(choices.x(), choices.y(), choices.right(), choices.bottom());
        for (int i = 0; i < values.size(); i++) {
            String value = values.get(i);
            SuiteUi.Rect row = new SuiteUi.Rect(choices.x(), choices.y() + i * 30 - (int)scroll.current, choices.w() - 7, 26);
            if (row.bottom() <= choices.y() || row.y() >= choices.bottom()) continue;
            boolean selected = setting.serialize().getAsString().equals(value);
            SuiteUi.rounded(g, row.x(), row.y(), row.w(), row.h(), selected ? SuiteUi.SELECTED : row.contains(mx, my) ? SuiteUi.HOVER : SuiteUi.PANEL);
            SuiteUi.label(g, (selected ? "› " : "") + value, row, selected ? SuiteUi.ACCENT : SuiteUi.TEXT);
            choiceHits.add(new ChoiceHit(row, value));
        }
        g.disableScissor();
        SuiteUi.scrollbar(g, choices, scroll.current, values.size() * 30);
    }

    private void drawNumber(GuiGraphicsExtractor g) {
        double value = original.getAsDouble();
        try { value = Double.parseDouble(input.getValue()); } catch (NumberFormatException ignored) { }
        double f = (value - setting.minimum()) / Math.max(1.0E-12, setting.maximum() - setting.minimum());
        f = Math.max(0, Math.min(1, f));
        SuiteUi.rounded(g, slider.x(), slider.y(), slider.w(), slider.h(), SuiteUi.PANEL);
        SuiteUi.rounded(g, slider.x(), slider.y(), (int)(slider.w() * f), slider.h(), SuiteUi.ACCENT);
        SuiteUi.text(g, SuiteUi.numberText(setting.minimum()), slider.x(), slider.bottom() + 8, SuiteUi.MUTED);
        String max = SuiteUi.numberText(setting.maximum());
        SuiteUi.text(g, max, slider.right() - SuiteUi.width(max, SuiteUi.BODY), slider.bottom() + 8, SuiteUi.BODY, SuiteUi.MUTED);
        SuiteUi.text(g, "Step " + SuiteUi.numberText(setting.increment()), slider.x(), slider.bottom() + 26, SuiteUi.MUTED);
    }

    private void drawRange(GuiGraphicsExtractor g) {
        int half = (field.w() - 12) / 2;
        SuiteUi.text(g, "Minimum", field.x(), field.y() - 2, SuiteUi.MUTED);
        SuiteUi.text(g, "Maximum", field.x() + half + 12, field.y() - 2, SuiteUi.MUTED);
        SuiteUi.rounded(g, field.x(), field.y() + 12, half, 30, SuiteUi.PANEL);
        SuiteUi.rounded(g, field.x() + half + 12, field.y() + 12, half, 30, SuiteUi.PANEL);
        if (slider == null) return;
        SuiteUi.Rect[] tracks = {slider, upperSlider};
        EditBox[] fields = {input, upperInput};
        for (int i = 0; i < tracks.length; i++) {
            SuiteUi.Rect track = tracks[i];
            double value = i == 0 ? setting.minimum() : setting.maximum();
            try { value = Double.parseDouble(fields[i].getValue()); } catch (NumberFormatException ignored) { }
            double fraction = Math.max(0, Math.min(1, (value - setting.minimum()) / Math.max(1.0E-12, setting.maximum() - setting.minimum())));
            SuiteUi.text(g, (i == 0 ? "Minimum: " : "Maximum: ") + SuiteUi.numberText(value), track.x(), track.y() - 14, SuiteUi.MUTED);
            SuiteUi.rounded(g, track.x(), track.y(), track.w(), track.h(), SuiteUi.PANEL);
            SuiteUi.rounded(g, track.x(), track.y(), (int)(track.w() * fraction), track.h(), SuiteUi.ACCENT);
        }
        SuiteUi.text(g, SuiteUi.numberText(setting.minimum()) + " – " + SuiteUi.numberText(setting.maximum())
                + "  ·  step " + SuiteUi.numberText(setting.increment()), field.x(), upperSlider.bottom() + 10, SuiteUi.MUTED);
    }

    private void drawColors(GuiGraphicsExtractor g) {
        colorBars.clear();
        SuiteUi.flush(g);
        int previewX = box.right() - 66, previewY = field.bottom() + 12;
        for (int y = 0; y < 6; y++) for (int x = 0; x < 6; x++) g.fill(previewX + x * 7, previewY + y * 7, previewX + x * 7 + 7, previewY + y * 7 + 7, (x + y) % 2 == 0 ? 0xFFDDDDDD : 0xFF777777);
        g.fill(previewX, previewY, previewX + 42, previewY + 42, previewColor);
        if (box.h() < 300) {
            SuiteUi.text(g, "#AARRGGBB", field.x(), previewY + 3, SuiteUi.MUTED);
            SuiteUi.text(g, "AA sets opacity (00–FF).", field.x(), previewY + 18, SuiteUi.MUTED);
            return;
        }
        String[] channels = {"Alpha", "Red", "Green", "Blue"};
        for (int i = 0; i < 4; i++) {
            int y = field.bottom() + 14 + i * 32;
            int value = (previewColor >>> (24 - i * 8)) & 255;
            SuiteUi.text(g, channels[i], field.x(), y + 3, SuiteUi.MUTED);
            SuiteUi.Rect track = new SuiteUi.Rect(field.x() + 42, y, Math.max(40, field.w() - 118), 14);
            colorBars.add(track);
            for (int step = 0; step < 16; step++) {
                int v = step * 17;
                int c = i == 0 ? 0xFF000000 | v << 16 | v << 8 | v : 0xFF202020 | v << (24 - i * 8);
                g.fill(track.x() + step * track.w() / 16, track.y(), track.x() + (step + 1) * track.w() / 16, track.bottom(), c);
            }
            int cursor = track.x() + (int)(value / 255.0 * (track.w() - 1));
            g.fill(cursor, track.y() - 2, cursor + 2, track.bottom() + 2, SuiteUi.TEXT);
            SuiteUi.text(g, Integer.toString(value), track.right() + 6, y + 3, SuiteUi.TEXT);
        }
    }

    private void apply() {
        try {
            if (rangeMode) {
                double min = Double.parseDouble(input.getValue().strip()), max = Double.parseDouble(upperInput.getValue().strip());
                if (!Double.isFinite(min) || !Double.isFinite(max)) throw new IllegalArgumentException("Enter finite range limits.");
                JsonObject value = new JsonObject(); value.addProperty("min", min); value.addProperty("max", max);
                SuiteUi.write(setting, value); ModuleManager.saveNow(); onClose(); return;
            }
            JsonElement value;
            String entered = multiline != null ? multiline.getValue() : input != null ? input.getValue() : draft;
            switch (setting.editor()) {
                case CHOICE -> { onClose(); return; }
                case NUMBER -> { SuiteUi.number(setting, Double.parseDouble(entered.strip())); ModuleManager.saveNow(); onClose(); return; }
                case COLOR -> {
                    int color = SuiteUi.color(new JsonPrimitive(entered));
                    value = original.isJsonPrimitive() && original.getAsJsonPrimitive().isNumber() ? new JsonPrimitive(color) : new JsonPrimitive(String.format(Locale.ROOT, "#%08X", color));
                }
                default -> {
                    if (listMode) {
                        JsonArray array = new JsonArray();
                        entered.lines().map(String::strip).filter(line -> !line.isEmpty()).forEach(array::add); value = array;
                    } else if (setting.editor() == Setting.Editor.JSON || !original.isJsonPrimitive()) value = JsonParser.parseString(entered);
                    else value = new JsonPrimitive(entered);
                }
            }
            SuiteUi.write(setting, value); ModuleManager.saveNow(); onClose();
        } catch (RuntimeException problem) { error = problem.getMessage() == null ? "This value is not valid." : problem.getMessage(); }
    }

    private void dragValue(double mouseX) {
        if ((drag == 4 || drag == 5 || drag == 6) && slider != null) {
            SuiteUi.Rect track = drag == 6 ? upperSlider : slider;
            double fraction = Math.max(0, Math.min(1, (mouseX - track.x()) / track.w()));
            double v = setting.minimum() + fraction * (setting.maximum() - setting.minimum());
            if (setting.increment() > 0) v = setting.minimum() + Math.round((v - setting.minimum()) / setting.increment()) * setting.increment();
            (drag == 6 ? upperInput : input).setValue(SuiteUi.numberText(v));
        } else if (drag >= 0 && drag < colorBars.size()) {
            SuiteUi.Rect track = colorBars.get(drag);
            int value = (int)Math.round(Math.max(0, Math.min(1, (mouseX - track.x()) / track.w())) * 255);
            int shift = 24 - drag * 8;
            previewColor = (previewColor & ~(255 << shift)) | value << shift;
            input.setValue(String.format(Locale.ROOT, "#%08X", previewColor));
        }
    }
    @Override public boolean mouseClicked(MouseButtonEvent event, boolean twice) {
        if (super.mouseClicked(event, twice)) return true;
        if (event.button() != 1) return false;
        if (choices != null && choices.contains(event.x(), event.y())) for (ChoiceHit hit : choiceHits) if (hit.rect.contains(event.x(), event.y())) {
            try { SuiteUi.write(setting, new JsonPrimitive(hit.value)); ModuleManager.saveNow(); onClose(); }
            catch (RuntimeException problem) { error = problem.getMessage(); }
            return true;
        }
        if (slider != null && slider.contains(event.x(), event.y())) { drag = rangeMode ? 5 : 4; dragValue(event.x()); return true; }
        if (upperSlider != null && upperSlider.contains(event.x(), event.y())) { drag = 6; dragValue(event.x()); return true; }
        for (int i = 0; i < colorBars.size(); i++) if (colorBars.get(i).contains(event.x(), event.y())) { drag = i; dragValue(event.x()); return true; }
        return false;
    }
    @Override public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) { if (drag >= 0) { dragValue(event.x()); return true; } return super.mouseDragged(event, dx, dy); }
    @Override public boolean mouseReleased(MouseButtonEvent event) { if (drag >= 0) { drag = -1; return true; } return super.mouseReleased(event); }
    @Override public boolean mouseScrolled(double x, double y, double h, double v) {
        if (choices != null && choices.contains(x, y)) { scroll.wheel(v, Math.max(0, choiceCount * 30 - choices.h())); return true; }
        return super.mouseScrolled(x, y, h, v);
    }
    @Override public boolean keyPressed(KeyEvent event) {
        if ((event.modifiers() & InputConstants.MOD_CONTROL) != 0 && event.key() == InputConstants.KEY_RETURN) { apply(); return true; }
        return super.keyPressed(event);
    }
    @Override public void removed() { SuiteUi.removed(); super.removed(); }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void onClose() {
        if (parent instanceof DonutSuiteConfigScreen suite) suite.refresh();
        Minecraft.getInstance().gui.setScreen(parent);
    }
    private record ChoiceHit(SuiteUi.Rect rect, String value) { }
    private static boolean numeric(JsonElement value) { return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isNumber(); }
}
