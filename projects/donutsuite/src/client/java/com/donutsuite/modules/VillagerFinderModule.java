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

public final class VillagerFinderModule extends Module {
    private final Setting.Int range;
    private final Set<String> reported = new HashSet<>();
    private int cooldown;

    public VillagerFinderModule() {
        super("villager_trade_alert", "Villager Trade Finder", "Alerts when client-tracked villagers are nearby. It does not automatically trade.", ModuleCategory.UTILITY);
        range = add(new Setting.Int("range", "Range", "Search range in blocks.", 64, 8, 128, 8));
    }

    @Override protected void onEnable() { reported.clear(); cooldown = 0; }
    @Override protected void onDisable() { reported.clear(); }

    @Override
    public void tick(Minecraft client) {
        if (client.level == null || client.player == null || cooldown-- > 0) return;
        cooldown = 40;
        var box = client.player.getBoundingBox().inflate(range.get());
        for (Entity villager : client.level.getEntitiesOfClass(Entity.class, box)) {
            if (villager.getType() != EntityTypes.VILLAGER) continue;
            if (reported.add(villager.getUUID().toString())) {
                client.player.sendSystemMessage(Component.literal("[Donut Suite] Villager at "
                        + villager.blockPosition().getX() + " " + villager.blockPosition().getY() + " "
                        + villager.blockPosition().getZ()));
            }
        }
    }
}
