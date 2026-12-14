package com.donutsuite.ui;

import com.donutsuite.core.Module;
import com.donutsuite.core.ModuleManager;
import com.donutsuite.core.Setting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public final class ModuleSettingsScreen extends Screen {
    private final Screen parent;
    private final Module module;

    public ModuleSettingsScreen(Screen parent, Module module) {
        super(Component.literal(module.name() + " Settings"));
        this.parent = parent;
        this.module = module;
    }

    @Override
    protected void init() {
        clearWidgets();
        int left = Math.max(12, width / 2 - 210);
        int rowY = 64;
        for (Setting<?> setting : module.settings()) {
            boolean editable = !(setting instanceof Setting.Text);
            Button button = Button.builder(settingText(setting), pressed -> {
                if (editable) {
                    setting.cycle();
                    pressed.setMessage(settingText(setting));
                    ModuleManager.saveNow();
                }
            }).bounds(left, rowY, 420, 22).build();
            if (!editable) button.active = false;
            addRenderableWidget(button);
            rowY += 30;
        }
        addRenderableWidget(Button.builder(Component.literal("Back"), button -> {
            ModuleManager.saveNow();
            Minecraft.getInstance().gui.setScreen(parent);
        }).bounds(left, height - 42, 90, 20).build());
    }

    private Component settingText(Setting<?> setting) {
        String suffix = setting instanceof Setting.Text ? " (edit config/donutsuite.json)" : "";
        return Component.literal(setting.label() + ": " + setting.displayValue() + suffix);
    }

    @Override
    public void onClose() {
        ModuleManager.saveNow();
        Minecraft.getInstance().gui.setScreen(parent);
    }
}
