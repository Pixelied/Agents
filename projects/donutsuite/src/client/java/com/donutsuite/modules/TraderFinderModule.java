package com.donutsuite.modules;

import com.donutsuite.core.Module;
import com.donutsuite.core.ModuleCategory;
import com.donutsuite.core.Setting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;

import java.util.HashSet;
import java.util.Set;

public final class TraderFinderModule extends Module {
    private final Setting.Int range;
    private final Set<String> reported = new HashSet<>();
    private int cooldown;

    public TraderFinderModule() {
        super("trader_finder", "Wandering Trader Finder", "Alerts for wandering traders already tracked by the client.", ModuleCategory.ESP);
        range = add(new Setting.Int("range", "Range", "Search range in blocks.", 128, 16, 256, 16));
    }

    @Override protected void onEnable() { reported.clear(); cooldown = 0; }
    @Override protected void onDisable() { reported.clear(); }

    @Override
    public void tick(Minecraft client) {
        if (client.level == null || client.player == null || cooldown-- > 0) return;
        cooldown = 20;
        var box = client.player.getBoundingBox().inflate(range.get());
        for (Entity trader : client.level.getEntitiesOfClass(Entity.class, box)) {
            if (trader.getType() != EntityTypes.WANDERING_TRADER) continue;
            String id = trader.getUUID().toString();
            if (reported.add(id)) {
                client.player.sendSystemMessage(Component.literal("[Donut Suite] Trader at "
                        + trader.blockPosition().getX() + " " + trader.blockPosition().getY() + " "
                        + trader.blockPosition().getZ()));
            }
        }
    }
}
