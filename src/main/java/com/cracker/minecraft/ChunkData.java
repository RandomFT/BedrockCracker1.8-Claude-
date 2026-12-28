package com.cracker.minecraft;

import java.util.HashSet;

import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ChunkData(

	int sectionTop,
	
	int[][] heightmap,

	HashSet<BlockPos> nonAirBlocks,
	HashSet<BlockPos> solidBlocks,

	// 1.8 only: every non air block, packed as x | z << 4 | y << 8 | id << 16 | data << 24
	int[] blocks,

	// x | z << 4 | y << 8 | id << 16, in the order of the source. Null in designs saved by older versions.
	int[] tileEntities

) {

}