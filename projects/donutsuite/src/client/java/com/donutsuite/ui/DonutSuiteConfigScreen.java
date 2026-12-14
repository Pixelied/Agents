package com.donutsuite.ui;

import com.donutsuite.core.Module;
import com.donutsuite.core.ModuleCategory;
import com.donutsuite.core.ModuleManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import java.util.List;

public final class DonutSuiteConfigScreen extends Screen {
    private final Screen parent;
    private ModuleCategory selected = ModuleCategory.SCANNERS;
    private int page;
    private static final int PAGE_SIZE = 6;

    public DonutSuiteConfigScreen(Screen parent) {
        super(Component.literal("Donut Suite"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        clearWidgets();
        int tabGap = 4;
        int tabWidth = Math.min(105, (width - 24 - tabGap * (ModuleCategory.values().length - 1)) / ModuleCategory.values().length);
        int tabTotal = tabWidth * ModuleCategory.values().length + tabGap * (ModuleCategory.values().length - 1);
        int left = Math.max(12, (width - tabTotal) / 2);
        int tabX = left;
        for (ModuleCategory category : ModuleCategory.values()) {
            ModuleCategory tab = category;
            addRenderableWidget(Button.builder(
                    Component.literal((selected == category ? "> " : "") + category.title()),
                    button -> { selected = tab; page = 0; rebuild(); })
                    .bounds(tabX, 34, tabWidth, 20).build());
            tabX += tabWidth + tabGap;
        }

        List<Module> modules = ModuleManager.byCategory(selected);
        int start = page * PAGE_SIZE;
        int end = Math.min(modules.size(), start + PAGE_SIZE);
        int rowY = 72;
        for (int i = start; i < end; i++) {
            Module module = modules.get(i);
            int y = rowY;
            Button toggle = Button.builder(toggleText(module), button -> {
                module.toggle();
                button.setMessage(toggleText(module));
                ModuleManager.saveNow();
            }).bounds(left, y, 190, 22).build();
            addRenderableWidget(toggle);

            addRenderableWidget(Button.builder(Component.literal("Settings..."), button -> {
                Minecraft.getInstance().gui.setScreen(new ModuleSettingsScreen(this, module));
            }).bounds(left + 196, y, 100, 22).build());
            rowY += 37;
        }

        addRenderableWidget(Button.builder(Component.literal("Previous"), button -> {
            if (page > 0) { page--; rebuild(); }
        }).bounds(left, height - 42, 82, 20).build());

        int pages = Math.max(1, (modules.size() + PAGE_SIZE - 1) / PAGE_SIZE);
        addRenderableWidget(Button.builder(Component.literal("Page " + (page + 1) + " / " + pages), button -> { })
                .bounds(left + 88, height - 42, 100, 20).build());

        addRenderableWidget(Button.builder(Component.literal("Next"), button -> {
            if ((page + 1) * PAGE_SIZE < modules.size()) { page++; rebuild(); }
        }).bounds(left + 194, height - 42, 82, 20).build());

        addRenderableWidget(Button.builder(Component.literal("Save & Close"), button -> {
            ModuleManager.saveNow();
            Minecraft.getInstance().gui.setScreen(parent);
        }).bounds(width - 118, height - 42, 106, 20).build());
    }

    private void rebuild() {
        init();
    }

    private Component toggleText(Module module) {
        return Component.literal((module.enabled() ? "[ON]  " : "[OFF] ") + module.name());
    }

    @Override
    public void onClose() {
        ModuleManager.saveNow();
        Minecraft.getInstance().gui.setScreen(parent);
    }
}
