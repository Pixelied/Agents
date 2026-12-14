package com.donutsuite.modules;

import com.donutsuite.core.Module;
import com.donutsuite.core.ModuleCategory;
import com.donutsuite.core.Setting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;

import java.util.HashSet;
import java.util.Set;

public final class SpawnerProtectModule extends Module {
    private final Setting.Int range;
    private final Setting.Bool alert;
    private final Set<BlockPos> warned = new HashSet<>();
    private int cooldown;

    public SpawnerProtectModule() {
        super("spawner_protect", "Spawner Protect", "Warns when another client-tracked player approaches a nearby spawner.", ModuleCategory.UTILITY);
        range = add(new Setting.Int("range", "Alert radius", "Distance from a spawner that triggers an alert.", 12, 4, 32, 2));
        alert = add(new Setting.Bool("chat_alert", "Chat alert", "Print a warning when another player approaches.", true));
    }

    @Override protected void onEnable() { warned.clear(); cooldown = 0; }
    @Override protected void onDisable() { warned.clear(); }

    @Override
    public void tick(Minecraft client) {
        if (client.level == null || client.player == null || cooldown-- > 0) return;
        cooldown = 10;
        BlockPos centre = client.player.blockPosition();
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        int scanRadius = Math.min(16, range.get());
        for (int x = -scanRadius; x <= scanRadius; x++) {
            for (int y = -scanRadius; y <= scanRadius; y++) {
                for (int z = -scanRadius; z <= scanRadius; z++) {
                    cursor.set(centre.getX() + x, centre.getY() + y, centre.getZ() + z);
                    if (!client.level.hasChunkAt(cursor) || !client.level.getBlockState(cursor).is(Blocks.SPAWNER)) continue;
                    BlockPos spawner = cursor.immutable();
                    for (Player other : client.level.players()) {
                        if (other == client.player || other.distanceToSqr(spawner.getX() + 0.5, spawner.getY() + 0.5, spawner.getZ() + 0.5) > (double) range.get() * range.get()) continue;
                        if (warned.add(spawner) && alert.get()) {
                            client.player.sendSystemMessage(Component.literal("[Donut Suite] WARNING: "
                                    + other.getName().getString() + " is near your spawner at "
                                    + spawner.getX() + " " + spawner.getY() + " " + spawner.getZ()));
                        }
                    }
                }
            }
        }
    }
}
