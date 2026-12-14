"""Verify the non-sources JAR contains the actual client entrypoints and classes."""
import json
from pathlib import Path
from zipfile import ZipFile

jars = [p for p in Path("build/libs").glob("donutsuite-*.jar") if not p.name.endswith(("-sources.jar", "-dev.jar"))]
assert len(jars) == 1, f"Expected one distributable JAR, got {jars}"
with ZipFile(jars[0]) as z:
    assert z.testzip() is None
    metadata = json.loads(z.read("fabric.mod.json"))
    assert metadata["id"] == "donutsuite"
    assert metadata["depends"]["minecraft"] == "26.3"
    assert metadata["version"] == "0.2.0"
    for group in ("client", "modmenu"):
        for entry in metadata["entrypoints"][group]:
            assert entry.replace(".", "/") + ".class" in z.namelist(), entry
    for name in ("core/ModuleManager", "modules/DonutModules", "modules/BlockScannerModule",
                 "render/EspRenderer", "render/VisualSettings", "modules/EntityVisualModule", "modules/AreaDiggerPort", "modules/BuilderPort", "modules/SellMenuAutomation", "modules/SpawnerSellAutomation", "ui/DonutSuiteConfigScreen", "ui/ModuleSettingsScreen"):
        cls = z.read("com/donutsuite/" + name + ".class")
        assert cls[:4] == b"\xca\xfe\xba\xbe"
        assert int.from_bytes(cls[6:8], "big") == 69, "Expected Java 25 bytecode"
print(f"JAR metadata and Java 25 class checks passed: {jars[0]}")
