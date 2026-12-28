package com.cracker.schematic;

import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;
import java.util.zip.InflaterInputStream;

import com.cracker.exception.AppException;
import com.cracker.minecraft.Blocks;
import com.cracker.minecraft.Minecraft;
import com.cracker.schematic.Schematic.SchematicData;
import com.cracker.schematic.Schematic.TileEntity;
import com.cracker.translation.ErrorKey;
import com.cracker.translation.OperationKey;

/*
 * Reads the 15x15 chunks around the control chunk straight from a saved world (Anvil, 1.2 to 1.12),
 * so that no mod or editor is needed to make a schematic.
 *
 * Besides the blocks, the world has what a schematic loses: the heightmap the game will load,
 * and the order of the tile entities of every chunk.
 */
public final class WorldReader {

    private static final int CHUNKS = 2 * Minecraft.MAX_SPAWNING_CHUNK_DISTANCE + 1;
    private static final int SIDE = CHUNKS * Minecraft.CHUNK_SIDE_LENGTH;
    private static final int HEIGHT = 256;

    private WorldReader() {}

    /* The folder with the End region files, given the world folder, its DIM1 folder or the region folder itself. */
    static File findEndRegions(File folder) throws AppException {

        File[] candidates = {
                new File(folder, "DIM1" + File.separator + "region"),
                folder.getName().equals("DIM1") ? new File(folder, "region") : null,
                folder.getName().equals("region") && folder.getParentFile() != null
                        && folder.getParentFile().getName().equals("DIM1") ? folder : null
        };

        for (File candidate : candidates) {
            if (candidate != null && candidate.isDirectory()) return candidate;
        }

        throw new AppException(OperationKey.READ_WORLD, ErrorKey.NO_END_REGIONS, folder);
    }

    public static SchematicData load(File folder, int controlChunkX, int controlChunkZ) throws AppException {

        File regions = findEndRegions(folder);

        byte[] blocks = new byte[SIDE * SIDE * HEIGHT];
        byte[] data = new byte[SIDE * SIDE * HEIGHT];
        int[] heights = new int[SIDE * SIDE];
        List<TileEntity> tileEntities = new ArrayList<>();
        List<String> missing = new ArrayList<>();

        try {

            for (int dx = 0; dx < CHUNKS; dx++) {
                for (int dz = 0; dz < CHUNKS; dz++) {

                    int chunkX = controlChunkX - Minecraft.MAX_SPAWNING_CHUNK_DISTANCE + dx;
                    int chunkZ = controlChunkZ - Minecraft.MAX_SPAWNING_CHUNK_DISTANCE + dz;

                    Map<?, ?> level = readChunk(regions, chunkX, chunkZ);

                    if (level == null) {
                        missing.add(chunkX + " " + chunkZ);
                        continue;
                    }

                    int baseX = dx * Minecraft.CHUNK_SIDE_LENGTH;
                    int baseZ = dz * Minecraft.CHUNK_SIDE_LENGTH;

                    readSections(level, baseX, baseZ, blocks, data);
                    readHeightmap(level, baseX, baseZ, heights);
                    readTileEntities(level, chunkX, chunkZ, baseX, baseZ, blocks, tileEntities);
                }
            }

        } catch (IOException | ClassCastException | NullPointerException | IndexOutOfBoundsException e) {
            throw new AppException(OperationKey.READ_WORLD, ErrorKey.IO_ERROR, e);
        }

        if (!missing.isEmpty()) {
            throw new AppException(OperationKey.READ_WORLD, ErrorKey.MISSING_CHUNKS,
                    missing.size(), String.join(", ", missing.subList(0, Math.min(5, missing.size()))));
        }

        return new SchematicData(SIDE, HEIGHT, SIDE, blocks, data, 0, heights, tileEntities);
    }

    /* The Level compound of a chunk, or null if the chunk was never saved. */
    private static Map<?, ?> readChunk(File regions, int chunkX, int chunkZ) throws IOException {

        File file = new File(regions, "r." + (chunkX >> 5) + "." + (chunkZ >> 5) + ".mca");
        if (!file.isFile()) return null;

        try (RandomAccessFile region = new RandomAccessFile(file, "r")) {

            if (region.length() < 8192) return null;

            region.seek(4L * ((chunkX & 31) + (chunkZ & 31) * 32));
            int location = region.readInt();
            if (location == 0) return null;

            region.seek(4096L * (location >>> 8));
            int length = region.readInt();
            int compression = region.readByte();
            byte[] compressed = new byte[length - 1];
            region.readFully(compressed);

            InputStream raw = new ByteArrayInputStream(compressed);
            InputStream stream = compression == 1 ? new GZIPInputStream(raw) : new InflaterInputStream(raw);

            try (DataInputStream in = new DataInputStream(new BufferedInputStream(stream))) {
                Object level = Nbt.read(in).get("Level");
                return level == null ? Map.of() : (Map<?, ?>) level;
            }
        }
    }

    private static void readSections(Map<?, ?> level, int baseX, int baseZ, byte[] blocks, byte[] data)
            throws AppException {

        List<?> sections = (List<?>) level.get("Sections");

        /* 1.13 and newer store a block palette instead (and 1.18 has no Level compound). */
        if (sections == null) throw new AppException(OperationKey.READ_WORLD, ErrorKey.UNSUPPORTED_WORLD);

        for (Object element : sections) {

            Map<?, ?> section = (Map<?, ?>) element;
            byte[] ids = (byte[]) section.get("Blocks");

            if (ids == null) throw new AppException(OperationKey.READ_WORLD, ErrorKey.UNSUPPORTED_WORLD);

            int baseY = ((Number) section.get("Y")).intValue() * 16;
            byte[] extra = (byte[]) section.get("Add");
            byte[] metadata = (byte[]) section.get("Data");

            for (int index = 0; index < 4096; index++) {

                int x = baseX + (index & 15);
                int z = baseZ + (index >> 4 & 15);
                int y = baseY + (index >> 8);
                int target = (y * SIDE + z) * SIDE + x;

                /* Ids over 255 only exist with mods. */
                if (extra != null && nibble(extra, index) != 0) {
                    throw new AppException(OperationKey.READ_WORLD, ErrorKey.UNSUPPORTED_WORLD);
                }

                blocks[target] = ids[index];
                data[target] = (byte) nibble(metadata, index);
            }
        }
    }

    private static int nibble(byte[] array, int index) {
        return array[index >> 1] >> ((index & 1) * 4) & 15;
    }

    private static void readHeightmap(Map<?, ?> level, int baseX, int baseZ, int[] heights) {

        int[] heightmap = (int[]) level.get("HeightMap");

        for (int index = 0; index < 256; index++) {
            heights[(baseZ + (index >> 4)) * SIDE + baseX + (index & 15)] = heightmap[index];
        }
    }

    /* In the order of the file, which is the order the game puts them in when it loads the chunk. */
    private static void readTileEntities(Map<?, ?> level, int chunkX, int chunkZ, int baseX, int baseZ,
            byte[] blocks, List<TileEntity> tileEntities) {

        List<?> list = (List<?>) level.get("TileEntities");
        if (list == null) return;

        for (Object element : list) {

            Map<?, ?> tag = (Map<?, ?>) element;

            int x = ((Number) tag.get("x")).intValue() - chunkX * 16;
            int y = ((Number) tag.get("y")).intValue();
            int z = ((Number) tag.get("z")).intValue() - chunkZ * 16;

            if (x < 0 || x > 15 || z < 0 || z > 15 || y < 0 || y >= HEIGHT) continue;

            /* The game drops the tile entities whose block no longer has one. */
            if (Blocks.hasTileEntity(blocks[(y * SIDE + baseZ + z) * SIDE + baseX + x] & 0xFF)) {
                tileEntities.add(new TileEntity(baseX + x, y, baseZ + z));
            }
        }
    }
}
