package com.donutsuite.ui;

import com.donutsuite.core.Module;
import net.minecraft.client.gui.screens.Screen;

/** Backward-compatible route into the unified module detail view. */
public final class ModuleSettingsScreen extends DonutSuiteConfigScreen {
    public ModuleSettingsScreen(Screen parent, Module module) { super(parent, module); }
}
