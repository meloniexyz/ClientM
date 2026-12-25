package com.clientm.debug;

import java.util.UUID;

import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityOtherPlayerMP;
import net.minecraft.network.PacketBuffer;
import net.minecraft.network.play.server.S3FPacketCustomPayload;
import net.minecraft.scoreboard.IScoreObjectiveCriteria;
import net.minecraft.scoreboard.ScoreObjective;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.util.ScreenShotHelper;

import com.clientm.ClientM;
import com.clientm.module.Module;
import com.clientm.net.ApolloNametags;
import com.clientm.net.ApolloTeam;
import com.mojang.authlib.GameProfile;

import io.netty.buffer.Unpooled;

/**
 * Debug only, CLIENTM_TOUR=nametags with the smoke test: pretend players whose nametags the test world's own server
 * sends over Lunar's plugin channel, as an HCF server does. Saves pictures of them standing (also through a wall),
 * with a score under the name, with Nametag Colours, and after a reset; logs PASS or FAIL for what was read.
 */
final class NametagsTest {

    private static final String[] NAMES = { "Plain", "Enemy", "Sneaky", "Hidden", "Walled", "Three_Lines" };
    private static final EntityOtherPlayerMP[] PLAYERS = new EntityOtherPlayerMP[NAMES.length];
    private static int t = -1;

    private NametagsTest() {}

    static void start() {
        t = 0;
    }

    static boolean running() {
        return t >= 0;
    }

    static void tick(Minecraft mc) {
        mc.thePlayer.rotationYaw = mc.thePlayer.prevRotationYaw = 0F;
        mc.thePlayer.rotationPitch = mc.thePlayer.prevRotationPitch = 0F;
        t++;
        mc.ingameGUI.getChatGUI().clearChatMessages();
        if (t == 1) {
            mc.thePlayer.sendChatMessage("/kill @e[type=Zombie]");
            mc.thePlayer.sendChatMessage("/fill ~-4 ~ ~5 ~-4 ~3 ~5 stone");
            mc.gameSettings.hideGUI = false;
            for (int i = 0; i < NAMES.length; i++) PLAYERS[i] = add(mc, i);
            PLAYERS[2].setSneaking(true);
        } else if (t == 5) {
            send(mc, ApolloMessages.nametag(id(1), ApolloMessages.faction("Valigma", "yellow"), ApolloMessages.text(NAMES[1], "yellow")));
            send(mc, ApolloMessages.nametag(id(2), ApolloMessages.faction("Romans", "blue"), ApolloMessages.text(NAMES[2], "blue")));
            send(mc, ApolloMessages.nametag(id(3)));
            send(mc, ApolloMessages.nametag(id(4), ApolloMessages.faction("Vikings", "green"), ApolloMessages.text(NAMES[4], "green")));
            send(mc, ApolloMessages.nametag(id(5), ApolloMessages.text("Top", "gold"), ApolloMessages.text("Middle", "gray"), ApolloMessages.text(NAMES[5], "white")));
        } else if (t == 40) {
            check("no lines unless sent", ApolloNametags.lines(PLAYERS[0]) == null);
            String[] lines = ApolloNametags.lines(PLAYERS[1]);
            check(
                "faction over name, in order and coloured: " + java.util.Arrays.toString(lines),
                lines != null && lines.length == 2
                    && lines[0].equals("\u00a76[\u00a7eValigma \u00a7a4.04\u25c2\u00a76]")
                    && lines[1].equals("\u00a7eEnemy"));
            check("empty list hides the nametag", ApolloNametags.lines(PLAYERS[3]) != null && ApolloNametags.lines(PLAYERS[3]).length == 0);
            shot(mc, "clientm-nametags-standing.png");
            Scoreboard sb = mc.theWorld.getScoreboard();
            ScoreObjective health = sb.addScoreObjective("cmHealth", IScoreObjectiveCriteria.DUMMY);
            health.setDisplayName("HP");
            sb.setObjectiveInDisplaySlot(2, health);
            for (String n : NAMES) sb.getValueFromObjective(n, health).setScorePoints(20);
        } else if (t == 60) {
            shot(mc, "clientm-nametags-score.png");
            mc.theWorld.getScoreboard().setObjectiveInDisplaySlot(2, null);
            colours(true);
        } else if (t == 80) {
            shot(mc, "clientm-nametags-colours.png");
            colours(false);
            // Moving within a server keeps the nametags; moving and hearing a server name itself is another server
            ApolloNametags.serverNamed();
            check("kept when the server only names itself", ApolloNametags.lines(PLAYERS[1]) != null);
            ApolloNametags.movedWorld();
            check("kept on a change of world", ApolloNametags.lines(PLAYERS[1]) != null);
            send(mc, ApolloMessages.message("nametag.v1.ResetNametagMessage", ApolloMessages.bytesField(1, ApolloMessages.uuid(id(1)))));
        } else if (t == 100) {
            check("reset of one player", ApolloNametags.lines(PLAYERS[1]) == null && ApolloNametags.lines(PLAYERS[2]) != null);
            shot(mc, "clientm-nametags-reset.png");
            ApolloNametags.serverNamed();
            check("cleared on another server", ApolloNametags.lines(PLAYERS[2]) == null);
            ClientM.LOG.info("Nametags test: done");
            mc.shutdown();
        }
    }

    private static void colours(boolean on) {
        for (Module m : ClientM.modules.all()) if (m.id.equals("nametagcolours")) m.setEnabled(on);
    }

    private static UUID id(int i) {
        return UUID.nameUUIDFromBytes(("ClientM nametag " + NAMES[i]).getBytes());
    }

    private static EntityOtherPlayerMP add(Minecraft mc, int i) {
        EntityOtherPlayerMP p = new EntityOtherPlayerMP(mc.theWorld, new GameProfile(id(i), NAMES[i]));
        p.setPositionAndRotation(mc.thePlayer.posX + 5 - i * 2.2, mc.thePlayer.posY, mc.thePlayer.posZ + 6, 180F, 0F);
        p.rotationYawHead = p.prevRotationYawHead = 180F;
        mc.theWorld.addEntityToWorld(-7400 - i, p);
        return p;
    }

    /** From the test world's server to this client, on the real channel. */
    private static void send(Minecraft mc, byte[] message) {
        mc.getIntegratedServer().getConfigurationManager().getPlayerByUUID(mc.thePlayer.getUniqueID()).playerNetServerHandler
            .sendPacket(new S3FPacketCustomPayload(ApolloTeam.CHANNEL, new PacketBuffer(Unpooled.wrappedBuffer(message))));
    }

    private static void check(String what, boolean ok) {
        ClientM.LOG.info("Nametags test: {} {}", ok ? "PASS" : "FAIL", what);
    }

    private static void shot(Minecraft mc, String name) {
        ScreenShotHelper.saveScreenshot(mc.mcDataDir, name, mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
    }
}
