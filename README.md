# ClientM

A performance-focused PvP client for Minecraft 1.7.10, built as a Forge mod on top of
[Angelica](https://github.com/GTNewHorizons/Angelica), with its own launcher.

## What is in here

| Folder | What it is |
|---|---|
| `src/` | The ClientM mod: HUD mods (FPS, CPS, coordinates, keystrokes, potion and armour status), toggle sprint, enchant glint and hit colour customisers, video presets from Potato to Fancy, and the Right Shift menu |
| `launcher/` | The ClientM launcher (Electron). It downloads Minecraft 1.7.10, Forge, Java 25, Angelica and the other mods, then starts the game with the best-measured settings |
| `mockups/` | Menu design mockups |

## Default setup

The launcher and the `runClient25` Gradle task both start the game on Java 25 with LWJGL 3 (through lwjgl3ify), with a
fixed 3 GB heap and tuned flags (generational Shenandoah, which does not stop the game to clean up memory). In benchmarks on a Ryzen 5 3600 / GTX 1660 SUPER, Java 21 matched Java 8's
average FPS with clearly higher 1% lows, and Java 25 then beat Java 21 on smoothness (2026-12-10, fight benchmark:
about 9% higher 1% lows, 40% higher 0.1% lows, same average). Angelica's experimental Vulkan renderer measured slower and is
left off.

## Building

Mod (needs a JDK; Gradle fetches the rest):

```
./gradlew build
./gradlew runClient21
```

Launcher and installer (needs Node.js; build the mod first so its jar can be bundled):

```
cd launcher
npm install
npm run dist
```

The installer is written to `launcher/dist/ClientM-Setup-<version>.exe`.

### Linux

`npm run dist:linux` (on Linux) writes `launcher/dist/ClientM-<version>-linux.AppImage` and `.deb`, for 64-bit Intel and
AMD computers. A release that Linux launchers should update to also needs `latest-linux.yml` from the same folder.

- Data is in `~/.config/ClientM` (the games in `minecraft/game` and `minecraft/game-1.8.9`).
- OpenGL is the default renderer for 1.7.10. ClientM's Vulkan renderer needs a card with Vulkan 1.3.
- 1.8.9 needs the `xrandr` program (the `.deb` brings it).
- With Feral's GameMode installed, the game runs through `gamemoderun` by itself (`CLIENTM_GAMEMODE=0`: never).
- Not on Linux: MeClipse's sound and processor encoder, High GPU priority, and keeping the game on one group of cores.

## Prism Launcher pack

Each release also has `ClientM-Prism-<version>.zip`, a ready-made instance for Prism Launcher (or MultiMC), which
handles the Microsoft sign-in itself. In Prism: Add Instance, Import, pick the zip. Then choose a Java 25 (21 also works) for the
instance under Settings > Java. The pack does not update itself; import the new zip, or replace `ClientM.jar` in the
instance's mods folder.

Build it with `npm run prism` in `launcher/` (output in `launcher/dist/`).

## Signing in

The launcher signs in with Microsoft through the device-code flow, so the password is only ever typed on Microsoft's
own page. Builds have ClientM's Azure application (client) ID in them. It
is not in this repository: set `CLIENTM_CLIENT_ID` or put it in `launcher/client-id.txt` before `npm run dist` or
`npm run dist:linux`, which stop without it. Another ID can be entered under Settings in the launcher, if Mojang has
approved it for the Minecraft API.

## Credits

The mod project is based on the GTNewHorizons ExampleMod1.7.10 template (MIT, see `LICENSE`). ClientM depends at run
time on Angelica, Hodgepodge, GTNHLib, GTNHExtLib, UniMixins and lwjgl3ify, which the launcher downloads from their
own GitHub releases. Minecraft itself is downloaded from Mojang's servers and is not included.

Motion Blur is [PolyBlur](https://github.com/Polyfrost/PolyBlur) by Polyfrost, ported to ClientM. PolyBlur is licensed
under the GNU General Public License, version 3: that covers `src/main/java/com/clientm/polyblur/` and
`src/main/resources/assets/clientm/polyblur/` (the license is in there as `LICENSE.txt`), and because the built mod
contains it, the ClientM jar as a whole is distributed under the GPL-3.0. ClientM's own source files stay under the MIT
license. The phosphor shader in PolyBlur is by TheKodeToad (Sol Client).
