package com.clientm.module.impl;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import com.clientm.module.Category;
import com.clientm.module.Module;
import com.kangetsulyrics.KangetsuLyrics;
import com.kangetsulyrics.LyricsSettings;
import com.kangetsulyrics.setting.ActionSetting;
import com.kangetsulyrics.setting.Setting;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/**
 * 観月 Lyrics in the Right Shift menu, next to every other feature. The switch is the mod's own on/off switch, and
 * its page shows all of the mod's settings, drawn in ClientM's style by {@link com.clientm.gui.ClientScreen}, in the
 * same sections the mod's own menu had.
 *
 * <p>
 * The mod keeps its own settings file, so it stays the one that decides: this entry only shows and changes it.
 */
public class KangetsuLyricsModule extends Module {

    public KangetsuLyricsModule() {
        // ClientM's menu font has no Japanese, so the entry uses the mod's plain name
        super("kangetsulyrics", "Kangetsu Lyrics", Category.VISUAL, true);
        FMLCommonHandler.instance()
            .bus()
            .register(this);
    }

    @Override
    public String description() {
        return "Synced lyrics placed in the world, and the song's moving cover as the sky";
    }

    @Override
    public void onEnable() {
        apply(true);
    }

    @Override
    public void onDisable() {
        apply(false);
    }

    private static void apply(boolean on) {
        if (KangetsuLyrics.SETTINGS == null || KangetsuLyrics.SETTINGS.isEnabled() == on) return;
        KangetsuLyrics.SETTINGS.setEnabled(on);
        KangetsuLyrics.SETTINGS.save();
    }

    /** Follows the mod's own switch, in case something else flips it. */
    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || KangetsuLyrics.SETTINGS == null) return;
        boolean on = KangetsuLyrics.SETTINGS.isEnabled();
        if (enabled != on) enabled = on;
    }

    /**
     * What the page shows, top to bottom: a {@code String} is a section heading, anything else one of the mod's
     * settings. The sections are the pages of the mod's own menu, in the same order, with Reset at the very bottom.
     */
    public static List<Object> layout() {
        LyricsSettings s = KangetsuLyrics.SETTINGS;
        List<Object> rows = new ArrayList<>();
        if (s == null) return rows;
        rows.add("Lyrics");
        add(
            rows,
            action(s, "Status"),
            action(s, "Demo"),
            s.preset,
            s.source,
            s.plainLyrics,
            s.debug,
            action(s, "Copy debug"));
        rows.add("Animation");
        add(
            rows,
            s.style,
            s.intensity,
            s.lyricFont,
            s.maxWords,
            s.linger,
            s.size,
            s.offset,
            s.beatPulse,
            s.titleCard,
            s.nextLine,
            s.smoothFont);
        rows.add("Placement");
        add(
            rows,
            s.follow,
            s.battle,
            s.distance,
            s.smartPlace,
            s.keepUp,
            s.moveWith,
            s.moveSpeed,
            s.faceYou,
            s.floor,
            s.seeThrough,
            s.orbit,
            s.orbitSpeed,
            s.cloudStyle,
            s.cloudDrift,
            s.cloudTint);
        rows.add("Colours and effects");
        add(
            rows,
            s.colorMode,
            s.color,
            s.color2,
            s.glow,
            s.chroma,
            s.sparkles,
            s.impact,
            s.beatZoom,
            s.readable,
            s.albumRain,
            s.topBar,
            s.cinematic,
            s.shaderMode);
        rows.add("Sky animation");
        add(
            rows,
            s.skyLyrics,
            s.skyLyricsSize,
            s.skyLyricsDistance,
            s.skyLyricsHeight,
            s.skyLyricsShadow,
            s.skyLyricsFont,
            s.skyOn,
            s.skyMode,
            s.skyOnlyPlaying,
            s.skyStrength,
            s.skySpeed,
            s.skyQuality,
            s.skyDims,
            s.skyColors,
            s.skyColor1,
            s.skyColor2,
            s.skyColor3,
            s.skyHue,
            s.skyVibrance,
            s.skyContrast,
            s.skyBrightness,
            s.skyBlacks);
        rows.add("Spotify");
        add(rows, action(s, "Client ID"), action(s, "Login"));
        rows.add("");
        add(rows, action(s, "Reset"));
        return rows;
    }

    private static void add(List<Object> rows, Setting<?>... settings) {
        for (Setting<?> x : Arrays.asList(settings)) if (x != null) rows.add(x);
    }

    private static ActionSetting action(LyricsSettings s, String name) {
        for (Setting<?> x : s.settings) if (x instanceof ActionSetting && x.name.equals(name)) return (ActionSetting) x;
        return null;
    }
}
