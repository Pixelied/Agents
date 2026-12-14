package com.donutsuite.modules;

import com.donutsuite.core.Module;
import com.donutsuite.core.ModuleCategory;
import com.donutsuite.core.Setting;
import com.donutsuite.core.WorldScanBudget;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/**
 * Bounded, client-side scan of already-loaded block states. It never requests
 * chunks from the server and cannot reveal states hidden by server anti-xray.
 */
public class BlockScannerModule extends Module implements com.donutsuite.render.VisualSource {
    private final com.donutsuite.render.VisualSettings visuals;
    private volatile java.util.List<com.donutsuite.render.VisualTarget> visualSnapshot=java.util.List.of();
    private final Predicate<BlockState> matcher;
    private final boolean netherOnly;
    private final Setting.Bool exposedOnly;
    private final Setting.Bool fullHeight;
    private final Setting.Int range;
    private final Setting.Int blocksPerTick;
    private final Setting.Int refreshDelay;
    private final Map<BlockPos, Long> hits = new LinkedHashMap<>();

    private int originX, originY, originZ;
    private int cursorX, cursorY, cursorZ;
    private int minYOffset, maxYOffset;
    private int ticksUntilScan;
    private boolean scanActive;
    private int scanProgress;
    private int scanVolume;
    private String lastDimension = "";

    public BlockScannerModule(String id, String name, String description, ModuleCategory category,
                              Predicate<BlockState> matcher, boolean netherOnly,
                              int defaultRange, boolean defaultExposedOnly) {
        super(id, name, description, category);
        this.matcher = matcher;
        this.netherOnly = netherOnly;
        this.range = add(new Setting.Int("range", "Scan radius", "Horizontal scan radius, in blocks.", defaultRange, 8, 48, 4));
        this.fullHeight = add(new Setting.Bool("full_height", "Full dimension height", "Scan the full Nether band instead of only the player's vertical radius.", netherOnly));
        this.blocksPerTick = add(new Setting.Int("budget", "Blocks per tick", "Maximum block states checked per client tick, subject to the shared global budget.", 8000, 1000, 16000, 1000));
        this.refreshDelay = add(new Setting.Int("refresh", "Refresh delay", "Ticks to wait after each complete scan.", 40, 0, 400, 20));
        this.exposedOnly = add(new Setting.Bool("exposed_only", "Exposed only", "Only report target blocks adjacent to air. OFF includes buried blocks.", defaultExposedOnly));
        visuals=new com.donutsuite.render.VisualSettings(this::add,com.donutsuite.render.VisualSettings.colorFor(id),id.contains("ancient_debris"),false);
    }

    @Override
    protected void onEnable() {
        hits.clear();
        visualSnapshot=java.util.List.of();
        scanActive = false;
        ticksUntilScan = 0;
    }

    @Override
    protected void onDisable() {
        scanActive = false;
        hits.clear(); visualSnapshot=java.util.List.of();
    }

    public boolean canScan(Minecraft client) {
        return client.level != null && client.player != null
                && (!netherOnly || client.level.dimension().equals(Level.NETHER));
    }

    @Override
    public void tick(Minecraft client) {
        if (client.level == null || client.player == null) { hits.clear(); visualSnapshot=java.util.List.of(); scanActive=false; return; }
        String dimension = client.level.dimension().toString();
        if (!dimension.equals(lastDimension)) {
            lastDimension = dimension;
            hits.clear();
            scanActive = false;
            ticksUntilScan = 0;
        }
        if (!canScan(client)) { visualSnapshot=java.util.List.of(); return; }
        hits.keySet().removeIf(p -> !client.level.hasChunkAt(p) || !matcher.test(client.level.getBlockState(p)) || (exposedOnly.get() && !isExposed(client,p)));
        publishVisuals();
        if (scanActive && (Math.abs(client.player.blockPosition().getX() - originX) > range.get() / 2
                || Math.abs(client.player.blockPosition().getZ() - originZ) > range.get() / 2)) {
            scanActive = false;
            ticksUntilScan = 0;
        }

        if (!scanActive) {
            if (ticksUntilScan > 0) {
                ticksUntilScan--;
                return;
            }
            beginScan(client);
        }

        int budget = Math.min(blocksPerTick.get(), WorldScanBudget.perScannerQuota());
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int newlyFound = 0;
        while (budget-- > 0 && scanActive) {
            int x = originX + cursorX;
            int y = originY + cursorY;
            int z = originZ + cursorZ;
            boolean inRange = fullHeight.get()
                    ? cursorX * cursorX + cursorZ * cursorZ <= range.get() * range.get()
                    : cursorX * cursorX + cursorY * cursorY + cursorZ * cursorZ <= range.get() * range.get();
            if (inRange) {
                pos.set(x, y, z);
                if (client.level.hasChunkAt(pos)) {
                    BlockState state = client.level.getBlockState(pos);
                    if (matcher.test(state) && (!exposedOnly.get() || isExposed(client, pos))) {
                        BlockPos immutable = pos.immutable();
                        if (!hits.containsKey(immutable)) {
                            hits.put(immutable, System.currentTimeMillis());
                            onNewHit(client, immutable);
                            newlyFound++;
                        }
                    }
                }
            }
            scanProgress++;
            advanceCursor();
        }

        if (!scanActive) {
            trimHits(client);
            ticksUntilScan = refreshDelay.get();
            if (newlyFound == 0 && hits.isEmpty()) {
                // Quiet by default; no repetitive "nothing found" spam.
            }
        }
        publishVisuals();
    }

    private void publishVisuals(){visualSnapshot=hits.keySet().stream().limit(96).map(p->com.donutsuite.render.VisualTarget.block(p,name())).toList();}
    @Override public java.util.List<com.donutsuite.render.VisualTarget> visualTargets(){return visualSnapshot;}
    @Override public com.donutsuite.render.VisualSettings visualSettings(){return visuals;}

    private void beginScan(Minecraft client) {
        originX = client.player.blockPosition().getX();
        originY = client.player.blockPosition().getY();
        originZ = client.player.blockPosition().getZ();
        cursorX = -range.get();
        cursorZ = -range.get();
        if (fullHeight.get()) {
            minYOffset = 8 - originY;
            maxYOffset = 120 - originY;
        } else {
            minYOffset = -range.get();
            maxYOffset = range.get();
        }
        cursorY = minYOffset;
        scanProgress = 0;
        int diameter = range.get() * 2 + 1;
        scanVolume = diameter * diameter * (maxYOffset - minYOffset + 1);
        scanActive = true;
    }

    private void advanceCursor() {
        cursorX++;
        if (cursorX > range.get()) {
            cursorX = -range.get();
            cursorZ++;
            if (cursorZ > range.get()) {
                cursorZ = -range.get();
                cursorY++;
                if (cursorY > maxYOffset) scanActive = false;
            }
        }
    }

    private boolean isExposed(Minecraft client, BlockPos pos) {
        return client.level.getBlockState(pos.above()).isAir()
                || client.level.getBlockState(pos.below()).isAir()
                || client.level.getBlockState(pos.north()).isAir()
                || client.level.getBlockState(pos.south()).isAir()
                || client.level.getBlockState(pos.east()).isAir()
                || client.level.getBlockState(pos.west()).isAir();
    }

    protected void onNewHit(Minecraft client, BlockPos pos) {
        if (client.player != null && hits.size() <= 6) {
            client.player.sendSystemMessage(Component.literal("[Donut Suite] " + name() + " found: "
                    + pos.getX() + " " + pos.getY() + " " + pos.getZ()));
        }
    }

    private void trimHits(Minecraft client) {
        if (client.player == null) return;
        int maxDistance = range.get() + 12;
        hits.keySet().removeIf(pos -> {
            if (fullHeight.get()) {
                double dx = pos.getX() + 0.5 - client.player.getX();
                double dz = pos.getZ() + 0.5 - client.player.getZ();
                return dx * dx + dz * dz > (double) maxDistance * maxDistance;
            }
            return pos.distToCenterSqr(client.player.getX(), client.player.getY(), client.player.getZ())
                    > (double) maxDistance * maxDistance;
        });
        while (hits.size() > 96) hits.remove(hits.keySet().iterator().next());
    }

    public List<BlockPos> hits() {
        return new ArrayList<>(hits.keySet());
    }

    public int scanProgressPercent() {
        if (!scanActive || scanVolume == 0) return 100;
        return Math.min(100, (int) (scanProgress * 100.0 / scanVolume));
    }

    public String status() {
        return hits.size() + " found · " + scanProgressPercent() + "%";
    }
}
