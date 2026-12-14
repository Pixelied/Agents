package com.donutsuite.modules;

import com.donutsuite.core.Module;
import com.donutsuite.core.ModuleCategory;
import com.donutsuite.core.Setting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/** Rate-limited command macro. Dry-run is enabled by default to prevent accidental spam. */
public final class CommandMacroModule extends Module {
    private final Setting.Text command;
    private final Setting.Int interval;
    private final Setting.Bool dryRun;
    private final Setting.Bool donutOnly;
    private long lastRun;

    public CommandMacroModule(String id, String name, String description, String defaultCommand, int defaultInterval) {
        this(id, name, description, defaultCommand, defaultInterval, ModuleCategory.AUTOMATION);
    }

    public CommandMacroModule(String id, String name, String description, String defaultCommand, int defaultInterval, ModuleCategory category) {
        super(id, name, description, category);
        command = add(new Setting.Text("command", "Command", "Command without a leading slash. Edit donutsuite.json to change it.", defaultCommand));
        interval = add(new Setting.Int("interval", "Interval (seconds)", "Minimum delay between runs.", defaultInterval, 5, 600, 5));
        dryRun = add(new Setting.Bool("dry_run", "Dry run", "When ON, show the command instead of sending it.", true));
        donutOnly = add(new Setting.Bool("donut_only", "DonutSMP only", "Only run when the connected server address contains 'donutsmp'.", true));
    }

    @Override
    protected void onEnable() {
        lastRun = System.currentTimeMillis();
    }

    @Override
    public void tick(Minecraft client) {
        if (client.player == null || client.getCurrentServer() == null) return;
        if (donutOnly.get() && !client.getCurrentServer().ip.toLowerCase().contains("donutsmp")) return;
        long now = System.currentTimeMillis();
        if (now - lastRun < interval.get() * 1000L) return;
        lastRun = now;
        String value = command.get().trim();
        if (value.startsWith("/")) value = value.substring(1);
        if (value.isBlank()) return;
        if (dryRun.get()) {
            client.player.sendSystemMessage(Component.literal("[Donut Suite] Dry run: /" + value));
        } else if (client.getConnection() != null) {
            client.getConnection().sendCommand(value);
        }
    }
}
