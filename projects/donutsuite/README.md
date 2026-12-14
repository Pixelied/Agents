# Donut Suite 0.2.0 (development port)
Minecraft 26.3, Java 25, Fabric. 40 registered modules. This is a partial 26.3 migration, not a byte-for-byte port of the legacy clients.

Implemented in this iteration:
- RenderPearl filled boxes, outlines, corner boxes, layered geometry glow, RGB and opacity, width, tracers, entity labels, distance labels and pulsing alpha. Entity positions are immutable tick-side snapshots.
- Searchable responsive native configuration screen, paged settings and editable text values.
- Real /sell inventory-menu automation with item whitelist/blacklist, transfer progress and confirmation; spawner sale GUI state machine modeled on Gooba.
- Experimental region miner: selected corners, top-down strip planner, reachable block raycasts, tool selection, durability/health stops and conservative same-height walking.
- Experimental schematic builder: modern .nbt, .schem and .litematic parsing, missing-block preview, hotbar material selection and ordinary supported placements.

Missing parity: original Corz custom shaders/framebuffer compositor, full Corz AutoBuilder planning and placement engine, full Gooba AutoAreaDigger/AreaDig movement, repair, bridging and recovery, complex original auction/trade, spawner dropper, chest-selling and other original modules. Existing heuristic scanners and command macros are not full original implementations. No live-server test is claimed. Original proprietary source and assets are intentionally not uploaded to this public repository.

Area miner: enter both x,y,z corners in settings. Builder: copy the schematic into donutsuite/schematics, set file name and anchor. Preview is ON by default. These experimental engines should first be tried in a disposable single-player world.
