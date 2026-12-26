package com.clientm.module.impl;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

import org.lwjgl.opengl.GL11;

import com.clientm.module.Category;
import com.clientm.module.Module;
import com.clientm.net.ApolloTeam;
import com.clientm.render.NametagLines;
import com.clientm.render.PointerShape;
import com.clientm.render.WorldLabels;
import com.clientm.setting.BoolSetting;
import com.clientm.setting.ChoiceSetting;
import com.clientm.setting.InfoSetting;
import com.clientm.setting.IntSetting;

/**
 * Team View: your teammates' names, health and distance through walls, a pointer over their heads and arrows round the
 * crosshair. Only players whose name the server colours as your teammate are ever shown (see
 * {@link NametagColoursModule#relation}), and only while the server sends them, which it does for players nearby. A
 * teammate who goes out of that range keeps a fainter arrow to where they were last seen, for {@link #REMEMBER} ms. On
 * servers with Lunar Client's plugin, the server's team list alone says who is a teammate, whatever the name colours,
 * and gives the places of the far ones too (see {@link ApolloTeam}).
 */
public class TeamViewModule extends Module {

    private static final long REMEMBER = 60_000;

    private static final class Mate {

        /** Null when the server does not send this player to you (too far away). */
        EntityPlayer player;
        /** True when the place comes from the server's team list (Lunar's plugin), not from the player in view. */
        boolean remote;
        /** The place a tick ago and now; for the far ones, the places in the server's team list. */
        double px, py, pz, x, y, z;
        long seen;
        String label = "";

        boolean live() {
            return player != null || remote;
        }
    }

    private static TeamViewModule instance;
    /** Whether the arrows were drawn with the crosshair this frame. */
    private static boolean arrowsDrawn;

    private final BoolSetting labels = add(new BoolSetting("labels", "Labels above teammates", true));
    private final BoolSetting health = add(new BoolSetting("health", "Show health", true));
    private final BoolSetting distance = add(new BoolSetting("distance", "Show distance", true));
    private final IntSetting size = add(new IntSetting("size", "Label size %", 100, 50, 200));
    private final BoolSetting pointer = add(new BoolSetting("pointer", "Pointer above teammates", true));
    private final ChoiceSetting pointerStyle = add(
        new ChoiceSetting("pointerstyle", "Pointer style", PointerShape.PIXEL.ordinal(), PointerShape.labels()));
    private final IntSetting pointerSize = add(new IntSetting("pointersize", "Pointer size %", 100, 50, 300));
    private final BoolSetting arrows = add(new BoolSetting("arrows", "Arrows round the crosshair", true));
    private final IntSetting arrowSize = add(new IntSetting("arrowsize", "Arrow size %", 100, 50, 300));

    /** By player id, so a teammate going out of range and back is the same entry. Updated once a tick. */
    private final Map<UUID, Mate> mates = new LinkedHashMap<>();
    private World world;
    private int inView;

    public TeamViewModule() {
        super("teamview", "Team View", Category.HCF, false);
        instance = this;
        add(new InfoSetting("shown", "Teammates shown", () -> Integer.toString(inView)));
        add(
            new InfoSetting(
                "lunar",
                "Team positions from server",
                () -> ApolloTeam.active() ? "Yes, at any distance" : "No, only nearby players"));
        add(
            new InfoSetting(
                "how",
                "Who is a teammate",
                () -> ApolloTeam.listed() ? "Server's team list" : "Name colour (Nametag Colours)"));
    }

    @Override
    public String description() {
        return "Teammates' health and distance through walls";
    }

    @Override
    public void onDisable() {
        mates.clear();
        inView = 0;
    }

    @Override
    public void onTick() {
        if (world != mc.theWorld) {
            // Another server or dimension: the places teammates were last seen mean nothing here
            mates.clear();
            world = mc.theWorld;
        }
        long now = Minecraft.getSystemTime();
        for (Mate m : mates.values()) {
            m.player = null;
            m.remote = false;
        }
        inView = 0;
        // Lunar's plugin: the server names the whole team, so a green name that is not on its list is not a teammate
        boolean lunar = ApolloTeam.listed();
        for (Object o : mc.theWorld.playerEntities) {
            EntityPlayer p = (EntityPlayer) o;
            if (p == mc.thePlayer || p.isDead) continue;
            UUID id = id(p);
            if (lunar ? !ApolloTeam.isTeammate(id)
                : NametagColoursModule.relation(p) != NametagColoursModule.Relation.TEAM) {
                // Here and no longer a teammate: no arrow to where they were last seen as one
                mates.remove(id);
                continue;
            }
            Mate m = mate(id);
            m.player = p;
            m.x = p.posX;
            m.y = p.posY;
            m.z = p.posZ;
            m.seen = now;
            inView++;
            float d = mc.thePlayer.getDistanceToEntity(p);
            // Always with the name: without it, the label of someone far off seems to belong to whoever stands in front
            StringBuilder s = new StringBuilder(p.getCommandSenderName());
            if (health.value) {
                float hp = p.getHealth();
                s.append(hp > 13 ? " \u00a7a" : hp > 7 ? " \u00a7e" : " \u00a7c")
                    .append(MathHelper.ceiling_float_int(hp))
                    .append(" HP");
            }
            if (distance.value) s.append(" \u00a77")
                .append((int) d)
                .append('m');
            m.label = s.toString();
        }
        // The rest of the team, wherever they are in this world
        if (lunar) for (ApolloTeam.Member t : ApolloTeam.members()
            .values()) {
                if (t.at == null || t.id.equals(id(mc.thePlayer))) continue;
                Mate m = mate(t.id);
                if (m.player != null) continue;
                boolean jump = !m.remote && now - m.seen > 1000;
                m.remote = true;
                m.px = m.x;
                m.py = m.y;
                m.pz = m.z;
                m.x = t.at[0];
                m.y = t.at[1];
                m.z = t.at[2];
                if (jump) {
                    m.px = m.x;
                    m.py = m.y;
                    m.pz = m.z;
                }
                m.seen = now;
                inView++;
                double dx = m.x - mc.thePlayer.posX, dy = m.y - mc.thePlayer.posY, dz = m.z - mc.thePlayer.posZ;
                StringBuilder s = new StringBuilder(t.name != null ? t.name : "Teammate");
                if (distance.value) s.append(" \u00a77")
                    .append((int) Math.sqrt(dx * dx + dy * dy + dz * dz))
                    .append('m');
                m.label = s.toString();
            }
        for (Iterator<Map.Entry<UUID, Mate>> it = mates.entrySet()
            .iterator(); it.hasNext();) {
            Map.Entry<UUID, Mate> e = it.next();
            Mate m = e.getValue();
            if (m.live()) continue;
            // Out of the server's team list: left the team or logged out, so no last place is kept
            boolean gone = lunar && !ApolloTeam.members()
                .containsKey(e.getKey());
            if (gone || now - m.seen > REMEMBER) it.remove();
        }
    }

    private Mate mate(UUID id) {
        Mate m = mates.get(id);
        if (m == null) mates.put(id, m = new Mate());
        return m;
    }

    private static UUID id(EntityPlayer p) {
        UUID id = p.getGameProfile()
            .getId();
        return id != null ? id
            : UUID.nameUUIDFromBytes(
                p.getCommandSenderName()
                    .getBytes());
    }

    /** At the end of the world's drawing, every frame. */
    public static void drawWorld(float partialTicks) {
        TeamViewModule m = instance;
        if (m == null || !m.enabled || m.inView == 0 || !m.labels.value && !m.pointer.value) return;
        WorldLabels.begin();
        float labelSize = m.size.value / 100F;
        for (Mate mate : m.mates.values()) {
            double x, y, z;
            EntityPlayer p = mate.player;
            if (p != null) {
                if (p.isDead || p.worldObj != mc.theWorld) continue;
                x = between(p.lastTickPosX, p.posX, partialTicks);
                y = between(p.lastTickPosY, p.posY, partialTicks) + p.height + 0.8 + NametagLines.height(p);
                z = between(p.lastTickPosZ, p.posZ, partialTicks);
            } else if (mate.remote) {
                x = between(mate.px, mate.x, partialTicks);
                y = between(mate.py, mate.y, partialTicks) + 1.8 + 0.8;
                z = between(mate.pz, mate.z, partialTicks);
            } else continue;
            boolean label = m.labels.value;
            if (label) WorldLabels.label(mate.label, x, y, z, NametagColoursModule.teamColour(), labelSize);
            if (m.pointer.value) WorldLabels.pointer(
                PointerShape.values()[m.pointerStyle.value],
                x,
                y,
                z,
                NametagColoursModule.teamColour(),
                labelSize,
                m.pointerSize.value / 100F,
                label);
        }
        WorldLabels.end();
    }

    private static double between(double last, double now, float partialTicks) {
        return last + (now - last) * partialTicks;
    }

    /** Round the crosshair, every frame. Teammates in front get an arrow too, pointing up. */
    public static void drawArrows(ScaledResolution res) {
        arrowsDrawn = true;
        TeamViewModule m = instance;
        if (m == null || !m.enabled || !m.arrows.value || m.mates.isEmpty() || mc.thePlayer == null) return;
        float k = m.arrowSize.value / 100F;
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GL11.glEnable(GL11.GL_BLEND);
        OpenGlHelper.glBlendFunc(770, 771, 1, 0);
        for (Mate mate : m.mates.values()) {
            double x = mate.x, z = mate.z;
            if (mate.player != null) {
                x = mate.player.posX;
                z = mate.player.posZ;
            }
            double yaw = Math.toDegrees(Math.atan2(z - mc.thePlayer.posZ, x - mc.thePlayer.posX)) - 90;
            float turn = MathHelper.wrapAngleTo180_float((float) yaw - RenderManager.instance.playerViewY);
            GL11.glPushMatrix();
            GL11.glTranslatef(res.getScaledWidth() / 2F, res.getScaledHeight() / 2F, 0F);
            GL11.glRotatef(turn, 0F, 0F, 1F);
            // Bigger arrows sit further out, so they never cover the crosshair
            GL11.glTranslatef(0F, -31F - 4F * k, 0F);
            GL11.glScalef(k, k, 1F);
            Tessellator t = Tessellator.instance;
            t.startDrawingQuads();
            // Out of range: fainter, pointing at where they were last seen
            t.setColorRGBA_I(NametagColoursModule.teamColour(), mate.live() ? 220 : 90);
            t.addVertex(0, -9, 0);
            t.addVertex(-5, 0, 0);
            t.addVertex(0, -2, 0);
            t.addVertex(5, 0, 0);
            t.draw();
            GL11.glPopMatrix();
        }
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glColor4f(1F, 1F, 1F, 1F);
    }

    /**
     * When a frame ends. The game skips the crosshair in some views (with the debug screen open on 1.8.9, for one), and
     * the arrows with it; those frames get them here instead.
     */
    public static void frameEnd() {
        boolean drawn = arrowsDrawn;
        arrowsDrawn = false;
        TeamViewModule m = instance;
        if (drawn || m == null || !m.enabled || !m.arrows.value || m.mates.isEmpty()) return;
        if (mc.theWorld == null || mc.thePlayer == null || mc.currentScreen != null || mc.gameSettings.hideGUI) return;
        mc.entityRenderer.setupOverlayRendering();
        drawArrows(new ScaledResolution(mc, mc.displayWidth, mc.displayHeight));
        arrowsDrawn = false;
    }
}
