package com.donutsuite.ui;

import com.donutsuite.core.Module;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** Keeps full source panels usable when a window cannot fit three columns. */
final class ModulePanelScreen extends Screen implements ThemedScreen {
    private final Screen parent;
    private final Module module;
    private SuiteUi.Rect panel;
    ModulePanelScreen(Screen parent, Module module) { super(Component.literal(module.name())); this.parent = parent; this.module = module; }
    @Override protected void init() {
        panel = new SuiteUi.Rect(16, 48, width - 32, height - 64);
        addRenderableWidget(new SuiteUi.Button(new SuiteUi.Rect(width - 86, 14, 70, 24), "Back", false, this::onClose));
    }
    @Override public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float dt) {
        try (SuiteUi.ThemeFrame theme = SuiteUi.beginTheme(g, new SuiteUi.Rect(8,8,width-16,height-16), mx, my, dt)) {
        theme.background();
        SuiteUi.text(g, module.name() + " · Preview", 16, 22, SuiteUi.TEXT);
        theme.flush();
        if (module.panel() != null) module.panel().extract(g, panel.x(), panel.y(), panel.w(), panel.h(), mx, my, dt);
        else SuiteUi.text(g, "Enable the module's panel setting to show its preview.", 16, 60, SuiteUi.MUTED);
        theme.flush();
        super.extractRenderState(g, mx, my, dt);
        theme.foreground();
        }
    }
    @Override public boolean mouseClicked(MouseButtonEvent event, boolean twice) {
        return super.mouseClicked(event, twice) || module.panel() != null && module.panel().mouseClicked(event, twice);
    }
    @Override public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        return module.panel() != null && module.panel().mouseDragged(event, dx, dy) || super.mouseDragged(event, dx, dy);
    }
    @Override public boolean mouseReleased(MouseButtonEvent event) {
        return module.panel() != null && module.panel().mouseReleased(event) || super.mouseReleased(event);
    }
    @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        return module.panel() != null && module.panel().mouseScrolled(x, y, horizontal, vertical) || super.mouseScrolled(x, y, horizontal, vertical);
    }
    @Override public void removed() { SuiteUi.removed(); super.removed(); }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void onClose() { Minecraft.getInstance().gui.setScreen(parent); }
}
