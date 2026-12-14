# Donut Suite 26.3

Standalone Fabric client-side source project. Requires Minecraft 26.3, Java 25, Fabric Loader 0.20.1, and Fabric API 0.169.4+26.3. Optional Mod Menu 21.0.3. Right Shift opens the configuration screen. Settings are saved to config/donutsuite.json. Command macros default to dry run.

This is the initial source port, not the original clients. No original client archives are included. Scanner modules only inspect client-known world data; they cannot reveal data withheld by the server. Complex original auction GUI, chest-selling, pathfinding, schematic and other automation systems are not implemented in this initial port.

CI builds with Gradle 9.8.2 and Java 25, then verifies the resulting JAR. A successful build does not by itself establish in-game functionality.
