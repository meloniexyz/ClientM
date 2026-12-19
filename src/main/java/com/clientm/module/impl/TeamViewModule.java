package com.clientm.module.impl;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.MathHelper;

import org.lwjgl.opengl.GL11;

import com.clientm.module.Category;
import com.clientm.module.Module;
import com.clientm.render.WorldLabels;
import com.clientm.setting.BoolSetting;
import com.clientm.setting.InfoSetting;
import com.clientm.setting.IntSetting;

/**
 * Team View: your teammates' names, health and distance through walls, and arrows round the crosshair for those you are
 * not facing. Only players whose name the server colours as your teammate are ever shown (see
 * {@link NametagColoursModule#relation}), and only while the server sends them, which it does for players nearby.
 */
public class TeamViewModule extends Module {

    private static final class Mate {

        EntityPlayer player;
        String label;
    }

    private static TeamViewModule instance;

    private final BoolSetting health = add(new BoolSetting("health", "Show health", true));
    private final BoolSetting distance = add(new BoolSetting("distance", "Show distance", true));
    private final BoolSetting arrows = add(new BoolSetting("arrows", "Arrows to teammates behind you", true));
    private final IntSetting size = add(new IntSetting("size", "Size %", 100, 50, 200));

    /** Worked out once a tick, drawn every frame. */
    private final List<Mate> mates = new ArrayList<>();

    public TeamViewModule() {
        super("teamview", "Team View", Category.HCF, false);
        instance = this;
        add(new InfoSetting("shown", "Teammates in view", () -> Integer.toString(mates.size())));
        add(new InfoSetting("how", "Who is a teammate", () -> "Set in Nametag Colours"));
    }

    @Override
    public String description() {
        return "Teammates' health and distance through walls";
    }

    @Override
    public void onDisable() {
        mates.clear();
    }

    @Override
    public void onTick() {
        mates.clear();
        for (Object o : mc.theWorld.playerEntities) {
            EntityPlayer p = (EntityPlayer) o;
            if (p == mc.thePlayer || p.isDead || NametagColoursModule.relation(p) != NametagColoursModule.Relation.TEAM)
                continue;
            float d = mc.thePlayer.getDistanceToEntity(p);
            // Where the ordinary nametag is in plain sight above their head, the name is not written twice
            boolean named = d < (p.isSneaking() ? 32 : 64) && !p.isInvisible() && mc.thePlayer.canEntityBeSeen(p);
            StringBuilder s = new StringBuilder(named ? "" : p.getCommandSenderName());
            if (health.value) {
                float hp = p.getHealth();
                s.append(hp > 13 ? " \u00a7a" : hp > 7 ? " \u00a7e" : " \u00a7c")
                    .append(MathHelper.ceiling_float_int(hp))
                    .append(" HP");
            }
            if (distance.value) s.append(" \u00a77")
                .append((int) d)
                .append('m');
            Mate m = new Mate();
            m.player = p;
            m.label = s.toString()
                .trim();
            mates.add(m);
        }
    }

    /** At the end of the world's drawing, every frame. */
    public static void drawWorld(float partialTicks) {
        TeamViewModule m = instance;
        if (m == null || !m.enabled || m.mates.isEmpty()) return;
        WorldLabels.begin();
        for (Mate mate : m.mates) {
            EntityPlayer p = mate.player;
            if (p.isDead || p.worldObj != mc.theWorld || mate.label.isEmpty()) continue;
            WorldLabels.label(
                mate.label,
                between(p.lastTickPosX, p.posX, partialTicks),
                between(p.lastTickPosY, p.posY, partialTicks) + p.height + 0.8,
                between(p.lastTickPosZ, p.posZ, partialTicks),
                NametagColoursModule.teamColour(),
                m.size.value / 100F);
        }
        WorldLabels.end();
    }

    private static double between(double last, double now, float partialTicks) {
        return last + (now - last) * partialTicks;
    }

    /** Round the crosshair, every frame. */
    public static void drawArrows(ScaledResolution res) {
        TeamViewModule m = instance;
        if (m == null || !m.enabled || !m.arrows.value || m.mates.isEmpty()) return;
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GL11.glEnable(GL11.GL_BLEND);
        OpenGlHelper.glBlendFunc(770, 771, 1, 0);
        for (Mate mate : m.mates) {
            EntityPlayer p = mate.player;
            if (p.isDead || p.worldObj != mc.theWorld) continue;
            double yaw = Math.toDegrees(Math.atan2(p.posZ - mc.thePlayer.posZ, p.posX - mc.thePlayer.posX)) - 90;
            float turn = MathHelper.wrapAngleTo180_float((float) yaw - RenderManager.instance.playerViewY);
            if (Math.abs(turn) < 45) continue;
            GL11.glPushMatrix();
            GL11.glTranslatef(res.getScaledWidth() / 2F, res.getScaledHeight() / 2F, 0F);
            GL11.glRotatef(turn, 0F, 0F, 1F);
            Tessellator t = Tessellator.instance;
            t.startDrawingQuads();
            t.setColorRGBA_I(NametagColoursModule.teamColour(), 220);
            t.addVertex(0, -44, 0);
            t.addVertex(-5, -35, 0);
            t.addVertex(0, -37, 0);
            t.addVertex(5, -35, 0);
            t.draw();
            GL11.glPopMatrix();
        }
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glColor4f(1F, 1F, 1F, 1F);
    }
}
