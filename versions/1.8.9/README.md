# ClientM for 1.8.9 (proof of concept)

Forge 1.8.9 (11.15.1.2318) build of ClientM, using Essential's Loom fork with MCP `stable_22` mappings. 1.8.9 Forge
runs on Java 8 with LWJGL 2; Gradle fetches a Java 8 toolchain itself.

The module and setting classes (`Module`, `HudModule`, `Category`, `setting/*`) are compiled from the 1.7.10
project's `src/main/java`, so both versions share one copy (see the `keep` list in `build.gradle.kts`). This folder
holds only what differs: the `@Mod` class, the module manager (Forge 1.8 event packages, `GlStateManager`) and the
ported modules.

Ported so far: FPS, CPS, Coordinates, Keystrokes, Toggle Sprint. Not yet: the Right Shift menu and HUD editor,
mixins, and the rest of the modules.

```
./gradlew build                        # jar in build/libs
./gradlew runClient                    # dev client
./gradlew runClient -Pclientm.smoke    # opens a test world, saves run/screenshots/clientm-smoke.png, quits
```
