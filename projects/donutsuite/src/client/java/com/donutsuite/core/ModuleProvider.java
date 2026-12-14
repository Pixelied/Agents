package com.donutsuite.core;

import java.util.List;

/** A source port supplies actual engines and installs their original event hooks. */
public interface ModuleProvider {
    void register(List<Module> modules);
    default void installHooks() { }
}
