package com.clientm.module;

import java.io.File;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.settings.KeyBinding;
import net.minecraftforge.client.event.MouseEvent;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.common.MinecraftForge;

import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.GL11;

import com.clientm.ClientM;
import com.clientm.compat.PerformancePreset;
import com.clientm.gui.ClientScreen;
import com.clientm.module.impl.ArmourStatusModule;
import com.clientm.module.impl.CentredInventoryModule;
import com.clientm.module.impl.ClearGlassModule;
import com.clientm.module.impl.CoordinatesModule;
import com.clientm.module.impl.CpsModule;
import com.clientm.module.impl.FastParticlesModule;
import com.clientm.module.impl.FpsModule;
import com.clientm.module.impl.GlintModule;
import com.clientm.module.impl.HideFoliageModule;
import com.clientm.module.impl.HitColourModule;
import com.clientm.module.impl.KeystrokesModule;
import com.clientm.module.impl.LightCacheModule;
import com.clientm.module.impl.NametagCacheModule;
import com.clientm.module.impl.NoFogModule;
import com.clientm.module.impl.ParticlesModule;
import com.clientm.module.impl.PerformanceModule;
import com.clientm.module.impl.PotionStatusModule;
import com.clientm.module.impl.ScoreboardModule;
import com.clientm.module.impl.TexturedBackgroundsModule;
import com.clientm.module.impl.ToggleSprintModule;
import com.clientm.setting.BoolSetting;
import com.clientm.setting.IntSetting;
import com.clientm.setting.Setting;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import cpw.mods.fml.client.registry.ClientRegistry;
import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.InputEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

public class ModuleManager {

    private final File configFile;
    private final List<Module> modules = new ArrayList<>();
    // Plain arrays so the per-frame and per-tick loops never create iterators.
    private Module[] all = new Module[0];
    private HudModule[] hud = new HudModule[0];
    private final KeyBinding menuKey = new KeyBinding("Open ClientM menu", Keyboard.KEY_RSHIFT, "ClientM");

    /** True while the HUD editor is open: every module ticks so it has something to preview. */
    public boolean editing;
    private boolean appliedOnJoin;
    private boolean firstRun;
    /** Set by the launcher when this version has never been played. */
    private boolean newFolder = System.getenv("CLIENTM_NEW_FOLDER") != null;

    public ModuleManager(File configFile) {
        this.configFile = configFile;
    }

    public void init() {
        register(new FpsModule());
        register(new CpsModule());
        register(new CoordinatesModule());
        register(new KeystrokesModule());
        register(new PotionStatusModule());
        register(new ArmourStatusModule());
        register(new ScoreboardModule());
        register(new ToggleSprintModule());
        register(new GlintModule());
        register(new HitColourModule());
        register(new PerformanceModule());
        // #if MC189
        // $$ register(new NoFogModule());
        // $$ register(new HideFoliageModule());
        // $$ register(new TexturedBackgroundsModule());
        // $$ register(new ClearGlassModule());
        // $$ register(new CentredInventoryModule());
        // $$ register(new com.clientm.module.impl.HitFixModule());
        // $$ register(new com.clientm.module.impl.RawMouseModule());
        // $$ register(new NametagCacheModule());
        // $$ register(new LightCacheModule());
        // $$ register(new com.clientm.module.impl.FastDrawingModule());
        // $$ register(new FastParticlesModule());
        // $$ register(new com.clientm.module.impl.OldAnimationsModule());
        // #else
        // Angelica, lwjgl3ify and 1.7-only modules; 1.8.9 leaves these out.
        register(new com.clientm.module.impl.HudCachingModule());
        register(new com.clientm.module.impl.RenderScaleModule());
        register(new com.clientm.module.impl.NativePlayersModule());
        register(new com.clientm.module.impl.LazyChunksModule());
        register(new NoFogModule());
        register(new HideFoliageModule());
        register(new com.clientm.module.impl.ChunkLoadingModule());
        register(new TexturedBackgroundsModule());
        register(new ClearGlassModule());
        register(new CentredInventoryModule());
        register(new com.clientm.module.impl.FrameSubmitModule());
        register(new NametagCacheModule());
        register(new LightCacheModule());
        register(new FastParticlesModule());
        register(new ParticlesModule());
        register(new com.clientm.module.impl.BorderlessFullscreenModule());
        register(new com.clientm.module.impl.HitFixModule());
        register(new com.clientm.module.impl.CustomSkiesModule());
        register(new com.clientm.module.impl.MeClipseModule());
        // #endif
        register(new com.clientm.module.impl.CapesModule());
        register(new com.clientm.module.impl.NametagsModule());
        register(new com.clientm.module.impl.ServerInfoModule());
        register(new com.clientm.module.impl.HitMarkerModule());
        register(new com.clientm.module.impl.ZoomModule());
        register(new com.clientm.module.impl.FullbrightModule());
        register(new com.clientm.module.impl.FireHeightModule());
        register(new com.clientm.module.impl.CrosshairModule());
        register(new com.clientm.module.impl.ChatModule());
        register(new com.clientm.module.impl.MotionBlurModule());
        register(new com.clientm.module.impl.SaturationModule());
        register(new com.clientm.module.impl.HungerModule());
        register(new com.clientm.module.impl.FreelookModule());
        register(new com.clientm.module.impl.NullMoveModule());
        register(new com.clientm.module.impl.KangetsuLyricsModule());
        register(new com.clientm.module.impl.WaypointsModule());
        register(new com.clientm.module.impl.AutoTextModule());
        register(new com.clientm.module.impl.NametagColoursModule());
        register(new com.clientm.module.impl.TeamViewModule());
        load();
        ClientRegistry.registerKeyBinding(menuKey);
        FMLCommonHandler.instance()
            .bus()
            .register(this);
        MinecraftForge.EVENT_BUS.register(this);
    }

    private void register(Module m) {
        modules.add(m);
        all = modules.toArray(new Module[0]);
        List<HudModule> h = new ArrayList<>();
        for (Module x : modules) if (x instanceof HudModule) h.add((HudModule) x);
        hud = h.toArray(new HudModule[0]);
    }

    public List<Module> all() {
        return Collections.unmodifiableList(modules);
    }

    public HudModule[] hud() {
        return hud;
    }

    @SubscribeEvent
    public void onKey(InputEvent.KeyInputEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        if (menuKey.isPressed() && mc.currentScreen == null && mc.thePlayer != null) {
            mc.displayGuiScreen(new ClientScreen());
        }
    }

    @SubscribeEvent
    public void onMouse(MouseEvent event) {
        // While zoomed, the mouse wheel changes the zoom instead of the hotbar slot.
        if (event.dwheel != 0 && com.clientm.module.impl.ZoomModule.wheel(event.dwheel)) {
            event.setCanceled(true);
            return;
        }
        if (event.button < 0) return;
        for (Module m : all) if (m.enabled) m.onMouse(event.button, event.buttonstate);
    }

    @SubscribeEvent
    public void onRenderTick(TickEvent.RenderTickEvent event) {
        if (event.phase == TickEvent.Phase.END) {
            com.clientm.module.impl.TeamViewModule.frameEnd();
            return;
        }
        com.clientm.polyblur.PolyBlur.tick();
        com.clientm.render.NametagCache.frameStart();
        com.clientm.module.impl.FreelookModule.frame();
        com.clientm.module.impl.ZoomModule.frame();
    }

    private int shaderCheck;
    /** The VSync option as last sent to the Vulkan renderer (null: not yet). */
    private Boolean appliedVsync;
    /** "Make room for OBS" as last sent to the Vulkan renderer. */
    private boolean appliedObsRoom;
    private boolean shaderWarned;

    /** Calls a no-argument static method of the Vulkan renderer's gate (null on OpenGL-only launches). */
    private static Object vulkanGate(String method) {
        try {
            return Class.forName("com.clientm.vulkan.VulkanGate")
                .getMethod(method)
                .invoke(null);
        } catch (Throwable t) {
            return null;
        }
    }

    public static void chat(String text) {
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getMinecraft();
        if (mc.thePlayer != null)
            mc.thePlayer.addChatMessage(new net.minecraft.util.ChatComponentText("§cClientM §7» §f" + text));
    }

    /** On Vulkan, a shader pack picked in game only works after a restart (on OpenGL); say so once. */
    private void checkShaderPack() {
        if (shaderWarned || ++shaderCheck % 40 != 0) return;
        if (!Boolean.TRUE.equals(vulkanGate("isEngaged")) || !com.clientm.render.ScreenPass.shaderPack()) return;
        shaderWarned = true;
        chat(
            "Shader packs need OpenGL. Restart the game: ClientM will start on OpenGL while a shader pack is selected.");
    }

    /**
     * ClientM's best-performance values for Angelica, written once per game folder (a marker file remembers it, so
     * whatever the player changes afterwards is kept): no CPU render-ahead (Angelica's default of 3 lets the CPU run
     * up to three frames ahead, adding waits and input delay) and no translucency sorting (it re-sorts water and glass
     * as the camera moves, costing chunk-build time).
     */
    private void applyTunedDefaults() {
        java.io.File marker = new java.io.File(Minecraft.getMinecraft().mcDataDir, "config/.clientm-tuned-defaults-1");
        if (marker.exists()) return;
        for (Module m : all) {
            if (!m.id.equals("chunks")) continue;
            m.enabled = true;
            for (com.clientm.setting.Setting s : m.settings)
                if (s.id.equals("renderAhead")) ((com.clientm.setting.IntSetting) s).set(0);
        }
        if (com.clientm.compat.AngelicaBridge.available()) {
            boolean a = com.clientm.compat.AngelicaBridge.set("performance", "cpuRenderAheadLimit", 0);
            a |= com.clientm.compat.AngelicaBridge.set("performance", "translucencySorting", false);
            if (a) com.clientm.compat.AngelicaBridge.save();
        }
        save();
        try {
            marker.getParentFile()
                .mkdirs();
            java.nio.file.Files.write(
                marker.toPath(),
                "ClientM applied its tuned Angelica defaults here once.\n"
                    .getBytes(java.nio.charset.StandardCharsets.UTF_8));
        } catch (java.io.IOException e) {
            ClientM.LOG.warn("Could not write {}: {}", marker, e.toString());
        }
        ClientM.LOG.info("Applied ClientM's tuned Angelica defaults (render-ahead 0, translucency sorting off)");
    }

    /**
     * Second round of tuned defaults, applied once to existing installs too: HUD caching off. Its full-screen
     * composite costs more graphics card time than redrawing the HUD costs the processor (A/B on Vulkan: +4.8% average
     * FPS without it, fights even).
     */
    private void applyTunedDefaults2() {
        java.io.File marker = new java.io.File(Minecraft.getMinecraft().mcDataDir, "config/.clientm-tuned-defaults-2");
        if (marker.exists()) return;
        for (Module m : all) if (m.id.equals("hudcaching") && m.enabled) m.setEnabled(false);
        save();
        try {
            marker.getParentFile()
                .mkdirs();
            java.nio.file.Files.write(
                marker.toPath(),
                "ClientM switched HUD caching off here once (it costs FPS); you can switch it back on.\n"
                    .getBytes(java.nio.charset.StandardCharsets.UTF_8));
        } catch (java.io.IOException e) {
            ClientM.LOG.warn("Could not write {}: {}", marker, e.toString());
        }
        ClientM.LOG.info("Applied ClientM's tuned defaults 2 (HUD caching off)");
    }

    /**
     * Third round of tuned defaults, applied once to existing installs too: HUD caching back on. Once ending the frame
     * got cheaper, redrawing the HUD every frame cost more than the cache's full-screen composite (A/B in a fight at
     * 1080p, five pairs: 2,164 FPS with it, 2,033 without).
     */
    private void applyTunedDefaults3() {
        java.io.File marker = new java.io.File(Minecraft.getMinecraft().mcDataDir, "config/.clientm-tuned-defaults-3");
        if (marker.exists()) return;
        for (Module m : all) if (m.id.equals("hudcaching") && !m.enabled) m.setEnabled(true);
        save();
        try {
            marker.getParentFile()
                .mkdirs();
            java.nio.file.Files.write(
                marker.toPath(),
                "ClientM switched HUD caching on here once (it gains FPS); you can switch it off.\n"
                    .getBytes(java.nio.charset.StandardCharsets.UTF_8));
        } catch (java.io.IOException e) {
            ClientM.LOG.warn("Could not write {}: {}", marker, e.toString());
        }
        ClientM.LOG.info("Applied ClientM's tuned defaults 3 (HUD caching on)");
    }

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        com.clientm.render.Capes.tick();
        // #if MC189
        // #else
        com.clientm.render.ChunkSafetyNet.tick();
        boolean obsRoom = com.clientm.module.impl.FrameSubmitModule.makeRoomForObs();
        if (obsRoom != appliedObsRoom) {
            appliedObsRoom = obsRoom;
            vulkanGate(obsRoom ? "obsRoomOn" : "obsRoomOff");
        }
        com.clientm.module.impl.MeClipseModule.tick();
        // #endif
        boolean vsync = Minecraft.getMinecraft().gameSettings.enableVsync;
        if (appliedVsync == null || appliedVsync != vsync) {
            appliedVsync = vsync;
            vulkanGate(vsync ? "vsyncOn" : "vsyncOff");
        }
        if (firstRun) {
            // No config yet: this is the first launch, so start from the best-performance settings.
            firstRun = false;
            PerformancePreset.LOW.apply();
            save();
            newFolder = false;
        }
        // #if MC189
        // #else
        if (newFolder) {
            newFolder = false;
            // Settings came from 1.8.9 (see the launcher's settings-sync.js). Fast graphics there: fast here too.
            if (!Minecraft.getMinecraft().gameSettings.fancyGraphics) PerformancePreset.LOW.applyAngelicaOnly();
        }
        // #endif
        if (Minecraft.getMinecraft().thePlayer == null) return;
        checkShaderPack();
        for (Module m : all) {
            if (m.toggleKey == null || !m.toggleKey.key.isPressed() || Minecraft.getMinecraft().currentScreen != null)
                continue;
            m.setEnabled(!m.enabled);
            save();
            chat(m.name + (m.enabled ? " on" : " off"));
        }
        if (!appliedOnJoin) {
            // Saved settings that reach into other mods are applied once the game is fully up.
            appliedOnJoin = true;
            applyTunedDefaults();
            applyTunedDefaults2();
            applyTunedDefaults3();
            String reason = (String) vulkanGate("openGlReason");
            if (reason != null) chat(reason);
            chat(
                "Renderer: " + com.clientm.compat.RendererInfo.name()
                    + ". "
                    + com.clientm.compat.RendererInfo.explanation());
            for (Module m : all) if (m.enabled) m.onSettingsChanged();
        }
        for (Module m : all) if (m.enabled || editing) m.onTick();
        // #if MC189
        // #else
        com.clientm.module.impl.BorderlessFullscreenModule.sync();
        com.clientm.module.impl.CustomSkiesModule.sync();
        // #endif
    }

    /** Waypoints and Team View: over the finished world, under the hand and the HUD. */
    @SubscribeEvent
    public void onWorldLast(net.minecraftforge.client.event.RenderWorldLastEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.thePlayer == null || mc.gameSettings.hideGUI) return;
        com.clientm.module.impl.WaypointsModule.drawWorld();
        com.clientm.module.impl.TeamViewModule.drawWorld(event.partialTicks);
    }

    /** The crosshair is drawn every frame (outside the HUD cache): the custom crosshair and the hit marker go here. */
    @SubscribeEvent
    public void onCrosshairPre(RenderGameOverlayEvent.Pre event) {
        if (event.type != RenderGameOverlayEvent.ElementType.CROSSHAIRS) return;
        if (!com.clientm.module.impl.CrosshairModule.active()) return;
        event.setCanceled(true);
        com.clientm.module.impl.CrosshairModule.draw(event.resolution);
        com.clientm.module.impl.TeamViewModule.drawArrows(event.resolution);
        com.clientm.module.impl.HitMarkerModule.draw(event.resolution);
    }

    @SubscribeEvent
    public void onCrosshairPost(RenderGameOverlayEvent.Post event) {
        if (event.type != RenderGameOverlayEvent.ElementType.CROSSHAIRS) return;
        com.clientm.module.impl.TeamViewModule.drawArrows(event.resolution);
        com.clientm.module.impl.HitMarkerModule.draw(event.resolution);
    }

    @SubscribeEvent
    public void onFoodPost(RenderGameOverlayEvent.Post event) {
        if (event.type != RenderGameOverlayEvent.ElementType.FOOD) return;
        com.clientm.module.impl.HungerModule.afterFood(event.resolution);
    }

    @SubscribeEvent
    public void onTooltip(net.minecraftforge.event.entity.player.ItemTooltipEvent event) {
        com.clientm.module.impl.HungerModule.addTooltip(event.itemStack, event.toolTip);
    }

    @SubscribeEvent
    public void onRenderOverlay(RenderGameOverlayEvent.Post event) {
        if (event.type != RenderGameOverlayEvent.ElementType.ALL) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.gameSettings.showDebugInfo || editing) return;
        ScaledResolution res = event.resolution;
        int sw = res.getScaledWidth();
        int sh = res.getScaledHeight();
        for (HudModule m : hud) {
            if (!m.enabled) continue;
            GL11.glPushMatrix();
            // Same clamp as the editor, so a module never ends up off-screen after a resize.
            int x = Math.max(0, Math.min((int) (m.x * sw), sw - m.scaledWidth()));
            int y = Math.max(0, Math.min((int) (m.y * sh), sh - m.scaledHeight()));
            GL11.glTranslatef(x, y, 0f);
            float scale = m.scale();
            if (scale != 1f) GL11.glScalef(scale, scale, 1f);
            m.render(mc.fontRenderer);
            GL11.glPopMatrix();
        }
    }

    public void load() {
        if (!configFile.isFile()) {
            firstRun = true;
            return;
        }
        try (Reader r = Files.newBufferedReader(configFile.toPath(), StandardCharsets.UTF_8)) {
            JsonObject root = new JsonParser().parse(r)
                .getAsJsonObject();
            com.clientm.module.impl.HitFixModule.migrate(root);
            for (Module m : all) {
                if (!root.has(m.id)) continue;
                JsonObject o = root.getAsJsonObject(m.id);
                if (o.has("enabled")) m.enabled = o.get("enabled")
                    .getAsBoolean();
                if (m instanceof HudModule) {
                    HudModule h = (HudModule) m;
                    if (o.has("x")) h.x = o.get("x")
                        .getAsFloat();
                    if (o.has("y")) h.y = o.get("y")
                        .getAsFloat();
                    if (o.has("background")) h.background = o.get("background")
                        .getAsBoolean();
                }
                if (o.has("settings")) {
                    JsonObject st = o.getAsJsonObject("settings");
                    for (Setting s : m.settings) {
                        if (!st.has(s.id)) continue;
                        if (s instanceof BoolSetting) ((BoolSetting) s).value = st.get(s.id)
                            .getAsBoolean();
                        else if (s instanceof IntSetting) ((IntSetting) s).set(
                            st.get(s.id)
                                .getAsInt());
                        else if (s instanceof com.clientm.setting.TextSetting)
                            ((com.clientm.setting.TextSetting) s).value = st.get(s.id)
                                .getAsString();
                    }
                }
            }
        } catch (Exception e) {
            ClientM.LOG.warn("Could not read {}, using defaults", configFile, e);
        }
    }

    public void save() {
        JsonObject root = new JsonObject();
        for (Module m : all) {
            JsonObject o = new JsonObject();
            o.addProperty("enabled", m.enabled);
            if (m instanceof HudModule) {
                HudModule h = (HudModule) m;
                o.addProperty("x", h.x);
                o.addProperty("y", h.y);
                o.addProperty("background", h.background);
            }
            if (!m.settings.isEmpty()) {
                JsonObject st = new JsonObject();
                for (Setting s : m.settings) {
                    if (s instanceof BoolSetting) st.addProperty(s.id, ((BoolSetting) s).value);
                    else if (s instanceof IntSetting) st.addProperty(s.id, ((IntSetting) s).value);
                    else if (s instanceof com.clientm.setting.TextSetting)
                        st.addProperty(s.id, ((com.clientm.setting.TextSetting) s).value);
                }
                o.add("settings", st);
            }
            root.add(m.id, o);
        }
        try (Writer w = Files.newBufferedWriter(configFile.toPath(), StandardCharsets.UTF_8)) {
            new GsonBuilder().setPrettyPrinting()
                .create()
                .toJson(root, w);
        } catch (Exception e) {
            ClientM.LOG.warn("Could not save {}", configFile, e);
        }
    }
}
