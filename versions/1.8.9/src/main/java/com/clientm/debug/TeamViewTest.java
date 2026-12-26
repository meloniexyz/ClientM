package com.clientm.debug;

import java.io.ByteArrayOutputStream;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityOtherPlayerMP;
import net.minecraft.scoreboard.ScorePlayerTeam;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.util.ScreenShotHelper;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

import com.clientm.ClientM;
import com.clientm.module.Module;
import com.clientm.module.impl.TeamViewModule;
import com.clientm.net.ApolloTeam;
import com.clientm.render.PointerShape;
import com.clientm.setting.ChoiceSetting;
import com.clientm.setting.IntSetting;
import com.clientm.setting.Setting;
import com.mojang.authlib.GameProfile;

/**
 * Developer tool, CLIENTM_TOUR=teamview with -Pclientm.smoke: who Team View shows, with pretend players that exist on
 * this client only. An enemy (red) stands close by, right in front of a far teammate and a far stranger, whose names
 * the pretend server both colours green. Logs PASS or FAIL for: name colours alone; a team list from Lunar's plugin
 * that leaves the stranger out; an empty list; no list any more; the teammate turning into an enemy. Saves
 * screenshots/teamview-colours.png and teamview-list.png, then teamview-pointer-0.png and on, one for each pointer
 * style on teammates near, further and far, and teamview-pointer-zoom.png, and quits.
 */
public final class TeamViewTest {

    private final Minecraft mc = Minecraft.getMinecraft();
    private final TeamViewModule module;
    private int ticks;

    private TeamViewTest(TeamViewModule module) {
        this.module = module;
    }

    public static void start() {
        for (Module m : ClientM.modules.all()) if (m instanceof TeamViewModule) FMLCommonHandler.instance()
            .bus()
            .register(new TeamViewTest((TeamViewModule) m));
    }

    @SubscribeEvent
    public void onTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || mc.thePlayer == null) return;
        if (mc.currentScreen != null) mc.displayGuiScreen(null);
        mc.thePlayer.rotationYaw = mc.thePlayer.prevRotationYaw = 0F;
        mc.thePlayer.rotationPitch = mc.thePlayer.prevRotationPitch = 0F;
        ticks++;
        if (ticks == 1) {
            mc.thePlayer.sendChatMessage("/kill @e[type=!Player]");
            mc.thePlayer.sendChatMessage("/fill ~-8 ~ ~5 ~8 ~8 ~60 air");
            mc.gameSettings.thirdPersonView = 0;
            team("cmTeam", "\u00a7a", "Mate_Far", "Green_Stranger");
            team("cmEnemy", "\u00a7c", "Enemy_Red");
            add(-7300, "Enemy_Red", 0.5, 5);
            add(-7301, "Mate_Far", 0, 46);
            add(-7302, "Green_Stranger", -8, 30);
            module.setEnabled(true);
        }
        // The list comes every tick, as from Lunar's plugin; the near teammate has no place in it
        if (ticks >= 60 && ticks < 100) list(member("Mate_Far", false), member("Mate_Lunar", true));
        if (ticks >= 100 && ticks < 120) list();
        if (ticks == 55) {
            check("name colours", "Green_Stranger", "Mate_Far");
            shot("teamview-colours.png");
        } else if (ticks == 95) {
            check("team list", "Mate_Far", "Mate_Lunar");
            shot("teamview-list.png");
        } else if (ticks == 115) check("empty team list");
        else if (ticks == 240) check("list stopped", "Green_Stranger", "Mate_Far");
        else if (ticks == 241) team("cmEnemy", "\u00a7c", "Mate_Far");
        else if (ticks == 245) {
            check("teammate turned enemy", "Green_Stranger");
            ClientM.LOG.info("Team View test: pointer style is {}", ((ChoiceSetting) setting("pointerstyle")).label());
            // Near, middle and far, for the pointers getting smaller with distance
            team("cmTeam", "\u00a7a", "Mate_Close", "Mate_Far");
            add(-7303, "Mate_Close", 5, 9);
        } else if (ticks >= 250) {
            int style = (ticks - 250) / 10;
            if (style == PointerShape.values().length) {
                // The last style once more, zoomed in: pointers and players grow by the same amount
                mc.gameSettings.fovSetting = 30F;
                if (ticks % 10 < 9) return;
                shot("teamview-pointer-zoom.png");
                mc.gameSettings.fovSetting = 70F;
                mc.shutdown();
            }
            else if (ticks % 10 == 0) ((IntSetting) setting("pointerstyle")).value = style;
            else if (ticks % 10 == 9) shot("teamview-pointer-" + style + ".png");
        }
    }

    private Setting setting(String id) {
        for (Setting s : module.settings) if (s.id.equals(id)) return s;
        throw new IllegalArgumentException(id);
    }

    /** Everyone Team View draws something for, by the names in their labels. */
    private void check(String what, String... expected) {
        List<String> shown = new ArrayList<>();
        try {
            Field mates = TeamViewModule.class.getDeclaredField("mates");
            mates.setAccessible(true);
            for (Object mate : ((Map<?, ?>) mates.get(module)).values()) {
                Field label = mate.getClass()
                    .getDeclaredField("label");
                label.setAccessible(true);
                shown.add(((String) label.get(mate)).split(" ")[0]);
            }
        } catch (ReflectiveOperationException e) {
            shown.add(e.toString());
        }
        Collections.sort(shown);
        boolean ok = shown.equals(java.util.Arrays.asList(expected));
        ClientM.LOG.info("Team View test: {} {}: shown {}", ok ? "PASS" : "FAIL", what, shown);
    }

    private void team(String name, String prefix, String... players) {
        Scoreboard sb = mc.theWorld.getScoreboard();
        ScorePlayerTeam t = sb.getTeam(name);
        if (t == null) t = sb.createTeam(name);
        t.setNamePrefix(prefix);
        for (String p : players) sb.addPlayerToTeam(p, name);
    }

    private void add(int id, String name, double right, double ahead) {
        EntityOtherPlayerMP p = new EntityOtherPlayerMP(mc.theWorld, new GameProfile(id(name), name));
        // Facing south: ahead is +z, right is -x
        p.setPositionAndRotation(mc.thePlayer.posX - right, mc.thePlayer.posY, mc.thePlayer.posZ + ahead, 180F, 0F);
        mc.theWorld.addEntityToWorld(id, p);
    }

    private static UUID id(String name) {
        return UUID.nameUUIDFromBytes(("ClientM test " + name).getBytes());
    }

    private void shot(String name) {
        ScreenShotHelper.saveScreenshot(mc.mcDataDir, name, mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
    }

    private byte[] member(String name, boolean far) {
        UUID id = id(name);
        byte[] uuid = cat(
            varint(1 << 3),
            varint(id.getMostSignificantBits()),
            varint(2 << 3),
            varint(id.getLeastSignificantBits()));
        if (!far) return field(1, uuid);
        byte[] place = cat(
            field(1, "world".getBytes()),
            number(2, mc.thePlayer.posX - 40),
            number(3, mc.thePlayer.posY),
            number(4, mc.thePlayer.posZ + 150));
        return cat(field(1, uuid), field(2, ("{\"text\":\"" + name + "\"}").getBytes()), field(4, place));
    }

    private static void list(byte[]... members) {
        byte[] all = {};
        for (byte[] m : members) all = cat(all, field(1, m));
        String type = "type.googleapis.com/lunarclient.apollo.team.v1.UpdateTeamMembersMessage";
        ApolloTeam.read(cat(field(1, type.getBytes()), field(2, all)));
    }

    private static byte[] field(int n, byte[] b) {
        return cat(varint(n << 3 | 2), varint(b.length), b);
    }

    private static byte[] number(int n, double d) {
        long v = Long.reverseBytes(Double.doubleToLongBits(d));
        return cat(varint(n << 3 | 1), java.nio.ByteBuffer.allocate(8).putLong(v).array());
    }

    private static byte[] varint(long v) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (; (v & ~0x7FL) != 0; v >>>= 7) out.write((int) (v & 0x7F) | 0x80);
        out.write((int) v);
        return out.toByteArray();
    }

    private static byte[] cat(byte[]... parts) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (byte[] p : parts) out.write(p, 0, p.length);
        return out.toByteArray();
    }
}
