package com.donutsuite.integration;

import com.donutsuite.ui.DonutSuiteConfigScreen;
import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;

public final class DonutSuiteModMenu implements ModMenuApi {
    @Override
    public ConfigScreenFactory<?> getModConfigScreenFactory() {
        return DonutSuiteConfigScreen::new;
    }
}
