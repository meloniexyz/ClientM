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
import net.minecraft.client.renderer.GlStateManager;
import net.minecraftforge.client.event.MouseEvent;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

import com.clientm.ClientM;
import com.clientm.module.impl.CoordinatesModule;
import com.clientm.module.impl.CpsModule;
import com.clientm.module.impl.FpsModule;
import com.clientm.module.impl.KeystrokesModule;
import com.clientm.module.impl.ToggleSprintModule;
import com.clientm.setting.BoolSetting;
import com.clientm.setting.IntSetting;
import com.clientm.setting.Setting;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/**
 * 1.8.9 module manager (proof of concept): registers the ported modules, ticks them, draws the HUD and keeps the same
 * clientm.json format as 1.7.10. The Right Shift menu and the HUD editor are not ported yet.
 */
public class ModuleManager {

    private final File configFile;
    private final List<Module> modules = new ArrayList<>();
    private Module[] all = new Module[0];
    private HudModule[] hud = new HudModule[0];

    /** Kept for source compatibility with the shared module classes; the HUD editor is not ported yet. */
    public boolean editing;

    public ModuleManager(File configFile) {
        this.configFile = configFile;
    }

    public void init() {
        register(new FpsModule());
        register(new CpsModule());
        register(new CoordinatesModule());
        register(new KeystrokesModule());
        register(new ToggleSprintModule());
        load();
        save();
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
    public void onMouse(MouseEvent event) {
        if (event.button < 0) return;
        for (Module m : all) if (m.enabled) m.onMouse(event.button, event.buttonstate);
    }

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (Minecraft.getMinecraft().thePlayer == null) return;
        for (Module m : all) if (m.enabled || editing) m.onTick();
    }

    @SubscribeEvent
    public void onRenderOverlay(RenderGameOverlayEvent.Post event) {
        if (event.type != RenderGameOverlayEvent.ElementType.ALL) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.gameSettings.showDebugInfo) return;
        ScaledResolution res = event.resolution;
        int sw = res.getScaledWidth();
        int sh = res.getScaledHeight();
        for (HudModule m : hud) {
            if (!m.enabled) continue;
            GlStateManager.pushMatrix();
            int x = Math.max(0, Math.min((int) (m.x * sw), sw - m.scaledWidth()));
            int y = Math.max(0, Math.min((int) (m.y * sh), sh - m.scaledHeight()));
            GlStateManager.translate(x, y, 0f);
            float scale = m.scale();
            if (scale != 1f) GlStateManager.scale(scale, scale, 1f);
            m.render(mc.fontRendererObj);
            GlStateManager.popMatrix();
        }
    }

    public void load() {
        if (!configFile.isFile()) return;
        try (Reader r = Files.newBufferedReader(configFile.toPath(), StandardCharsets.UTF_8)) {
            JsonObject root = new JsonParser().parse(r).getAsJsonObject();
            for (Module m : all) {
                if (!root.has(m.id)) continue;
                JsonObject o = root.getAsJsonObject(m.id);
                if (o.has("enabled")) m.enabled = o.get("enabled").getAsBoolean();
                if (m instanceof HudModule) {
                    HudModule h = (HudModule) m;
                    if (o.has("x")) h.x = o.get("x").getAsFloat();
                    if (o.has("y")) h.y = o.get("y").getAsFloat();
                    if (o.has("background")) h.background = o.get("background").getAsBoolean();
                }
                if (o.has("settings")) {
                    JsonObject st = o.getAsJsonObject("settings");
                    for (Setting s : m.settings) {
                        if (!st.has(s.id)) continue;
                        if (s instanceof BoolSetting) ((BoolSetting) s).value = st.get(s.id).getAsBoolean();
                        else if (s instanceof IntSetting) ((IntSetting) s).set(st.get(s.id).getAsInt());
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
                }
                o.add("settings", st);
            }
            root.add(m.id, o);
        }
        try (Writer w = Files.newBufferedWriter(configFile.toPath(), StandardCharsets.UTF_8)) {
            new GsonBuilder().setPrettyPrinting().create().toJson(root, w);
        } catch (Exception e) {
            ClientM.LOG.warn("Could not save {}", configFile, e);
        }
    }
}
