package com.clientm.debug;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

/** Developer tool: writes messages as Lunar Client's server plugin sends them, for the tests of what reads them. */
final class ApolloMessages {

    private ApolloMessages() {}

    /** type without the "lunarclient.apollo." that all have. */
    static byte[] message(String type, byte[] value) {
        return cat(bytesField(1, ("type.googleapis.com/lunarclient.apollo." + type).getBytes()), bytesField(2, value));
    }

    static byte[] uuid(UUID id) {
        return cat(varintField(1, id.getMostSignificantBits()), varintField(2, id.getLeastSignificantBits()));
    }

    /** lines: chat JSON, the top one first. */
    static byte[] nametag(UUID player, String... lines) {
        byte[] value = bytesField(1, uuid(player));
        for (String line : lines) value = cat(value, bytesField(2, line.getBytes(StandardCharsets.UTF_8)));
        return message("nametag.v1.OverrideNametagMessage", value);
    }

    static String text(String text, String colour) {
        return "{\"text\":\"" + text + "\",\"color\":\"" + colour + "\"}";
    }

    /** A faction line as HCF servers write it, with the DTR and the mark for its state: [Name 4.04◂]. */
    static String faction(String name, String colour) {
        return "{\"text\":\"\",\"extra\":[" + text("[", "gold")
            + ","
            + text(name + " ", colour)
            + ","
            + text("4.04\u25c2", "#54fc54")
            + ","
            + text("]", "gold")
            + "]}";
    }

    static byte[] varint(long v) {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        while ((v & ~0x7FL) != 0) {
            out.write((int) (v & 0x7F) | 0x80);
            v >>>= 7;
        }
        out.write((int) v);
        return out.toByteArray();
    }

    static byte[] varintField(int n, long v) {
        return cat(varint(n << 3), varint(v));
    }

    static byte[] bytesField(int n, byte[] b) {
        return cat(varint(n << 3 | 2), varint(b.length), b);
    }

    static byte[] doubleField(int n, double d) {
        long v = Double.doubleToLongBits(d);
        byte[] b = new byte[8];
        for (int i = 0; i < 8; i++) b[i] = (byte) (v >>> (8 * i));
        return cat(varint(n << 3 | 1), b);
    }

    static byte[] cat(byte[]... parts) {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        for (byte[] p : parts) out.write(p, 0, p.length);
        return out.toByteArray();
    }
}
