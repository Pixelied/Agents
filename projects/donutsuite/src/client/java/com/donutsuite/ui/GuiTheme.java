package com.donutsuite.ui;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Optional presentation bridge. The public host contains no source-client shader or theme code. */
public interface GuiTheme {
    record Palette(int backdrop, int surface, int panel, int hover, int selected, int border,
                   int text, int muted, int accent, int good, int error, int primary, int primaryHover,
                   boolean modernToggles) {
        public static final Palette DEFAULT = new Palette(0xB3090B12, 0xFF151820, 0xFF1B1F29,
                0xFF252B38, 0xFF29384B, 0xFF303744, 0xFFE8EDF5, 0xFF99A5B8, 0xFF80B5ED,
                0xFF8AC8AD, 0xFFF0A5A9, 0xFF3D5F86, 0xFF4D729D, true);
    }
    record Frame(int screenWidth, int screenHeight, int x, int y, int width, int height,
                 int mouseX, int mouseY, float partialTick) { }

    Palette palette();
    /** Opens the provider's deferred extraction scope. Balanced by end even when content fails. */
    default void begin(GuiGraphicsExtractor graphics, Frame frame) { }
    /** True means the provider drew the complete screen backdrop and main window surface. */
    default boolean background(GuiGraphicsExtractor graphics, Frame frame) { return false; }
    default void foreground(GuiGraphicsExtractor graphics, Frame frame) { }
    default void end() { }
    /** A host screen was removed; providers may release screen-specific resources. */
    default void removed() { }
}
