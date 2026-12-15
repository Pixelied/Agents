package com.donutsuite.ui;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.Minecraft;

/** Optional presentation bridge. The public host contains no source-client shader or theme code. */
public interface GuiTheme {
    record Palette(int backdrop, int surface, int panel, int hover, int selected, int border,
                   int text, int muted, int accent, int good, int error, int primary, int primaryHover,
                   boolean modernToggles) {
        public static final Palette DEFAULT = new Palette(0xA3131014, 0xFF211C20, 0xFF292328,
                0xFF352C32, 0xFF493039, 0xFF44373E, 0xFFF7EDE5, 0xFFB3A1A7, 0xFFF29BAB,
                0xFF9DCCB1, 0xFFEF9295, 0xFFB85D77, 0xFFCE758E, true);
    }
    record Frame(int screenWidth, int screenHeight, int x, int y, int width, int height,
                 int mouseX, int mouseY, float partialTick) { }

    Palette palette();
    /** Opens the provider's deferred extraction scope. Balanced by end even when content fails. */
    default void begin(GuiGraphicsExtractor graphics, Frame frame) { }
    /** True means the provider drew the complete screen backdrop and main window surface. */
    default boolean background(GuiGraphicsExtractor graphics, Frame frame) { return false; }
    default void foreground(GuiGraphicsExtractor graphics, Frame frame) { }
    /** Top-left text coordinates and size in Minecraft GUI units. */
    default void text(GuiGraphicsExtractor graphics, String text, float x, float y, float size, int argb) {
        var pose = graphics.pose(); pose.pushMatrix();
        try { pose.translate(x, y); pose.scale(size / 9.0F); graphics.text(Minecraft.getInstance().font, text, 0, 0, argb, false); }
        finally { pose.popMatrix(); }
    }
    default float textWidth(String text, float size) { return Minecraft.getInstance().font.width(text) * size / 9.0F; }
    default float lineHeight(float size) { return size; }
    default void rounded(GuiGraphicsExtractor graphics, float x, float y, float width, float height, float radius, int argb) {
        int left = Math.round(x), top = Math.round(y), w = Math.round(width), h = Math.round(height);
        if (w <= 0 || h <= 0) return;
        int r = Math.max(0, Math.min(Math.round(radius), Math.min(w, h) / 2));
        graphics.fill(left, top + r, left + w, top + h - r, argb);
        for (int row = 0; row < r; row++) {
            double dy = r - row - 0.5;
            int inset = Math.max(0, (int)Math.ceil(r - Math.sqrt(r * r - dy * dy)));
            graphics.fill(left + inset, top + row, left + w - inset, top + row + 1, argb);
            graphics.fill(left + inset, top + h - row - 1, left + w - inset, top + h - row, argb);
        }
    }
    /** Flush custom drawing before native widgets, item models, or a source panel. */
    default void flush(GuiGraphicsExtractor graphics) { }
    default void end() { }
    /** A host screen was removed; providers may release screen-specific resources. */
    default void removed() { }
}
