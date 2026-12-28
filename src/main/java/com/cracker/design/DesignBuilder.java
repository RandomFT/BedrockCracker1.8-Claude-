package com.cracker.design;

import com.cracker.minecraft.BlockPos;
import com.cracker.minecraft.Blocks;
import com.cracker.minecraft.ChunkData;
import com.cracker.minecraft.ChunkPos;
import com.cracker.minecraft.Minecraft;
import com.cracker.minecraft.MinecraftVersion;
import com.cracker.schematic.Schematic.SchematicData;
import com.cracker.schematic.Schematic.TileEntity;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.stream.IntStream;

public final class DesignBuilder {
    
    /*
     * JSON file generation from SchematicData.
     * 
     * This method will generate a JSON file that will store crucial information about a design, so that the mob spawning simulation can operate.
     * The first thing it does is loading the SchematicData from the schematic file at the provided path.
     * Then it loops through every chunk in the 15x15 grid the schematic covers.
     * Inside every chunk, it will loop through every (x, z) coordinate, and measure the height.
     * After the highest block in a column has been found, the rest of the column is searched.
     * Whenever any block is found, it will be stored in the nonAirBlocks list of block positions.
     * For 1.8 the heightmap is the first Y above the highest block that stops light, and every block is stored.
     * That way, every non-empty chunk will contain the following information: A heightmap, every non-air block position, and the highest block in the chunk.
     * Finally two entries are added to the ObjectNode and written to disk as a JSON file.
     * The designEntry, provided as an argument to the method, that contains the name of the design, the compatible versions, and the default gametick count and instant line calls.
     * The chunksEntry, containing the relative to the player ChunkPos, the heightmap, the non-air blocks, the solid blocks and the sectionTop, calculated from the highest block in the chunk.
     */

    public Design build(String name, List<MinecraftVersion> compatibleVersions, int defaultDelay, int instantLineCalls, SchematicData schematicData) {
        
        HashMap<ChunkPos, ChunkData> chunkMap = new HashMap<ChunkPos, ChunkData>();
        
        boolean has18 = compatibleVersions.contains(MinecraftVersion.v1_8_to_1_8_9);
        boolean hasOlder = compatibleVersions.stream().anyMatch(version -> version != MinecraftVersion.v1_8_to_1_8_9);
        
        HashMap<ChunkPos, List<Integer>> tileEntities = tileEntitiesByChunk(schematicData);
        
        for (int chunkPosX = -Minecraft.MAX_SPAWNING_CHUNK_DISTANCE; chunkPosX <= Minecraft.MAX_SPAWNING_CHUNK_DISTANCE; chunkPosX++) {
        	for (int chunkPosZ = -Minecraft.MAX_SPAWNING_CHUNK_DISTANCE; chunkPosZ <= Minecraft.MAX_SPAWNING_CHUNK_DISTANCE; chunkPosZ++) {
        		
        		int maxY = -1;
        		boolean hasHeight = false;
        		
        		int worldPosX = (chunkPosX + Minecraft.MAX_SPAWNING_CHUNK_DISTANCE) * Minecraft.CHUNK_SIDE_LENGTH;
        		int worldPosZ = (chunkPosZ + Minecraft.MAX_SPAWNING_CHUNK_DISTANCE) * Minecraft.CHUNK_SIDE_LENGTH;
        		
        		int[][] chunkHeightmap = has18 ? new int[16][16] : null;
				HashSet<BlockPos> nonAirBlocks = new HashSet<BlockPos>();
				HashSet<BlockPos> solidBlocks = new HashSet<BlockPos>();
        		
        		for (int dx = 0; dx < Minecraft.CHUNK_SIDE_LENGTH; dx++) {
        			for (int dz = 0; dz < Minecraft.CHUNK_SIDE_LENGTH; dz++) {
        				
        				int x = worldPosX + dx;
        				int z = worldPosZ + dz;
        				int y = -1;
        				
        		        for (int dy = schematicData.height() - 1; dy >= 0; dy--) {
        		        	
        		        	if (schematicData.getBlockId(x, dy, z) != 0) {
        		        		y = dy;
        		        		break;
        		        	}
        		        }
        		        
        				maxY = y > maxY ? y : maxY;
        				
        				if (has18) {
        					chunkHeightmap[dx][dz] = heightAt(schematicData, x, z, y);
        					hasHeight |= chunkHeightmap[dx][dz] > 0;
        				}
        				
        				if (!hasOlder) continue;
        				
        				for (int dy = 0; dy <= y; dy++) {
        					
        					if (schematicData.getBlockId(x, dy, z) != 0) nonAirBlocks.add(new BlockPos(dx, dy, dz));
        				}
        			}
        		}
        		
        		if (maxY < 0 && !hasHeight) continue;
        		
                int sectionTop = Math.max(maxY, 0) | (Minecraft.CHUNK_SIDE_LENGTH - 1);
                
                ChunkPos chunkPos = new ChunkPos(chunkPosX, chunkPosZ);
                
                int[] blocks = has18 ? packBlocks(schematicData, worldPosX, worldPosZ) : null;
                int[] tiles = tileEntities.getOrDefault(chunkPos, List.of()).stream().mapToInt(Integer::intValue).toArray();
                
        		ChunkData chunkData = new ChunkData(sectionTop, chunkHeightmap, nonAirBlocks, solidBlocks, blocks, tiles);
        		
        		chunkMap.put(chunkPos, chunkData);
        	}
        }
        
        boolean worldOrder = schematicData.tileEntities() != null;
        
        return new Design(name, compatibleVersions, defaultDelay, instantLineCalls, worldOrder, chunkMap);
    }

    /*
     * The 1.8 heightmap: the first Y above the highest block that stops light.
     * A saved world already has the one the game is going to load.
     */
    private static int heightAt(SchematicData schematic, int x, int z, int highestBlock) {
    	
    	if (schematic.heights() != null) return schematic.heights()[z * schematic.width() + x];
    	
    	for (int dy = highestBlock; dy >= 0; dy--) {
    		if (Blocks.blocksLight18(schematic.getBlockId(x, dy, z), schematic.getBlockData(x, dy, z) & 15)) {
    			return Math.max(0, dy + 1 + schematic.originY());
    		}
    	}
    	
    	return 0;
    }

    /* Tile entities of every chunk of the design, packed as x | z << 4 | y << 8 | id << 16. */
    private static HashMap<ChunkPos, List<Integer>> tileEntitiesByChunk(SchematicData schematic) {
    	
    	List<TileEntity> tileEntities = schematic.tileEntities();
    	
    	/* A schematic: every block that keeps a tile entity has one. */
    	if (tileEntities == null) {
    		tileEntities = new ArrayList<>();
    		for (int dy = 0; dy < schematic.height(); dy++) {
    			for (int z = 0; z < schematic.length(); z++) {
    				for (int x = 0; x < schematic.width(); x++) {
    					if (Blocks.hasTileEntity(schematic.getBlockId(x, dy, z))) tileEntities.add(new TileEntity(x, dy, z));
    				}
    			}
    		}
    	}
    	
    	HashMap<ChunkPos, List<Integer>> chunks = new HashMap<>();
    	
    	for (TileEntity tileEntity : tileEntities) {
    		
    		int y = tileEntity.y() + schematic.originY();
    		if (y < 0 || y > 255) continue;
    		
    		ChunkPos chunk = new ChunkPos(tileEntity.x() / 16 - Minecraft.MAX_SPAWNING_CHUNK_DISTANCE,
    				tileEntity.z() / 16 - Minecraft.MAX_SPAWNING_CHUNK_DISTANCE);
    		
    		int id = schematic.getBlockId(tileEntity.x(), tileEntity.y(), tileEntity.z());
    		
    		chunks.computeIfAbsent(chunk, key -> new ArrayList<>())
    				.add(tileEntity.x() & 15 | (tileEntity.z() & 15) << 4 | y << 8 | id << 16);
    	}
    	
    	return chunks;
    }

    /* Every non air block of a chunk, at its world height, for the 1.8 mob spawning simulation. */
    private static int[] packBlocks(SchematicData schematic, int chunkX, int chunkZ) {
    	
    	IntStream.Builder blocks = IntStream.builder();
    	
    	for (int dy = 0; dy < schematic.height(); dy++) {
    		
    		int y = dy + schematic.originY();
    		if (y < 0 || y > 255) continue;
    		
    		for (int dz = 0; dz < Minecraft.CHUNK_SIDE_LENGTH; dz++) {
    			for (int dx = 0; dx < Minecraft.CHUNK_SIDE_LENGTH; dx++) {
    				
    				int id = schematic.getBlockId(chunkX + dx, dy, chunkZ + dz);
    				if (id == 0) continue;
    				
    				int data = schematic.getBlockData(chunkX + dx, dy, chunkZ + dz) & 15;
    				
    				blocks.add(dx | dz << 4 | y << 8 | id << 16 | data << 24);
    			}
    		}
    	}
    	
    	return blocks.build().toArray();
    }
}