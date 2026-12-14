#!/usr/bin/env python3
"""Validate a source-port ledger without equating compilation with feature parity.

The ledger contains provenance and evidence references, never upstream source.
Development builds may report unfinished rows. Release qualification requires all
required capabilities to have source, build, and behavioral evidence for the same
source revision. A test is not accepted merely because a module registered.
"""
from __future__ import annotations

import argparse
import hashlib
import json
from pathlib import Path

STATES = {"audited", "migrating", "compiled", "verified", "blocked", "excluded"}


def validate(ledger: dict, root: Path, release: bool = False) -> list[str]:
    errors: list[str] = []
    if ledger.get("schema_version") != 1:
        errors.append("unsupported ledger schema")
    identifiers: set[str] = set()
    for row in ledger.get("modules", []):
        name = row.get("id", "<missing>")
        if name in identifiers:
            errors.append(f"{name}: duplicate module ID")
        identifiers.add(name)
        state = row.get("state")
        if state not in STATES:
            errors.append(f"{name}: invalid state {state!r}")
        if not row.get("origins"):
            errors.append(f"{name}: no original source provenance")
        for origin in row.get("origins", []):
            digest = origin.get("sha256", "")
            if len(digest) != 64 or any(c not in "0123456789abcdef" for c in digest):
                errors.append(f"{name}: invalid original source checksum")
            if not origin.get("path") or not origin.get("client"):
                errors.append(f"{name}: incomplete original source identity")
        if state in {"blocked", "excluded"} and not row.get("reason"):
            errors.append(f"{name}: {state} requires an explicit reason")
        evidence = row.get("evidence", {})
        if state in {"compiled", "verified"}:
            if not evidence.get("build") or not evidence.get("port_revision"):
                errors.append(f"{name}: compilation lacks build/revision evidence")
        if state == "verified":
            if not evidence.get("source_review") or not evidence.get("behavior_tests"):
                errors.append(f"{name}: verified requires source review and behavior tests")
            missing = set(row.get("required_features", [])) - set(evidence.get("verified_features", []))
            if missing:
                errors.append(f"{name}: unverified features: {', '.join(sorted(missing))}")
            for backend in row.get("required_backends", []):
                if not evidence.get("render_tests", {}).get(backend):
                    errors.append(f"{name}: no {backend} render evidence")
        for artifact in evidence.get("artifacts", []):
            path = (root / artifact["path"]).resolve()
            if not path.is_relative_to(root.resolve()):
                errors.append(f"{name}: evidence path escapes project")
            elif not path.is_file():
                errors.append(f"{name}: missing evidence artifact {artifact['path']}")
            elif hashlib.sha256(path.read_bytes()).hexdigest() != artifact.get("sha256"):
                errors.append(f"{name}: evidence checksum mismatch for {artifact['path']}")
        if release and row.get("required", True) and state != "verified":
            errors.append(f"{name}: required module is {state}, not verified")
    if not identifiers:
        errors.append("empty module ledger")
    return errors


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("ledger", type=Path)
    parser.add_argument("--release", action="store_true")
    args = parser.parse_args()
    ledger = json.loads(args.ledger.read_text(encoding="utf-8"))
    errors = validate(ledger, args.ledger.parent.parent, args.release)
    if errors:
        for error in errors:
            print(error)
        return 1
    rows = ledger["modules"]
    counts = {state: sum(row["state"] == state for row in rows) for state in sorted(STATES)}
    print(json.dumps({"ledger_valid": True, "release_qualified": args.release, "counts": counts}, indent=2))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
