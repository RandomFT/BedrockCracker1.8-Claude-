package com.cracker.design;

import java.util.ArrayList;
import java.util.List;

import com.cracker.minecraft.BlockPos;
import com.cracker.minecraft.Blocks;
import com.cracker.minecraft.ChunkData;
import com.cracker.minecraft.ChunkPos;

/* What a design knows about tile entities and hoppers, in world block coordinates. */
public final class HopperChunks {

    private HopperChunks() {}

    /* Whether the design stores tile entities: the ones saved by older versions do not. */
    public static boolean hasTileEntities(Design design) {
        return design.chunkMap().values().stream().allMatch(chunk -> chunk.tileEntities() != null);
    }

    /*
     * Tile entities of the chunk that holds a block, in design order.
     * Empty if the block is outside the design or the design does not store them.
     */
    public static List<BlockPos> tileEntities(Design design, ChunkPos controlChunk, BlockPos block) {

        int chunkX = block.x >> 4;
        int chunkZ = block.z >> 4;

        ChunkData chunk = design.chunkMap().get(new ChunkPos(chunkX - controlChunk.getX(),
                chunkZ - controlChunk.getZ()));

        List<BlockPos> tileEntities = new ArrayList<>();
        if (chunk == null || chunk.tileEntities() == null) return tileEntities;

        for (int packed : chunk.tileEntities()) tileEntities.add(position(chunkX, chunkZ, packed));

        return tileEntities;
    }

    /* Every hopper of the design at most "radius" chunks away from the control chunk. */
    public static List<BlockPos> hoppers(Design design, ChunkPos controlChunk, int radius) {

        List<BlockPos> hoppers = new ArrayList<>();

        for (var entry : design.chunkMap().entrySet()) {

            ChunkPos relative = entry.getKey();
            if (Math.abs(relative.getX()) > radius || Math.abs(relative.getZ()) > radius) continue;

            int[] tileEntities = entry.getValue().tileEntities();
            if (tileEntities == null) continue;

            for (int packed : tileEntities) {
                if (packed >>> 16 == Blocks.HOPPER) {
                    hoppers.add(position(controlChunk.getX() + relative.getX(),
                            controlChunk.getZ() + relative.getZ(), packed));
                }
            }
        }

        return hoppers;
    }

    private static BlockPos position(int chunkX, int chunkZ, int packed) {
        return new BlockPos(chunkX * 16 + (packed & 15), packed >> 8 & 255, chunkZ * 16 + (packed >> 4 & 15));
    }
}
