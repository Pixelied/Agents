package com.donutsuite.modules;

import com.donutsuite.core.Module;
import com.donutsuite.core.ModuleCategory;
import com.donutsuite.core.Setting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.function.Predicate;

public final class PlayerTrackerModule extends Module {
    private final Setting.Int range;
    private final Setting.Bool notify;
    private final Predicate<String> filter;
    private final Set<String> alreadyReported = new HashSet<>();
    private int cooldown;

    public PlayerTrackerModule(String id, String name, String description, Predicate<String> filter) {
        super(id, name, description, ModuleCategory.ESP);
        this.filter = filter;
        this.range = add(new Setting.Int("range", "Range", "Maximum distance to check.", 128, 16, 256, 16));
        this.notify = add(new Setting.Bool("notify", "Chat alerts", "Notify when a matching loaded player is detected.", true));
    }

    @Override protected void onEnable() { alreadyReported.clear(); cooldown = 0; }
    @Override protected void onDisable() { alreadyReported.clear(); }

    @Override
    public void tick(Minecraft client) {
        if (client.level == null || client.player == null || cooldown-- > 0) return;
        cooldown = 20;
        for (Player player : client.level.players()) {
            if (player == client.player || player.distanceToSqr(client.player) > (double) range.get() * range.get()) continue;
            String playerName = player.getName().getString();
            if (!filter.test(playerName.toLowerCase(Locale.ROOT))) continue;
            String key = player.getUUID().toString();
            if (alreadyReported.add(key) && notify.get()) {
                client.player.sendSystemMessage(Component.literal("[Donut Suite] " + name() + ": "
                        + playerName + " at " + player.blockPosition().getX() + " "
                        + player.blockPosition().getY() + " " + player.blockPosition().getZ()));
            }
        }
    }
}
