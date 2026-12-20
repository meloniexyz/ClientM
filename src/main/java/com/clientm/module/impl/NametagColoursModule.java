package com.clientm.module.impl;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.scoreboard.ScorePlayerTeam;
import net.minecraft.scoreboard.Team;

import com.clientm.module.Category;
import com.clientm.module.Module;
import com.clientm.setting.ChoiceSetting;

/**
 * Nametag Colours: teammates, allies, archer-tagged players and everyone else in colours of your choice. HCF servers
 * already colour every name for the player looking at it (through scoreboard teams); that colour says who someone is,
 * and is the only source used here. Team View goes by the same.
 */
public class NametagColoursModule extends Module {

    public enum Relation {
        TEAM,
        ALLY,
        ARCHER,
        OTHER
    }

    private static final String[] NAMES = { "Green", "Dark green", "Aqua", "Dark aqua", "Blue", "Dark blue",
        "Light purple", "Dark purple", "Red", "Dark red", "Yellow", "Gold", "White", "Gray" };
    private static final String CODES = "a2b391d5c4e6f7";
    private static final int[] RGB = { 0x55FF55, 0x00AA00, 0x55FFFF, 0x00AAAA, 0x5555FF, 0x0000AA, 0xFF55FF, 0xAA00AA,
        0xFF5555, 0xAA0000, 0xFFFF55, 0xFFAA00, 0xFFFFFF, 0xAAAAAA };

    private static NametagColoursModule instance;

    private final ChoiceSetting team = add(new ChoiceSetting("team", "Teammates", 0, NAMES));
    private final ChoiceSetting ally = add(new ChoiceSetting("ally", "Allies", 4, NAMES));
    private final ChoiceSetting archer = add(new ChoiceSetting("archer", "Archer-tagged", 10, NAMES));
    private final ChoiceSetting other = add(new ChoiceSetting("other", "Enemies (everyone else)", 8, NAMES));
    // What the server itself uses: the first choice covers the usual shades
    private final ChoiceSetting serverTeam = add(
        new ChoiceSetting("serverTeam", "Server's teammate colour", 0, with("Any green")));
    private final ChoiceSetting serverAlly = add(
        new ChoiceSetting("serverAlly", "Server's ally colour", 0, with("Any blue")));
    private final ChoiceSetting serverArcher = add(
        new ChoiceSetting("serverArcher", "Server's archer tag colour", 10, with("None")));

    public NametagColoursModule() {
        super("nametagcolours", "Nametag Colours", Category.HCF, false);
        instance = this;
    }

    @Override
    public String description() {
        return "Your own colours for team, ally, enemy and archer tag";
    }

    private static String[] with(String first) {
        String[] out = new String[NAMES.length + 1];
        out[0] = first;
        System.arraycopy(NAMES, 0, out, 1, NAMES.length);
        return out;
    }

    /** The colour the server gives this player's name ('0' to 'f'), or 0 when it gives none. */
    private static char serverColour(EntityPlayer player) {
        Team t = player.getTeam();
        if (!(t instanceof ScorePlayerTeam)) return 0;
        return lastColour(((ScorePlayerTeam) t).getColorPrefix());
    }

    private static char lastColour(String s) {
        for (int i = s.length() - 2; i >= 0; i--) {
            char c = Character.toLowerCase(s.charAt(i + 1));
            if (s.charAt(i) == '\u00a7' && "0123456789abcdef".indexOf(c) >= 0) return c;
        }
        return 0;
    }

    private static boolean matches(ChoiceSetting setting, String usual, char colour) {
        if (colour == 0) return false;
        return setting.value == 0 ? usual.indexOf(colour) >= 0 : CODES.charAt(setting.value - 1) == colour;
    }

    /** Who this player is to you, going by the server's name colour. Works with the module switched off too. */
    public static Relation relation(EntityPlayer player) {
        // Servers with Lunar's plugin say who is on your team outright
        if (com.clientm.net.ApolloTeam.isTeammate(
            player.getGameProfile()
                .getId()))
            return Relation.TEAM;
        NametagColoursModule m = instance;
        char c = serverColour(player);
        if (matches(m.serverArcher, "", c)) return Relation.ARCHER;
        if (matches(m.serverTeam, "a2", c)) return Relation.TEAM;
        if (matches(m.serverAlly, "9b31", c)) return Relation.ALLY;
        return Relation.OTHER;
    }

    /** The chosen teammate colour, 0xRRGGBB. */
    public static int teamColour() {
        return RGB[instance.team.value];
    }

    /** A nametag's text, with the player's name in the chosen colour. Prefixes and suffixes keep theirs. */
    public static String recolour(EntityLivingBase entity, String tag) {
        NametagColoursModule m = instance;
        if (m == null || !m.enabled || !(entity instanceof EntityPlayer) || entity == m.mc.thePlayer) return tag;
        Relation r = relation((EntityPlayer) entity);
        ChoiceSetting choice = r == Relation.TEAM ? m.team
            : r == Relation.ALLY ? m.ally : r == Relation.ARCHER ? m.archer : m.other;
        String colour = "\u00a7" + CODES.charAt(choice.value);
        String name = entity.getCommandSenderName();
        int at = tag.indexOf(name);
        // A nickname: the whole tag takes the colour
        if (at < 0) return colour + tag.replaceAll("\u00a7[0-9a-fA-FrR]", "");
        String before = tag.substring(0, at), after = tag.substring(at + name.length());
        char was = lastColour(before);
        return before + colour + name + "\u00a7" + (was == 0 ? 'r' : was) + after;
    }
}
