package com.donutsuite.modules;

import com.donutsuite.core.Module;
import com.donutsuite.core.ModuleCategory;
import com.donutsuite.core.Setting;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.Items;

public final class AutoMineModule extends Module {
    private final boolean netheriteAxeOnly;
    private final Setting.Bool requireDonut;
    private int originalSlot = -1;

    public AutoMineModule(String id, String name, String description, boolean netheriteAxeOnly) {
        super(id, name, description, ModuleCategory.MINING);
        this.netheriteAxeOnly = netheriteAxeOnly;
        requireDonut = add(new Setting.Bool("donut_only", "DonutSMP only", "Only hold attack on DonutSMP servers.", true));
    }

    @Override
    protected void onEnable() {
        Minecraft client = Minecraft.getInstance();
        originalSlot = client.player == null ? -1 : client.player.getInventory().getSelectedSlot();
    }

    @Override
    public void tick(Minecraft client) {
        if (client.player == null || client.gui.screen() != null) {
            release(client);
            return;
        }
        if (requireDonut.get() && (client.getCurrentServer() == null
                || !client.getCurrentServer().ip.toLowerCase().contains("donutsmp"))) {
            release(client);
            return;
        }
        if (netheriteAxeOnly) {
            int axeSlot = findNetheriteAxe(client);
            if (axeSlot < 0) {
                release(client);
                return;
            }
            if (client.player.getInventory().getSelectedSlot() != axeSlot) {
                if (originalSlot < 0) originalSlot = client.player.getInventory().getSelectedSlot();
                client.player.getInventory().setSelectedSlot(axeSlot);
            }
        }
        client.options.keyAttack.setDown(true);
    }

    @Override
    protected void onDisable() {
        Minecraft client = Minecraft.getInstance();
        release(client);
        if (netheriteAxeOnly && originalSlot >= 0 && client.player != null) {
            client.player.getInventory().setSelectedSlot(originalSlot);
        }
        originalSlot = -1;
    }

    private int findNetheriteAxe(Minecraft client) {
        if (client.player == null) return -1;
        for (int slot = 0; slot < 9; slot++) {
            if (client.player.getInventory().getItem(slot).is(Items.NETHERITE_AXE)) return slot;
        }
        return -1;
    }

    private void release(Minecraft client) {
        if (client.options != null) client.options.keyAttack.setDown(false);
    }
}
