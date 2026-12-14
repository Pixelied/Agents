package com.donutsuite.modules;

import com.donutsuite.core.Module;
import com.donutsuite.core.ModuleCategory;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

public final class WorldInfoModule extends Module {
    public enum Kind { REGION, SEED }
    private final Kind kind;
    private int cooldown;

    public WorldInfoModule(String id, String name, String description, Kind kind) {
        super(id, name, description, ModuleCategory.UTILITY);
        this.kind = kind;
    }

    @Override
    public void tick(Minecraft client) {
        if (client.level == null || client.player == null || cooldown-- > 0) return;
        cooldown = 200;
        if (kind == Kind.REGION) {
            var pos = client.player.blockPosition();
            int chunkX = pos.getX() >> 4;
            int chunkZ = pos.getZ() >> 4;
            client.player.sendSystemMessage(Component.literal("[Donut Suite] Position "
                    + pos.getX() + ", " + pos.getY() + ", " + pos.getZ()
                    + " | Chunk " + chunkX + ", " + chunkZ
                    + " | Dimension " + client.level.dimension().identifier()));
        } else if (client.hasSingleplayerServer()) {
            client.player.sendSystemMessage(Component.literal("[Donut Suite] Integrated world seed: " + client.getSingleplayerServer().overworld().getSeed()));
        } else {
            client.player.sendSystemMessage(Component.literal("[Donut Suite] The real multiplayer world seed is not exposed to this client. A biome/hashed seed is not a reliable substitute."));
        }
    }
}
