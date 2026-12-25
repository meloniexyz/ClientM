package com.clientm.net;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.client.Minecraft;
import net.minecraft.network.PacketBuffer;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.common.network.FMLEventChannel;
import cpw.mods.fml.common.network.FMLNetworkEvent;
import cpw.mods.fml.common.network.NetworkRegistry;
import cpw.mods.fml.common.network.internal.FMLProxyPacket;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

/**
 * Team positions from HCF servers that run Lunar Client's server plugin (Apollo). Such a server finds Lunar players by
 * the plugin channel {@value #CHANNEL} they register, and sends each of them, every tick, the members of their team:
 * for those further away than it sends players to you (about 48 blocks), where they are, at any distance in the same
 * world. ClientM registers the same channel when joining a server and reads those lists, and nametags
 * ({@link ApolloNametags}); everything else on the channel is ignored.
 * <p>
 * Each message is a protobuf {@code google.protobuf.Any}: field 1 the type's name, field 2 the message. The team list
 * ({@code lunarclient.apollo.team.v1.UpdateTeamMembersMessage}) is a list of members, each with a player id (two
 * 64-bit halves), a colour, and, when far, a place (world name and x, y, z) and a name (chat JSON). The parts of a
 * member are told apart by their shape rather than by number, so a renumbering does not break them.
 */
public final class ApolloTeam {

    public static final String CHANNEL = "lunar:apollo";

    public static final class Member {

        public final UUID id;
        /** Null when the server leaves the place out: the player is near enough to be in your world already. */
        public final double[] at;
        public final String name;

        Member(UUID id, double[] at, String name) {
            this.id = id;
            this.at = at;
            this.name = name;
        }
    }

    /** Replaced whole by each list (it arrives on the network thread). */
    private static volatile Map<UUID, Member> members = Collections.emptyMap();
    private static volatile long lastList;

    private static FMLEventChannel channel;
    private static Object netHandler;

    private ApolloTeam() {}

    public static void init() {
        channel = NetworkRegistry.INSTANCE.newEventDrivenChannel(CHANNEL);
        ApolloTeam listener = new ApolloTeam();
        channel.register(listener);
        FMLCommonHandler.instance()
            .bus()
            .register(listener);
    }

    /** Your team as the server last sent it; empty on servers without Apollo. */
    public static Map<UUID, Member> members() {
        return members;
    }

    /** Whether the server has sent a team list with someone on it in the last few seconds. */
    public static boolean active() {
        return !members.isEmpty() && listed();
    }

    /**
     * Whether the server has said who is on your team in the last few seconds, even if that is nobody. The list holds
     * the near teammates too (without a place), so whoever is not on it is not a teammate in this world.
     */
    public static boolean listed() {
        return System.currentTimeMillis() - lastList < 5000;
    }

    public static boolean isTeammate(UUID id) {
        return id != null && active() && members.containsKey(id);
    }

    @SubscribeEvent
    public void onTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getMinecraft();
        Object handler = mc.theWorld == null ? null : mc.getNetHandler();
        if (handler == netHandler) return;
        // A new connection: what the last server sent is gone, and this one is told about the channel
        netHandler = handler;
        members = Collections.emptyMap();
        ApolloNametags.clear();
        lastList = 0;
        if (handler == null || mc.isSingleplayer()) return;
        ByteBuf names = Unpooled.wrappedBuffer(CHANNEL.getBytes(StandardCharsets.UTF_8));
        mc.getNetHandler()
            .addToSendQueue(new FMLProxyPacket(new PacketBuffer(names), "REGISTER").toC17Packet());
    }

    @SubscribeEvent
    public void onPacket(FMLNetworkEvent.ClientCustomPacketEvent event) {
        try {
            ByteBuf buf = event.packet.payload();
            byte[] data = new byte[buf.readableBytes()];
            buf.getBytes(buf.readerIndex(), data);
            read(data);
        } catch (RuntimeException e) {
            // Something not understood: left as it was
        }
    }

    /** One message from the channel; public for the team test. */
    public static void read(byte[] data) {
        String type = null;
        byte[] value = null;
        for (Proto.Field f : Proto.parse(data)) {
            if (f.number == 1 && f.bytes != null) type = new String(f.bytes, StandardCharsets.UTF_8);
            if (f.number == 2 && f.bytes != null) value = f.bytes;
        }
        if (type == null) return;
        if (type.contains(".nametag.")) {
            ApolloNametags.read(type, value);
            return;
        }
        if (type.endsWith(".ResetTeamMembersMessage")) {
            members = Collections.emptyMap();
            lastList = System.currentTimeMillis();
        } else if (type.endsWith(".UpdateTeamMembersMessage")) {
            Map<UUID, Member> list = new HashMap<>();
            if (value != null) for (Proto.Field f : Proto.parse(value)) {
                if (f.bytes == null) continue;
                Member m = member(f.bytes);
                if (m != null) list.put(m.id, m);
            }
            members = list;
            lastList = System.currentTimeMillis();
        }
    }

    private static Member member(byte[] data) {
        UUID id = null;
        double[] at = null;
        String name = null;
        for (Proto.Field f : Proto.parse(data)) {
            if (f.bytes == null) continue;
            if (looksLikeText(f.bytes)) {
                name = plainText(new String(f.bytes, StandardCharsets.UTF_8));
                continue;
            }
            List<Proto.Field> inner = Proto.tryParse(f.bytes);
            if (inner == null) continue;
            UUID u = uuid(inner);
            if (u != null) id = u;
            double[] p = place(inner);
            if (p != null) at = p;
        }
        return id == null ? null : new Member(id, at, name);
    }

    /** Two whole numbers (numbered 1 and 2): the two halves of an id. A colour has only one. */
    static UUID uuid(List<Proto.Field> fields) {
        long high = 0, low = 0;
        int seen = 0;
        for (Proto.Field f : fields) {
            if (f.bytes != null || f.wire == Proto.FIXED32) return null;
            if (f.number == 1) high = f.value;
            else if (f.number == 2) low = f.value;
            else return null;
            seen++;
        }
        return seen == 2 ? new UUID(high, low) : null;
    }

    /** A world name and numbers with fractions: x, y, z in the order they are numbered after the name. */
    private static double[] place(List<Proto.Field> fields) {
        int base = 1;
        boolean any = false;
        for (Proto.Field f : fields) if (f.bytes != null) base = f.number;
        double[] at = new double[3];
        for (Proto.Field f : fields) {
            if (f.wire != Proto.FIXED64) continue;
            int i = f.number - base - 1;
            if (i < 0 || i > 2) return null;
            at[i] = Double.longBitsToDouble(f.value);
            any = true;
        }
        return any ? at : null;
    }

    static boolean looksLikeText(byte[] b) {
        return b.length > 1 && (b[0] == '{' || b[0] == '"' || b[0] == '[');
    }

    /** The words of a chat JSON name, without its colours. */
    private static String plainText(String json) {
        try {
            StringBuilder out = new StringBuilder();
            text(new JsonParser().parse(json), out);
            return out.toString();
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static void text(JsonElement e, StringBuilder out) {
        if (e.isJsonPrimitive()) out.append(e.getAsString());
        else if (e.isJsonArray()) for (JsonElement x : (JsonArray) e) text(x, out);
        else if (e.isJsonObject()) {
            JsonObject o = e.getAsJsonObject();
            if (o.has("text")) out.append(
                o.get("text")
                    .getAsString());
            if (o.has("extra")) text(o.get("extra"), out);
        }
    }

    /** Just enough of the protobuf wire format to walk a message. */
    static final class Proto {

        static final int VARINT = 0, FIXED64 = 1, BYTES = 2, FIXED32 = 5;

        static final class Field {

            int number, wire;
            long value;
            byte[] bytes;
        }

        static List<Field> parse(byte[] data) {
            List<Field> out = tryParse(data);
            if (out == null) throw new IllegalArgumentException("not a protobuf message");
            return out;
        }

        /** Null when the bytes are not a well-formed message. */
        static List<Field> tryParse(byte[] data) {
            List<Field> out = new ArrayList<>();
            int[] pos = { 0 };
            while (pos[0] < data.length) {
                long key = varint(data, pos);
                if (key < 0) return null;
                Field f = new Field();
                f.number = (int) (key >>> 3);
                f.wire = (int) (key & 7);
                if (f.number <= 0) return null;
                switch (f.wire) {
                    case VARINT:
                        f.value = varint(data, pos);
                        if (pos[0] < 0) return null;
                        break;
                    case FIXED64:
                        if (pos[0] + 8 > data.length) return null;
                        for (int i = 7; i >= 0; i--) f.value = f.value << 8 | (data[pos[0] + i] & 0xFF);
                        pos[0] += 8;
                        break;
                    case FIXED32:
                        if (pos[0] + 4 > data.length) return null;
                        for (int i = 3; i >= 0; i--) f.value = f.value << 8 | (data[pos[0] + i] & 0xFF);
                        pos[0] += 4;
                        break;
                    case BYTES:
                        long n = varint(data, pos);
                        if (pos[0] < 0 || n < 0 || pos[0] + n > data.length) return null;
                        f.bytes = new byte[(int) n];
                        System.arraycopy(data, pos[0], f.bytes, 0, (int) n);
                        pos[0] += (int) n;
                        break;
                    default:
                        return null;
                }
                out.add(f);
            }
            return out;
        }

        /** Sets pos[0] to -1 when the number runs past the end. */
        private static long varint(byte[] data, int[] pos) {
            long v = 0;
            for (int shift = 0; shift < 64; shift += 7) {
                if (pos[0] < 0 || pos[0] >= data.length) {
                    pos[0] = -1;
                    return -1;
                }
                byte b = data[pos[0]++];
                v |= (long) (b & 0x7F) << shift;
                if ((b & 0x80) == 0) return v;
            }
            pos[0] = -1;
            return -1;
        }
    }
}
