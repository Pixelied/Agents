package com.donutsuite.ui;

import com.donutsuite.core.ModuleManager;
import com.donutsuite.core.Setting;
import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** Independently authored presentation utilities for the public DonutSuite host. */
final class SuiteUi {
    static int BACKDROP = 0xB3090B12, SURFACE = 0xFF151820, PANEL = 0xFF1B1F29;
    static int HOVER = 0xFF252B38, SELECTED = 0xFF29384B, BORDER = 0xFF303744;
    static int TEXT = 0xFFE8EDF5, MUTED = 0xFF99A5B8, ACCENT = 0xFF80B5ED, GOOD = 0xFF8AC8AD, ERROR = 0xFFF0A5A9;
    static int PRIMARY = 0xFF3D5F86, PRIMARY_HOVER = 0xFF4D729D;
    static boolean modernToggles = true;
    private SuiteUi() { }

    record Rect(int x, int y, int w, int h) {
        int right() { return x + w; }
        int bottom() { return y + h; }
        boolean contains(double px, double py) { return px >= x && py >= y && px < right() && py < bottom(); }
    }
    static ThemeFrame beginTheme(GuiGraphicsExtractor g, Rect box, int mx, int my, float partial) {
        GuiTheme theme = ModuleManager.guiTheme();
        GuiTheme.Palette p = theme == null ? GuiTheme.Palette.DEFAULT : theme.palette();
        BACKDROP=p.backdrop();SURFACE=p.surface();PANEL=p.panel();HOVER=p.hover();SELECTED=p.selected();BORDER=p.border();
        TEXT=p.text();MUTED=p.muted();ACCENT=p.accent();GOOD=p.good();ERROR=p.error();PRIMARY=p.primary();PRIMARY_HOVER=p.primaryHover();modernToggles=p.modernToggles();
        GuiTheme.Frame frame=new GuiTheme.Frame(g.guiWidth(),g.guiHeight(),box.x,box.y,box.w,box.h,mx,my,partial);
        if(theme!=null)theme.begin(g,frame);
        return new ThemeFrame(theme,g,frame);
    }
    static final class ThemeFrame implements AutoCloseable {
        private final GuiTheme theme;private final GuiGraphicsExtractor graphics;private final GuiTheme.Frame frame;
        private ThemeFrame(GuiTheme theme,GuiGraphicsExtractor graphics,GuiTheme.Frame frame){this.theme=theme;this.graphics=graphics;this.frame=frame;}
        void background(){
            if(theme!=null&&theme.background(graphics,frame))return;
            graphics.fill(0,0,frame.screenWidth(),frame.screenHeight(),BACKDROP);
            rounded(graphics,frame.x(),frame.y()+4,frame.width(),frame.height(),0x45000000);
            rounded(graphics,frame.x(),frame.y(),frame.width(),frame.height(),SURFACE);
        }
        void foreground(){if(theme!=null)theme.foreground(graphics,frame);}
        @Override public void close(){if(theme!=null)theme.end();}
    }
    static void removed(){GuiTheme theme=ModuleManager.guiTheme();if(theme!=null)theme.removed();}
    static void rounded(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
        if (w <= 0 || h <= 0) return;
        int r = Math.min(5, Math.min(w, h) / 3);
        // Disjoint spans preserve the requested alpha. Overlapping fills multiply glass opacity.
        g.fill(x, y + r, x + w, y + h - r, color);
        for (int row = 0; row < r; row++) {
            double dy = r - row - 0.5;
            int inset = Math.max(0, (int)Math.ceil(r - Math.sqrt(r * r - dy * dy)));
            g.fill(x + inset, y + row, x + w - inset, y + row + 1, color);
            g.fill(x + inset, y + h - row - 1, x + w - inset, y + h - row, color);
        }
    }
    static void text(GuiGraphicsExtractor g, String text, int x, int y, int color) {
        g.text(Minecraft.getInstance().font, text, x, y, color, false);
    }
    static String fit(Font font, String text, int width) {
        if (width <= 0) return "";
        if (font.width(text) <= width) return text;
        return font.plainSubstrByWidth(text, Math.max(0, width - font.width("…"))) + "…";
    }
    static void label(GuiGraphicsExtractor g, String text, Rect rect, int color) {
        text(g, fit(Minecraft.getInstance().font, text, rect.w - 14), rect.x + 7, rect.y + (rect.h - 9) / 2, color);
    }
    static EditBox field(Font font, Rect r, String hint, String value) {
        EditBox box = new EditBox(font, r.x + 8, r.y + 8, Math.max(20, r.w - 16), Math.max(12, r.h - 8), Component.literal(hint));
        box.setBordered(false);
        box.setTextShadow(false);
        box.setTextColor(TEXT);
        box.setHint(Component.literal(hint));
        box.setMaxLength(32767);
        box.setValue(value);
        return box;
    }
    static void write(Setting<?> setting, JsonElement value) {
        setting.deserialize(value);
        ModuleManager.configChanged();
    }
    static void number(Setting<?> setting, double value) {
        if (!Double.isFinite(value)) throw new IllegalArgumentException("Enter a finite number.");
        double min = setting.minimum(), max = setting.maximum(), step = setting.increment();
        value = Math.max(min, Math.min(max, value));
        if (step > 0 && Double.isFinite(step)) value = min + Math.round((value - min) / step) * step;
        value = Math.max(min, Math.min(max, value));
        write(setting, new JsonPrimitive(value));
    }
    static String numberText(double n) {
        if (n == Math.rint(n) && Math.abs(n) < 1.0E15) return String.format(Locale.ROOT, "%.0f", n);
        return String.format(Locale.ROOT, "%.6g", n);
    }
    static String value(Setting<?> setting) {
        JsonElement value = setting.serialize();
        if (value == null || value.isJsonNull()) return "Empty";
        if (value.isJsonPrimitive()) {
            if (setting.editor() == Setting.Editor.NUMBER) return numberText(value.getAsDouble());
            return value.getAsString();
        }
        return value.isJsonArray() ? value.getAsJsonArray().size() + " entries" : value.getAsJsonObject().size() + " fields";
    }
    static int color(JsonElement value) {
        if (value.isJsonPrimitive() && value.getAsJsonPrimitive().isNumber()) return value.getAsInt();
        String hex = value.getAsString().strip().replace("#", "").replace("0x", "");
        if (hex.length() == 6) hex = "FF" + hex;
        if (!hex.matches("[0-9a-fA-F]{8}")) throw new IllegalArgumentException("Use #RRGGBB or #AARRGGBB.");
        return (int)Long.parseUnsignedLong(hex, 16);
    }
    static final class Scroll {
        double current, target;
        void reset() { current = target = 0; }
        void clamp(double max) { target = Math.max(0, Math.min(max, target)); current = Math.max(0, Math.min(max, current)); }
        void update(double seconds) { current += (target - current) * (1 - Math.exp(-seconds * 18)); }
        void wheel(double amount, double max) { target -= amount * 34; clamp(max); }
    }
    static void scrollbar(GuiGraphicsExtractor g, Rect view, double scroll, double content) {
        if (content <= view.h) return;
        int thumb = Math.max(16, (int)(view.h * view.h / content));
        int y = view.y + (int)((view.h - thumb) * scroll / Math.max(1, content - view.h));
        rounded(g, view.right() - 3, y, 3, thumb, 0x88667489);
    }
    static final class Button extends AbstractWidget {
        private final Runnable action;
        private final boolean primary;
        Button(Rect rect, String title, boolean primary, Runnable action) {
            super(rect.x, rect.y, rect.w, rect.h, Component.literal(title)); this.action = action; this.primary = primary;
        }
        @Override protected void extractWidgetRenderState(GuiGraphicsExtractor g, int mx, int my, float dt) {
            int background = primary ? (isHoveredOrFocused() ? PRIMARY_HOVER : PRIMARY) : (isHoveredOrFocused() ? HOVER : PANEL);
            rounded(g, getX(), getY(), getWidth(), getHeight(), active ? background : SURFACE);
            if (isFocused()) g.outline(getX(), getY(), getWidth(), getHeight(), ACCENT);
            String title = fit(Minecraft.getInstance().font, getMessage().getString(), getWidth() - 12);
            text(g, title, getX() + (getWidth() - Minecraft.getInstance().font.width(title)) / 2, getY() + (getHeight() - 9) / 2, active ? TEXT : MUTED);
        }
        @Override public void onClick(MouseButtonEvent event, boolean twice) { if (active) action.run(); }
        @Override public boolean keyPressed(KeyEvent event) {
            if (active && isFocused() && (event.key() == InputConstants.KEY_RETURN || event.key() == InputConstants.KEY_SPACE)) {
                action.run(); return true;
            }
            return super.keyPressed(event);
        }
        @Override protected void updateWidgetNarration(NarrationElementOutput output) { defaultButtonNarrationText(output); }
    }
}
