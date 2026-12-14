#!/usr/bin/env python3
"""Build factual module provenance rows from the private original-source audits.

Only names, counts, relative paths and checksums are copied into the public
ledger. Source expressions and original implementation are deliberately omitted.
Existing progress/evidence is retained by stable ID on subsequent runs.
"""
from __future__ import annotations

import argparse
import json
import re
from pathlib import Path

ALIASES = {
    "AutoAreaDigger": "area-miner", "AreaDig": "area-miner", "AutoAreaMiner": "area-miner",
    "AutoBuilder": "auto-builder", "VillagerTradeBot": "auto-villager-trade",
    "AutoTpahere": "auto-tpa-here", "AutoTpaHere": "auto-tpa-here",
    "SusChunkV2": "sus-chunk-finder-v2", "SusChunkFinderV2": "sus-chunk-finder-v2",
    "AmethystEsp": "amethyst-esp",
}
HELPERS = {"AmethystLeakScan", "AreaPreview", "BotAim", "ChunkGrowthTracker", "ChunkRegionJoiner", "DiggerWebhook", "GrowthEvidence"}
EXCLUDED = {
    "CrystalPvpBot": "Combat bot outside the utility scope.",
    "SwordPvpBot": "Combat bot outside the utility scope.",
    "FakePay": "Fabricates local payment feedback; not real economy automation.",
    "FakeStats": "Changes displayed statistics, without providing utility automation.",
    "FakeRanks": "Changes displayed ranks locally.",
    "FakeScoreboard": "Changes the local scoreboard display.",
    "GamblingRigger": "Not part of the mining, building, detection or economy utility scope.",
}
FEATURES = {
    "area-miner": [
        "original layer and pass traversal", "pathfinding and stuck recovery",
        "rotation and movement arbitration", "tool selection and inventory swaps",
        "durability repair", "food handling", "fluid and obstacle handling",
        "safe region boundaries", "leftover cleanup", "all original settings",
        "selection and path previews", "stop and disconnect input release",
    ],
    "auto-builder": [
        "original schematic parsing and block-state properties", "placement planning",
        "support and dependency analysis", "material management and restocking",
        "pathfinding and movement recovery", "server-confirmed placement tracking",
        "orientation and silent rotation hooks", "all original settings and presets",
        "schematic and route previews", "world change cleanup",
    ],
    "auto-sell": ["original menu state machine", "item selection policy", "all original settings", "acknowledged inventory changes"],
    "auto-sell-chest": ["chest retrieval state machine", "sale menu cycle", "all original settings", "container identity and acknowledgement"],
    "auto-spawner-sell": ["spawner container cycle", "menu recognition", "all original settings", "acknowledged inventory changes"],
    "auto-auction-flipper": ["auction parsing", "price evaluation", "purchase and relisting state machine", "chat receipt handling", "all original settings"],
    "special-item-buyer": ["item matching", "price limits", "purchase confirmation", "all original settings"],
    "auto-villager-trade": ["villager selection", "trade selection", "material and inventory management", "movement and recovery", "all original settings"],
}


def stable_id(simple: str) -> str:
    words = re.sub(r"([A-Z]+)([A-Z][a-z])", r"\1-\2", simple)
    words = re.sub(r"([a-z0-9])([A-Z])", r"\1-\2", words)
    return ALIASES.get(simple, words.lower())


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--corz", required=True, type=Path)
    parser.add_argument("--gooba", required=True, type=Path)
    parser.add_argument("--output", required=True, type=Path)
    args = parser.parse_args()
    previous = json.loads(args.output.read_text()) if args.output.exists() else {}
    previous_rows = {row["id"]: row for row in previous.get("modules", [])}
    rows: dict[str, dict] = {}
    helpers: list[dict] = []
    for client, path in (("Corz", args.corz), ("Gooba", args.gooba)):
        data = json.loads(path.read_text())
        modules = data.get("modules", []) if isinstance(data, dict) else data
        for module in modules:
            simple = module.get("simple") or module.get("name") or module["class"].split(".")[-1]
            origin = {"client": client, "class": module.get("class", simple), "path": module["path"],
                      "sha256": module["sha256"], "lines": module.get("lines"),
                      "setting_definitions": len(module.get("settings", []))}
            if simple in HELPERS:
                helpers.append(origin)
                continue
            name = stable_id(simple)
            row = rows.setdefault(name, {
                "id": name, "display_name": simple, "required": simple not in EXCLUDED,
                "state": "excluded" if simple in EXCLUDED else "audited", "origins": [],
                "required_features": FEATURES.get(name, ["original algorithm and supporting hooks", "all original settings"]),
                "evidence": {},
            })
            row["origins"].append(origin)
            if simple in EXCLUDED:
                row["reason"] = EXCLUDED[simple]
            if name in previous_rows:
                for key in ("state", "reason", "evidence", "required_backends", "implementation_decision"):
                    if key in previous_rows[name]:
                        row[key] = previous_rows[name][key]
    ledger = {"schema_version": 1, "target": {"minecraft": "26.3", "loader": "Fabric", "java": 25},
              "baseline_commit": "273cfbc6a67493d020742f4f54887f0587dc5929",
              "notes": ["Audited is not ported. Compiled is not behaviorally verified.",
                        "Setting counts are static definitions and can include conditional settings.",
                        "Supporting helper classes are not counted as standalone modules."],
              "modules": sorted(rows.values(), key=lambda row: row["id"]), "supporting_helpers": helpers}
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(ledger, indent=2, ensure_ascii=False) + "\n")
    print(f"Wrote {len(rows)} module rows and {len(helpers)} supporting helper entries.")


if __name__ == "__main__":
    main()
