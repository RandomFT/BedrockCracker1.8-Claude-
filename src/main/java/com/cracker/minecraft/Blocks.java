package com.cracker.minecraft;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/* What the program needs to know about blocks. */
public final class Blocks {

    public static final int HOPPER = 154;

    /* Blocks that keep a tile entity (the ITileEntityProvider blocks of 1.7 and 1.8). */
    private static final Set<Integer> TILE_ENTITY_BLOCKS = Set.of(23, 25, 36, 52, 54, 61, 62, 63, 68, 84, 116, 117,
            119, 130, 137, 138, 140, 144, 146, 149, 150, 151, 154, 158, 176, 177, 178);

    private static int[] properties;

    private Blocks() {}

    public static boolean hasTileEntity(int id) {
        return TILE_ENTITY_BLOCKS.contains(id);
    }

    /*
     * 1.8.8 block properties from blocks18.txt, indexed by id << 4 | data.
     * The lowest byte is the light opacity; see MobSpawning18 for the rest.
     */
    public static synchronized int[] properties18() {

        if (properties == null) {

            List<Integer> values = new ArrayList<>(198 * 16);

            try (InputStream stream = Blocks.class.getResourceAsStream("/blocks18.txt")) {

                if (stream == null) throw new IllegalStateException("blocks18.txt is missing from the resources");

                BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.US_ASCII));

                for (String line = reader.readLine(); line != null; line = reader.readLine()) {
                    if (line.isBlank() || line.startsWith("#")) continue;
                    for (String value : line.split(",")) values.add(Integer.parseInt(value.trim()));
                }

            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }

            properties = values.stream().mapToInt(Integer::intValue).toArray();
        }

        return properties;
    }

    /* Whether the block raises the 1.8 heightmap. */
    public static boolean blocksLight18(int id, int data) {
        int[] table = properties18();
        int state = id << 4 | data;
        return state < table.length && (table[state] & 255) != 0;
    }
}
