package com.donutsuite.ui;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

/**
 * Compact antialiased vector icons generated from one coherent 24-unit grid.
 * The atlas is an independently authored DonutSuite asset.
 */
final class SuiteIcons {
    enum Glyph {
        DONUT, GRID, RADAR, EYE, COINS, PICKAXE, ROBOT, WRENCH,
        STAR, STAR_FILLED, SEARCH, SLIDERS, X, CHEVRON_DOWN, CHEVRON_RIGHT, CHEVRON_UP,
        ARROW_LEFT, KEYBOARD, LAYERS, BOLT, CHECK, ALERT, PAUSE, ACTIVITY
    }
    enum Tone { MUTED, ACCENT, TEXT, SUBTLE }
    private static final Identifier ATLAS = Identifier.fromNamespaceAndPath("donutsuite", "textures/gui/suite_icons.png");
    private static final int CELL = 48, SYMBOL = 36, COLS = 8, ROWS = 3;
    private static final int ATLAS_WIDTH = CELL * COLS, ATLAS_HEIGHT = CELL * ROWS * Tone.values().length;
    private SuiteIcons() { }
    static void draw(GuiGraphicsExtractor g, Glyph glyph, int x, int y, int size, Tone tone) {
        if (glyph == null || size <= 0) return;
        int index = glyph.ordinal();
        int u = (index % COLS) * CELL + (CELL - SYMBOL) / 2;
        int v = (tone.ordinal() * ROWS + index / COLS) * CELL + (CELL - SYMBOL) / 2;
        // Original Corz theme defers rounded/text draws; flush before native textured icons.
        SuiteUi.flush(g);
        g.blit(RenderPipelines.GUI_TEXTURED, ATLAS, x, y, u, v,
                size, size, SYMBOL, SYMBOL, ATLAS_WIDTH, ATLAS_HEIGHT);
    }
}
