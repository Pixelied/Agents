package com.donutsuite.ui;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

/**
 * Compact, antialiased line icons. All glyphs share a 24-unit vector grid,
 * equal stroke weight, and one texture atlas (see host/tools/build_icons.py).
 * Their names and ordering are deliberately stable across resource reloads.
 */
final class SuiteIcons {
    enum Glyph {
        DONUT, GRID, RADAR, EYE, COINS, PICKAXE, ROBOT, WRENCH,
        STAR, STAR_FILLED, SEARCH, SLIDERS, X, CHEVRON_DOWN, CHEVRON_RIGHT, CHEVRON_UP,
        ARROW_LEFT, KEYBOARD, LAYERS, BOLT, CHECK, ALERT, PAUSE, ACTIVITY
    }
    enum Tone { MUTED, ACCENT, TEXT, SUBTLE }

    private static final Identifier ATLAS = Identifier.fromNamespaceAndPath("donutsuite", "textures/gui/suite_icons.png");
    private static final int CELL = 48, SYMBOL = 36, COLS = 8;
    private static final int ROWS = 3, ATLAS_WIDTH = CELL * COLS, ATLAS_HEIGHT = CELL * ROWS * Tone.values().length;

    private static final ThreadLocal<Frame> CURRENT = new ThreadLocal<>();
    private SuiteIcons() { }

    /** Queue a single native atlas layer instead of allocating a full-screen source
     * compositor target per glyph. The clip for each icon is captured at submission. */
    static Frame begin(GuiGraphicsExtractor graphics) {
        if (CURRENT.get() != null) throw new IllegalStateException("Overlapping icon extraction");
        Frame frame = new Frame(graphics);
        CURRENT.set(frame);
        return frame;
    }
    static void clip(SuiteUi.Rect clip) {
        Frame frame = CURRENT.get();
        if (frame != null) frame.clip = clip;
    }
    private record Draw(Glyph glyph, int x, int y, int size, Tone tone, SuiteUi.Rect clip) {}
    static final class Frame implements AutoCloseable {
        private final GuiGraphicsExtractor graphics;
        private final java.util.ArrayList<Draw> draws = new java.util.ArrayList<>();
        private SuiteUi.Rect clip;
        private Frame(GuiGraphicsExtractor graphics) { this.graphics = graphics; }
        void flush() {
            SuiteUi.Rect active = null;
            try {
                for (Draw draw : draws) {
                    if (!java.util.Objects.equals(active, draw.clip())) {
                        if (active != null) graphics.disableScissor();
                        active = draw.clip();
                        if (active != null) graphics.enableScissor(active.x(), active.y(), active.right(), active.bottom());
                    }
                    blit(graphics, draw.glyph(), draw.x(), draw.y(), draw.size(), draw.tone());
                }
            } finally {
                if (active != null) graphics.disableScissor();
                draws.clear();
            }
        }
        @Override public void close() { draws.clear(); CURRENT.remove(); }
    }
    static void draw(GuiGraphicsExtractor graphics, Glyph glyph, int x, int y, int size, Tone tone) {
        if (glyph == null || size <= 0) return;
        Frame frame = CURRENT.get();
        if (frame != null && frame.graphics == graphics) {
            frame.draws.add(new Draw(glyph,x,y,size,tone,frame.clip));
            return;
        }
        SuiteUi.flush(graphics);
        blit(graphics,glyph,x,y,size,tone);
    }
    private static void blit(GuiGraphicsExtractor graphics, Glyph glyph, int x, int y, int size, Tone tone) {
        int ordinal = glyph.ordinal();
        int u = (ordinal % COLS) * CELL + (CELL - SYMBOL) / 2;
        int v = (tone.ordinal() * ROWS + ordinal / COLS) * CELL + (CELL - SYMBOL) / 2;
        graphics.blit(RenderPipelines.GUI_TEXTURED, ATLAS, x, y, u, v,
                size, size, SYMBOL, SYMBOL, ATLAS_WIDTH, ATLAS_HEIGHT);
    }
}
