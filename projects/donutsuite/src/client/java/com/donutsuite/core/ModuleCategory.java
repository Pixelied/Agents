package com.donutsuite.core;

public enum ModuleCategory {
    SCANNERS("Scanners"),
    ESP("ESP & Tracking"),
    ECONOMY("Economy"),
    MINING("Mining"),
    AUTOMATION("Automation"),
    UTILITY("Utilities");

    private final String title;

    ModuleCategory(String title) {
        this.title = title;
    }

    public String title() {
        return title;
    }
}
