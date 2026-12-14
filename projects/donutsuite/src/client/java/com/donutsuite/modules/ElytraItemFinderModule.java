package com.donutsuite.modules;

import com.donutsuite.core.Module;
import com.donutsuite.core.ModuleCategory;
import com.donutsuite.core.Setting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Items;

import java.util.HashSet;
import java.util.Set;

public final class ElytraItemFinderModule extends Module {
    private final Setting.Int range;
    private final Set<String> reported = new HashSet<>();
    private int cooldown;

    public ElytraItemFinderModule() {
        super("elytra_item_finder", "Elytra Finder", "Finds dropped Elytra item entities already tracked by the client; it does not search unloaded End City chunks.", ModuleCategory.ESP);
        range = add(new Setting.Int("range", "Range", "Search range in blocks.", 128, 16, 256, 16));
    }

    @Override protected void onEnable() { reported.clear(); cooldown = 0; }
    @Override protected void onDisable() { reported.clear(); }

    @Override
    public void tick(Minecraft client) {
        if (client.level == null || client.player == null || cooldown-- > 0) return;
        cooldown = 10;
        var box = client.player.getBoundingBox().inflate(range.get());
        for (ItemEntity item : client.level.getEntitiesOfClass(ItemEntity.class, box)) {
            if (!item.getItem().is(Items.ELYTRA)) continue;
            if (reported.add(item.getUUID().toString())) {
                client.player.sendSystemMessage(Component.literal("[Donut Suite] Dropped Elytra at "
                        + item.blockPosition().getX() + " " + item.blockPosition().getY() + " "
                        + item.blockPosition().getZ()));
            }
        }
    }
}
