package com.clientm.debug;

import java.util.UUID;

import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityOtherPlayerMP;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.scoreboard.ScorePlayerTeam;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.MathHelper;

import com.clientm.ClientM;
import com.clientm.module.Module;
import com.clientm.net.ApolloTeam;
import com.mojang.authlib.GameProfile;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/**
 * Developer tool, CLIENTM_TEAM_TEST=1: in any world, puts pretend players round you for trying Team View and Nametag
 * Colours without a server. They exist on this client only, in scoreboard teams whose name colours are the ones HCF
 * servers use: three teammates (green) standing near, far behind and walking a circle, one that leaves and comes back
 * every 20 seconds, and an ally (blue), an enemy (red), an archer-tagged player (dark red) and a stranger whose name is
 * green although they are not on the server's team list.
 */
public final class TeamTest {

    private static final int FIRST_ID = -7300;

    private final Minecraft mc = Minecraft.getMinecraft();
    private WorldClient world;
    private int ticks;
    private double cx, cz;
    private EntityOtherPlayerMP circler, leaver;
    private double leaverX, leaverZ;

    public static boolean requested() {
        return System.getenv("CLIENTM_TEAM_TEST") != null;
    }

    @SubscribeEvent
    public void onTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (mc.theWorld == null || mc.thePlayer == null) {
            world = null;
            return;
        }
        if (world != mc.theWorld) {
            world = mc.theWorld;
            ticks = 0;
            circler = leaver = null;
        }
        ticks++;
        if (ticks == 40) spawn();
        if (circler == null) return;
        // Once round in 30 seconds, 20 blocks out, so the arrows go all the way round
        double a = ticks * Math.PI / 300;
        double x = cx + Math.cos(a) * 20, z = cz + Math.sin(a) * 20;
        float yaw = (float) Math.toDegrees(a) + 180;
        circler.setPositionAndRotation2(x, ground(x, z), z, yaw, 0F, 3);
        circler.rotationYawHead = yaw;
        // Far away, known only from a pretend Lunar team list, as a server with Lunar's plugin sends it
        double b = ticks * Math.PI / 1200;
        lunarList(cx + Math.cos(b) * 150, mc.thePlayer.posY, cz + Math.sin(b) * 150);
        // Leaves the area for 20 seconds, then is back for 20
        if (ticks % 400 == 0) {
            if (leaver != null) {
                world.removeEntityFromWorld(leaver.getEntityId());
                leaver = null;
                say("Mate_Leaver went out of range: a faint arrow stays where they were");
            } else {
                leaver = add(FIRST_ID - 3, "Mate_Leaver", leaverX, leaverZ, 12F);
                say("Mate_Leaver is back");
            }
        }
    }

    private void spawn() {
        cx = mc.thePlayer.posX;
        cz = mc.thePlayer.posZ;
        double yaw = Math.toRadians(mc.thePlayer.rotationYaw);
        // Ahead of you, and to your right, in the world
        double fx = -Math.sin(yaw), fz = Math.cos(yaw), rx = -fz, rz = fx;
        team("cmTeam", "\u00a7a");
        team("cmAlly", "\u00a79");
        team("cmEnemy", "\u00a7c");
        team("cmArcher", "\u00a74");
        join("Mate_Near", "cmTeam");
        join("Mate_Circle", "cmTeam");
        join("Mate_Far", "cmTeam");
        join("Mate_Leaver", "cmTeam");
        join("Green_Stranger", "cmTeam");
        join("Ally_Blue", "cmAlly");
        join("Enemy_Red", "cmEnemy");
        join("Archer_Tag", "cmArcher");
        add(FIRST_ID, "Mate_Near", cx + fx * 6, cz + fz * 6, 18F);
        add(FIRST_ID - 2, "Mate_Far", cx - fx * 45, cz - fz * 45, 4F);
        leaverX = cx + rx * 30;
        leaverZ = cz + rz * 30;
        leaver = add(FIRST_ID - 3, "Mate_Leaver", leaverX, leaverZ, 12F);
        add(FIRST_ID - 4, "Ally_Blue", cx + fx * 8 - rx * 4, cz + fz * 8 - rz * 4, 20F);
        add(FIRST_ID - 5, "Enemy_Red", cx + fx * 8 + rx * 4, cz + fz * 8 + rz * 4, 20F);
        add(FIRST_ID - 6, "Archer_Tag", cx + fx * 11 + rx * 7, cz + fz * 11 + rz * 7, 20F);
        add(FIRST_ID - 7, "Green_Stranger", cx + fx * 14, cz + fz * 14, 20F);
        circler = add(FIRST_ID - 1, "Mate_Circle", cx + 20, cz, 9F);
        for (Module m : ClientM.modules.all())
            if (m.id.equals("teamview") || m.id.equals("nametagcolours")) m.setEnabled(true);
        say("Team test: 4 teammates (one walks round you, one far behind you, one leaves every 20 s),");
        say("an ally, an enemy, an archer-tagged player and Green_Stranger, a green name that is not on the team list,");
        say("so Team View must not show them. Team View and Nametag Colours are on.");
        say("Mate_Lunar circles 150 blocks out, known only from a pretend Lunar team list.");
    }

    /** A team list as Lunar's server plugin sends it: Mate_Lunar far away, the others by id only, without a place. */
    private void lunarList(double x, double y, double z) {
        UUID id = UUID.nameUUIDFromBytes("ClientM test Mate_Lunar".getBytes());
        byte[] uuid = cat(varintField(1, id.getMostSignificantBits()), varintField(2, id.getLeastSignificantBits()));
        byte[] place = cat(bytesField(1, "world".getBytes()), doubleField(2, x), doubleField(3, y), doubleField(4, z));
        byte[] member = cat(
            bytesField(1, uuid),
            bytesField(2, "{\"text\":\"Mate_Lunar\",\"color\":\"green\"}".getBytes()),
            bytesField(3, varintField(1, 0xFF55FF55L)),
            bytesField(4, place));
        byte[] list = bytesField(1, member);
        for (String near : new String[] { "Mate_Near", "Mate_Circle", "Mate_Far", "Mate_Leaver" }) {
            UUID n = UUID.nameUUIDFromBytes(("ClientM test " + near).getBytes());
            byte[] nearId = cat(varintField(1, n.getMostSignificantBits()), varintField(2, n.getLeastSignificantBits()));
            list = cat(list, bytesField(1, bytesField(1, nearId)));
        }
        ApolloTeam.read(
            cat(
                bytesField(1, "type.googleapis.com/lunarclient.apollo.team.v1.UpdateTeamMembersMessage".getBytes()),
                bytesField(2, list)));
    }

    private static byte[] varint(long v) {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        while ((v & ~0x7FL) != 0) {
            out.write((int) (v & 0x7F) | 0x80);
            v >>>= 7;
        }
        out.write((int) v);
        return out.toByteArray();
    }

    private static byte[] varintField(int n, long v) {
        return cat(varint(n << 3), varint(v));
    }

    private static byte[] bytesField(int n, byte[] b) {
        return cat(varint(n << 3 | 2), varint(b.length), b);
    }

    private static byte[] doubleField(int n, double d) {
        long v = Double.doubleToLongBits(d);
        byte[] b = new byte[8];
        for (int i = 0; i < 8; i++) b[i] = (byte) (v >>> (8 * i));
        return cat(varint(n << 3 | 1), b);
    }

    private static byte[] cat(byte[]... parts) {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        for (byte[] p : parts) out.write(p, 0, p.length);
        return out.toByteArray();
    }

    private void team(String name, String prefix) {
        Scoreboard sb = world.getScoreboard();
        ScorePlayerTeam t = sb.getTeam(name);
        if (t == null) t = sb.createTeam(name);
        t.setNamePrefix(prefix);
    }

    private void join(String player, String team) {
        world.getScoreboard()
            .func_151392_a(player, team);
    }

    private EntityOtherPlayerMP add(int id, String name, double x, double z, float health) {
        GameProfile profile = new GameProfile(UUID.nameUUIDFromBytes(("ClientM test " + name).getBytes()), name);
        EntityOtherPlayerMP p = new EntityOtherPlayerMP(world, profile);
        p.setPositionAndRotation(x, ground(x, z), z, 0F, 0F);
        p.setHealth(health);
        world.addEntityToWorld(id, p);
        return p;
    }

    private double ground(double x, double z) {
        return world.getHeightValue(MathHelper.floor_double(x), MathHelper.floor_double(z));
    }

    private void say(String text) {
        mc.thePlayer.addChatMessage(new ChatComponentText("\u00a77[Team test] " + text));
    }
}
