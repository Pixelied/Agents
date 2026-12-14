package com.donutsuite.ui;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;

/** A source module can retain its schematic/voxel panel inside the unified GUI. */
public interface ModulePanel {
    void extract(GuiGraphicsExtractor graphics, int x, int y, int width, int height,
                 int mouseX, int mouseY, float delta);
    default boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) { return false; }
    default boolean mouseDragged(MouseButtonEvent event, double dx, double dy) { return false; }
    default boolean mouseReleased(MouseButtonEvent event) { return false; }
    default boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) { return false; }
}
