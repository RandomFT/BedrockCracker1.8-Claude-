package com.cracker.schematic;

import java.io.DataInput;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/* Minimal NBT reader: compounds become maps and lists become lists. */
final class Nbt {

    private Nbt() {}

    /* The root compound of a stream. */
    static Map<?, ?> read(DataInput in) throws IOException {
        if (in.readByte() != 10) throw new IOException("Not an NBT compound");
        readString(in);
        return (Map<?, ?>) readTag(in, 10);
    }

    private static Object readTag(DataInput in, int type) throws IOException {
        switch (type) {
            case 1: return in.readByte();
            case 2: return in.readShort();
            case 3: return in.readInt();
            case 4: return in.readLong();
            case 5: return in.readFloat();
            case 6: return in.readDouble();
            case 7: {
                byte[] bytes = new byte[in.readInt()];
                in.readFully(bytes);
                return bytes;
            }
            case 8: return readString(in);
            case 9: {
                int elementType = in.readByte();
                int length = in.readInt();
                List<Object> list = new ArrayList<>();
                for (int i = 0; i < length; i++) list.add(readTag(in, elementType));
                return list;
            }
            case 10: {
                Map<String, Object> map = new LinkedHashMap<>();
                for (int inner = in.readByte(); inner != 0; inner = in.readByte()) {
                    String name = readString(in);
                    map.put(name, readTag(in, inner));
                }
                return map;
            }
            case 11: {
                int[] ints = new int[in.readInt()];
                for (int i = 0; i < ints.length; i++) ints[i] = in.readInt();
                return ints;
            }
            case 12: {
                long[] longs = new long[in.readInt()];
                for (int i = 0; i < longs.length; i++) longs[i] = in.readLong();
                return longs;
            }
            default: throw new IOException("Unknown NBT tag " + type);
        }
    }

    private static String readString(DataInput in) throws IOException {
        byte[] bytes = new byte[in.readUnsignedShort()];
        in.readFully(bytes);
        return new String(bytes, StandardCharsets.UTF_8);
    }
}
