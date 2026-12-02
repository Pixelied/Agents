# Vape 4.21 Minecraft 26.3 port

This branch starts from the verified 26.2 full-core build and advances it to Minecraft 26.3.

## Toolchain
- Minecraft 26.3
- Fabric Loader 0.20.1
- Fabric Loom 1.19.7
- Gradle 9.8.0
- Fabric API 0.167.0+26.3
- Java 25

## Known migration work
26.3 replaces GLFW with SDL3 for window/input management and introduces the RenderPearl backend-neutral GPU API. The original core has legacy GL11 use and cannot be considered Vulkan-compatible until those paths are migrated. The 26.2 Fabric screen uses GuiGraphicsExtractor and is already backend-neutral in principle, but it is not a complete recreation of the original click GUI.

## Acceptance gates
1. Compile all recovered core and Fabric adapters against 26.3.
2. Launch Minecraft 26.3 and verify core initialization, module enumeration and native screen.
3. Verify the same GUI/HUD path under OpenGL and Vulkan.
4. Inventory every direct GL call and migrate or explicitly gate unsupported paths.
5. Run macOS ARM64 build and Apple Silicon Vulkan runtime testing before calling the port complete.

No 26.3 or Vulkan compatibility is claimed until the corresponding CI and runtime gates pass.


The 26.3 CI runtime smoke uses Mesa Lavapipe with an Xvfb display. The workflow discovers the installed `lvp` ICD manifest dynamically and asserts the backend reported by Minecraft is Vulkan; this verifies the native HUD/screen bootstrap, not yet the original GL-dependent world renderer.

API inspection in the Ubuntu build job prints the exact mapped Minecraft 26.3 RenderPearl, texture, GUI-state and vertex-buffer signatures to CI logs for renderer migration.
