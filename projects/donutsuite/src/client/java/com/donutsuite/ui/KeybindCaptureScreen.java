package com.donutsuite.ui;

import com.donutsuite.core.InputBindings;
import com.donutsuite.core.ModuleManager;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.function.IntConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

final class KeybindCaptureScreen extends Screen implements ThemedScreen {
    private final Screen parent;
    private final String label;
    private final int previous;
    private final IntConsumer write;
    private SuiteUi.Rect box;
    KeybindCaptureScreen(Screen parent, String label, int previous, IntConsumer write) {
        super(Component.literal("Set keybind")); this.parent = parent; this.label = label; this.previous = previous; this.write = write;
    }
    @Override protected void init() {
        int w = Math.min(430, width - 32), h = Math.min(186, height - 24);
        box = new SuiteUi.Rect((width - w) / 2, (height - h) / 2, w, h);
        addRenderableWidget(new SuiteUi.Button(new SuiteUi.Rect(box.x() + 16, box.bottom() - 40, (w - 40) / 2, 24), "Unbind", false, () -> apply(-1)));
        addRenderableWidget(new SuiteUi.Button(new SuiteUi.Rect(box.x() + w / 2 + 4, box.bottom() - 40, (w - 40) / 2, 24), "Cancel", false, this::onClose));
    }
    @Override public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float dt) {
        try (SuiteUi.ThemeFrame theme = SuiteUi.beginTheme(g, box, mx, my, dt)) {
        theme.background();
        SuiteUi.text(g, "Set a shortcut", box.x() + 16, box.y() + 14, 14, SuiteUi.TEXT);
        SuiteUi.text(g, SuiteUi.fit(font, label, box.w() - 32), box.x() + 16, box.y() + 43, SuiteUi.TEXT);
        SuiteUi.text(g, "Press a key or mouse button. Current: " + InputBindings.label(previous), box.x() + 16, box.y() + 66, SuiteUi.MUTED);
        SuiteUi.text(g, "Escape cancels. Backspace clears.", box.x() + 16, box.y() + 88, SuiteUi.MUTED);
        theme.flush();
        super.extractRenderState(g, mx, my, dt);
        theme.foreground();
        }
    }
    private void apply(int bind) { write.accept(bind); ModuleManager.saveNow(); onClose(); }
    @Override public boolean keyPressed(KeyEvent event) {
        if (event.key() == InputConstants.KEY_ESCAPE) { onClose(); return true; }
        if (event.key() == InputConstants.KEY_BACKSPACE || event.key() == InputConstants.KEY_DELETE) { apply(-1); return true; }
        if (event.key() >= 0) { apply(event.key()); return true; }
        return false;
    }
    @Override public boolean mouseClicked(MouseButtonEvent event, boolean twice) {
        if (super.mouseClicked(event, twice)) return true;
        if (event.button() >= 1 && event.button() <= 8) { apply(InputBindings.mouse(event.button())); return true; }
        return false;
    }
    @Override public void removed() { SuiteUi.removed(); super.removed(); }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void onClose() { Minecraft.getInstance().gui.setScreen(parent); }
}
