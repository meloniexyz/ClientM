# ClientM for 1.8.9

Forge 1.8.9 (11.15.1.2318) build of ClientM and 観月 Lyrics, using Essential's Loom fork with MCP `stable_22` mappings.
1.8.9 Forge runs on Java 8 with LWJGL 2; Gradle fetches a Java 8 toolchain itself. The jar carries Mixin 0.7.11 and
starts it through its tweaker (Forge 1.8.9 has no Mixin of its own).

## How the two versions share code

Everything in the 1.7.10 project's `src/main` is compiled here too. This folder only holds:

- files that replace a shared one (same path under `src/main` wins), and the paths listed in `notShared` in
  `build.gradle.kts` (1.7-only code: its mixins, Angelica/lwjgl3ify/MCPatcher modules, the screenshot tour);
- `com/clientm/mixins`: the 1.8.9 mixins;
- `com/clientm/compat` and `com/kangetsulyrics/port`: small 1.8.9 stand-ins the shared code calls (`LegacyTessellator`
  for the 1.7 Tessellator API, `GlSync` for OpenGL state, `Worlds` for world lookups by x/y/z).

Before compiling, the shared sources go through a small preprocessor (`preprocessShared` in `build.gradle.kts`):

- renames for things that only changed name (`cpw.mods.fml` to `net.minecraftforge.fml`, `fontRenderer` to
  `fontRendererObj`, and so on);
- version blocks, for the few places that really differ. 1.7.10 compiles the `else` part and sees the 1.8.9 lines as
  comments:

  ```java
  //#if MC189
  //$$ itemRender.renderItemAndEffectIntoGUI(stack, x, y);
  //#else
  itemRender.renderItemAndEffectIntoGUI(font, mc.getTextureManager(), stack, x, y);
  //#endif
  ```

## Not on 1.8.9 (yet)

- Vulkan renderer, HUD caching, lazy chunks, chunk loading, frame submit, custom skies, borderless fullscreen: these
  drive Angelica, lwjgl3ify or MCPatcher, which are 1.7.10 only.
- Hit Fix G's v1: 1.8 already handles packets every frame. The menu lists it as already in the game.
- Hit Fix K3's Network Thread (`PlayerMoves`): the menu lists it as only on 1.7.10.

## Only on 1.8.9

- 1.7 Animations (`OldAnimationsModule`, `OldItemTransforms`, the `*_OldAnimations` mixins): block hitting, held item
  positions, item switching, sneaking camera, hurt tilt and armour flash as in 1.7.10. Visual only: it sends no packets, so mining
  while using an item and hits during 1.8's miss delay stay as they are in 1.8.
- Hit Fix v2 (`MixinMinecraft_HitDelay`): a missed click no longer blocks the next ones for up to 10 ticks.
- Hit Fix v3 (`MixinEntityLivingBase_AimDelay`): clicks are checked against where you look now. 1.8 used the head's yaw from the last
  tick for left and right; 1.7 has no such delay.
- Hit Fix v4 and v5 (`FreshAim`, `HotkeyOrder`) are in the shared code and work on both versions.
- Hit Fix K1 to K3 (`FramePackets`) are shared too; `MixinMinecraft_FramePackets` runs the game's scheduled tasks, which on 1.8.9 are
  the packets, and `WorldSwap` keeps a world change out of the middle of a frame.
- Raw Mouse Input (`RawMouse`, `MixinMouseHelper_RawMouse`): mouse movement from Windows' raw input through JInput, on
  Linux from the X server (`XRawMouse`). Off by default. On 1.7.10 lwjgl3ify reads the mouse this way already.
- Modern key handling (`MixinKeyBinding_Modern`, `MixinMinecraft_HeldKeys`): one key can trigger several actions, and
  keys still held when a screen closes keep working. 1.7.10 gets both from Hodgepodge.

## Building and testing

```
./gradlew build                        # jar in build/libs (the launcher's copy-mod script bundles it)
./gradlew runClient                    # dev client
./gradlew runClient -Pclientm.smoke    # title screen, a test world (HUD, glint, nametag, chat), third person, the
                                       # ClientM menu: screenshots in run/screenshots, then it quits
CLIENTM_TOUR=effects ./gradlew runClient -Pclientm.smoke
                                       # Motion Blur, Hunger Saturation, Color Saturation, Freelook, Zoom, Null Move: pictures and a
                                       # pass/fail report in the log (1.7.10: CLIENTM_TOUR=effects, runClient25)
CLIENTM_TOUR=animations ./gradlew runClient -Pclientm.smoke
                                       # 1.7 Animations: held items and poses, each with the module off and on
CLIENTM_TOUR=aim ./gradlew runClient -Pclientm.smoke
                                       # Hit Fix v3: turns and clicks between ticks, counts the hits the server gets
CLIENTM_TOUR=benchfirst ./gradlew runClient -Pclientm.smoke -Pclientm.bench
                                       # how long the game stops when something is seen for the first time; run it twice,
                                       # the first run notes down what the second loads ahead (CLIENTM_CLASSES=0: never)
CLIENTM_TOUR=benchfight ./gradlew runClient -Pclientm.smoke -Pclientm.bench
                                       # FPS in a fight; CLIENTM_FIGHT_PLAYERS=40 for a crowd, CLIENTM_NAMETAG_CACHE=0
                                       # for nametags the usual way
CLIENTM_TOUR=nametags ./gradlew runClient -Pclientm.smoke
                                       # nametags with a faction line, sent the way Lunar's server plugin does
CLIENTM_TOUR=fullbright ./gradlew runClient -Pclientm.smoke
                                       # Fullbright: a closed room at night off, at 100% and 50%, and off again
                                       # (1.7.10: CLIENTM_TOUR=fullbright, runClient25)
CLIENTM_TOUR=fireheight ./gradlew runClient -Pclientm.smoke
                                       # Fire Height: the fire over the screen off, at 100%, 60%, 0% and 160%
                                       # (1.7.10: CLIENTM_TOUR=fireheight, runClient)
```
