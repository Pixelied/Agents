package com.donutsuite.core;

import java.util.List;

/** A source port supplies actual engines and installs their original event hooks. */
public interface ModuleProvider {
    enum UiAction { MODULE_OPEN, CATEGORY, HOVER, TOGGLE }
    void register(List<Module> modules);
    /** Consolidation runs after every source has registered its original objects. */
    default void consolidate(List<Module> modules) { }
    default void installHooks() { }
    default void onUiAction(UiAction action, Module module) { }
    default com.donutsuite.ui.GuiTheme guiTheme() { return null; }
}
