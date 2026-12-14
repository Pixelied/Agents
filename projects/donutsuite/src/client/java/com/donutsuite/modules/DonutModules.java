package com.donutsuite.modules;

import com.donutsuite.core.Module;
import com.donutsuite.core.ModuleCategory;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;
import java.util.function.Predicate;

public final class DonutModules {
    private DonutModules() { }

    private static boolean isStorage(BlockState state) {
        return state.is(Blocks.CHEST) || state.is(Blocks.TRAPPED_CHEST) || state.is(Blocks.BARREL)
                || state.is(Blocks.ENDER_CHEST) || state.getBlock() instanceof ShulkerBoxBlock
                || state.is(Blocks.HOPPER) || state.is(Blocks.DISPENSER) || state.is(Blocks.DROPPER)
                || state.is(Blocks.FURNACE) || state.is(Blocks.BLAST_FURNACE) || state.is(Blocks.SMOKER);
    }

    private static boolean isOre(BlockState state) {
        return state.is(Blocks.COAL_ORE) || state.is(Blocks.DEEPSLATE_COAL_ORE)
                || state.is(Blocks.IRON_ORE) || state.is(Blocks.DEEPSLATE_IRON_ORE)
                || state.is(Blocks.COPPER_ORE) || state.is(Blocks.DEEPSLATE_COPPER_ORE)
                || state.is(Blocks.GOLD_ORE) || state.is(Blocks.DEEPSLATE_GOLD_ORE)
                || state.is(Blocks.REDSTONE_ORE) || state.is(Blocks.DEEPSLATE_REDSTONE_ORE)
                || state.is(Blocks.LAPIS_ORE) || state.is(Blocks.DEEPSLATE_LAPIS_ORE)
                || state.is(Blocks.DIAMOND_ORE) || state.is(Blocks.DEEPSLATE_DIAMOND_ORE)
                || state.is(Blocks.EMERALD_ORE) || state.is(Blocks.DEEPSLATE_EMERALD_ORE)
                || state.is(Blocks.NETHER_GOLD_ORE) || state.is(Blocks.NETHER_QUARTZ_ORE);
    }

    private static BlockScannerModule scanner(String id, String name, String description,
                                               Predicate<BlockState> matcher, boolean netherOnly,
                                               int range, boolean exposedOnly) {
        return new BlockScannerModule(id, name, description, ModuleCategory.SCANNERS,
                matcher, netherOnly, range, exposedOnly);
    }

    public static void registerAll(List<Module> modules) {
        // Corz's dedicated Netherite Finder, rebuilt as a bounded client-known-state scanner.
        modules.add(scanner("ancient_debris_finder", "Ancient Debris Finder",
                "Scans loaded Nether blocks for Ancient Debris. Buried blocks are included by default; no anti-xray bypass.",
                state -> state.is(Blocks.ANCIENT_DEBRIS), true, 32, false));

        modules.add(scanner("block_esp", "Block ESP",
                "General block scanner for common storage and valuable blocks.",
                state -> isStorage(state) || state.is(Blocks.SPAWNER) || state.is(Blocks.ANCIENT_DEBRIS),
                false, 24, false));
        modules.add(scanner("storage_esp", "Storage ESP",
                "Finds client-visible chests, barrels, ender chests, shulkers and utility containers.",
                DonutModules::isStorage, false, 32, false));
        modules.add(scanner("spawner_finder", "Spawner Finder",
                "Scans loaded blocks for mob spawners and reports their coordinates.",
                state -> state.is(Blocks.SPAWNER), false, 32, false));
        modules.add(scanner("spawner_notifier", "Spawner Notifier",
                "Gooba-style spawner discovery alert using client-visible block states.",
                state -> state.is(Blocks.SPAWNER), false, 40, false));
        modules.add(scanner("amethyst_esp", "Amethyst ESP",
                "Finds budding amethyst and amethyst growth blocks in loaded chunks.",
                state -> state.is(Blocks.BUDDING_AMETHYST) || state.is(Blocks.AMETHYST_BLOCK)
                        || state.is(Blocks.AMETHYST_CLUSTER) || state.is(Blocks.SMALL_AMETHYST_BUD)
                        || state.is(Blocks.MEDIUM_AMETHYST_BUD) || state.is(Blocks.LARGE_AMETHYST_BUD),
                false, 32, false));
        modules.add(scanner("bedrock_layer_scanner", "Bedrock Layer Scanner",
                "Marks loaded bedrock positions. It does not infer or reveal hidden void spaces.",
                state -> state.is(Blocks.BEDROCK), false, 24, false));
        modules.add(scanner("chunk_finder", "Chunk Finder",
                "Locates loaded areas containing storage, spawners and utility blocks.",
                state -> isStorage(state) || state.is(Blocks.SPAWNER), false, 40, false));
        modules.add(scanner("chunk_finder_v2", "Chunk Finder V2",
                "Broader scan for storage, spawners, amethyst and ore clusters.",
                state -> isStorage(state) || state.is(Blocks.SPAWNER) || state.is(Blocks.BUDDING_AMETHYST)
                        || isOre(state), false, 40, false));
        modules.add(scanner("chunk_scanner", "Chunk Scanner",
                "Finds loaded ore blocks and nearby storage indicators for manual inspection.",
                state -> isOre(state) || isStorage(state), false, 40, false));
        modules.add(scanner("sus_chunk_finder", "Suspicious Chunk Finder",
                "Heuristic scan for unusual combinations of ore, storage and utility blocks.",
                state -> isOre(state) || isStorage(state) || state.is(Blocks.SPAWNER)
                        || state.is(Blocks.BUDDING_AMETHYST), false, 40, false));
        modules.add(scanner("sus_chunk_finder_v2", "Suspicious Chunk Finder V2",
                "Expanded indicator scan including growth blocks. Results are clues, not proof of a base.",
                state -> isOre(state) || isStorage(state) || state.is(Blocks.SPAWNER)
                        || state.is(Blocks.BUDDING_AMETHYST) || state.is(Blocks.KELP)
                        || state.is(Blocks.BAMBOO) || state.is(Blocks.SWEET_BERRY_BUSH)
                        || state.is(Blocks.VINE), false, 40, false));
        modules.add(scanner("suspicious_esp", "Suspicious ESP",
                "Highlights suspicious client-visible growth and utility blocks for manual inspection.",
                state -> state.is(Blocks.BUDDING_AMETHYST) || state.is(Blocks.KELP)
                        || state.is(Blocks.BAMBOO) || state.is(Blocks.SWEET_BERRY_BUSH)
                        || state.is(Blocks.SPAWNER), false, 32, false));
        modules.add(scanner("bloodhound", "Bloodhound",
                "Broad search for client-visible storage, spawners and suspicious utility blocks.",
                state -> isStorage(state) || state.is(Blocks.SPAWNER) || state.is(Blocks.ENCHANTING_TABLE)
                        || state.is(Blocks.BREWING_STAND), false, 48, false));
        modules.add(scanner("anchor_hunter", "Anchor Hunter",
                "Finds respawn anchors and crying obsidian in loaded Nether blocks.",
                state -> state.is(Blocks.RESPAWN_ANCHOR) || state.is(Blocks.CRYING_OBSIDIAN), true, 32, false));
        modules.add(scanner("tunnel_base_finder", "Tunnel Base Finder",
                "Searches the nearby loaded area for storage and spawner indicators. Does not dig automatically.",
                state -> isStorage(state) || state.is(Blocks.SPAWNER), false, 32, false));
        modules.add(scanner("rtp_base_alert", "RTP Base Alert",
                "Use after teleporting to scan nearby loaded blocks for storage and spawners.",
                state -> isStorage(state) || state.is(Blocks.SPAWNER), false, 48, false));

        modules.add(new PlayerTrackerModule("deep_player_finder", "Deep Player Finder",
                "Alerts for other player entities currently tracked by the client, including underground entities when sent by the server.",
                name -> true));
        modules.add(new PlayerTrackerModule("staff_list", "Staff Tracker",
                "Alerts for visible player names containing common staff terms. Server rank formats vary.",
                name -> name.contains("admin") || name.contains("staff") || name.contains("helper")
                        || name.contains("moderator") || name.contains("mod") || name.contains("owner")
                        || name.contains("developer")));
        modules.add(new TraderFinderModule());
        modules.add(new ElytraItemFinderModule());
        modules.add(new VillagerFinderModule());
        modules.add(new SpawnerProtectModule());
        modules.add(new WorldInfoModule("region_map", "Region / Coordinate Info",
                "Reports current coordinates, chunk coordinates and dimension every ten seconds.", WorldInfoModule.Kind.REGION));
        modules.add(new WorldInfoModule("seed_analyzer", "Seed Analyzer",
                "Shows the integrated world seed in singleplayer; explicitly refuses to treat multiplayer biome hashes as the real seed.", WorldInfoModule.Kind.SEED));

        // Conservative command macros. Dry-run is ON by default and can be disabled per module.
        modules.add(new CommandMacroModule("auto_rtp", "Auto RTP",
                "Rate-limited /rtp macro. Dry-run is enabled by default.", "rtp", 30));
        modules.add(new CommandMacroModule("auto_sell", "Auto Sell",
                "Rate-limited /sell macro. Dry-run is enabled by default.", "sell", 60, ModuleCategory.ECONOMY));
        modules.add(new CommandMacroModule("auto_spawner_sell", "Auto Spawner Sell",
                "Configurable rate-limited sell command macro. Verify the server command before disabling dry-run.", "sell", 120, ModuleCategory.ECONOMY));
        modules.add(new CommandMacroModule("auto_tpahere", "Auto TPAHere",
                "Rate-limited teleport-request macro. Edit the command field in donutsuite.json.", "tpahere player", 30));
        modules.add(new CommandMacroModule("auto_relog_method", "Auto Relog Method",
                "A configurable command macro, not a packet-level reconnect exploit. Dry-run is enabled by default.", "hub", 120));
        modules.add(new CommandMacroModule("home_method", "Home Method",
                "Configurable home command macro. Dry-run is enabled by default.", "home 1", 120));
        modules.add(new CommandMacroModule("panic_order", "Panic Order",
                "Configurable emergency order command macro. Dry-run is enabled by default.", "orders", 300));
        modules.add(new CommandMacroModule("relog", "Relog",
                "Configurable hub/rejoin command macro. Does not force-close the client connection.", "hub", 300));

        modules.add(new AutoMineModule("auto_mine", "AutoMine",
                "Holds the normal attack input while enabled. Use only where automated mining is permitted.", false));
        modules.add(new AutoMineModule("auto_sell_axe", "Auto Sell Axe",
                "Holds attack only while an axe is in the main hand. This does not run a server sell command.", true));
    }
}
