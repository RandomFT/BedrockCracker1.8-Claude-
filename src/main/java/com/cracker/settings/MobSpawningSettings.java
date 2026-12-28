package com.cracker.settings;

import java.util.Map;

import com.cracker.minecraft.BlockPos;
import com.cracker.minecraft.ChunkPos;
import com.cracker.minecraft.MobType;

public record MobSpawningSettings(
		
	boolean mobSpawning,
	
    Map<MobType,Boolean> switches,

    ChunkPos controlChunkPos,

    // 1.8 only: where the player stands (F3 XYZ) and, optionally, the world spawn
    double[] playerPos,
    BlockPos worldSpawn

) {

}
