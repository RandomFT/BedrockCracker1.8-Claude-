package com.cracker.manipulation;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.cracker.design.Design;
import com.cracker.minecraft.BlockPos;
import com.cracker.minecraft.Blocks;
import com.cracker.minecraft.ChunkData;
import com.cracker.minecraft.ChunkPos;
import com.cracker.minecraft.MobType;
import com.cracker.settings.MobSpawningSettings;
import com.seedfinding.latticg.util.Rand;

/*
 * SpawnerAnimals.findChunksForSpawning from 1.8.8, inside the End.
 *
 * The terrain comes from the design, built from the schematic. Anything outside its 15x15 chunks is air.
 * Squids and bats are not in the End spawn lists, so they only consume randomness.
 * Endermen are only predictable while none of them is able to spawn.
 *
 * Chunk population in the End does not try to spawn mobs: it only decorates (ores and pillar).
 */
final class MobSpawning18 {

    static final class SpawnException extends RuntimeException {
        private static final long serialVersionUID = 1L;

        SpawnException(String message) {
            super(message);
        }
    }

    private static final int SIZE = 240;
    private static final int HEIGHT = 256;
    private static final double MIN_DISTANCE_SQ = 24 * 24;

    // Bits of blocks18.txt
    private static final int NORMAL_CUBE = 1 << 12;
    private static final int SOLID_TOP = 1 << 13;
    private static final int LIQUID = 1 << 14;
    private static final int NEIGHBOR_BRIGHTNESS = 1 << 15;
    private static final int COLLIDES = 1 << 16;
    private static final int COLLIDES_LOW = 1 << 17;

    private static final int BEDROCK = 7;
    private static final int BARRIER = 166;

    private final int[] properties = Blocks.properties18();

    /* id << 4 | data of the 240x256x240 area, and its heightmap. */
    private final short[] blocks = new short[SIZE * SIZE * HEIGHT];
    private final short[] heights = new short[SIZE * SIZE];
    private byte[] blockLight;

    private final Map<MobType, Boolean> switches;
    private final List<ChunkPos> order = new ArrayList<>();

    private final int originX, originZ;
    private final double playerX, playerY, playerZ;
    private final BlockPos worldSpawn;

    MobSpawning18(Design design, MobSpawningSettings settings, int playerNumber) {

        switches = settings.switches();

        if (!switches.get(MobType.PASSIVE)) throw new SpawnException("Marca el mobswitch de pasivos.");

        double[] player = settings.playerPos();
        if (player == null) throw new SpawnException("Introduce la posición del jugador (X Y Z de F3).");
        playerX = player[0];
        playerY = player[1];
        playerZ = player[2];
        worldSpawn = settings.worldSpawn();

        if (playerNumber != 1) throw new SpawnException("En 1.8 solo se simula con un jugador en el End.");

        int centerX = (int) Math.floor(playerX / 16.0);
        int centerZ = (int) Math.floor(playerZ / 16.0);
        ChunkPos control = settings.controlChunkPos();

        if (centerX != control.getX() || centerZ != control.getZ()) {
            throw new SpawnException("El jugador está en el chunk " + centerX + " " + centerZ
                    + " y el chunk de mando es " + control.getX() + " " + control.getZ() + ".");
        }

        originX = (centerX - 7) * 16;
        originZ = (centerZ - 7) * 16;

        loadTerrain(design);

        /*
         * The game iterates a HashSet of ChunkCoordIntPair. ChunkPos has the same hash,
         * so a HashMap filled in the same order iterates in the same order (Java 8+).
         */
        HashMap<ChunkPos, Boolean> chunks = new HashMap<>(512);
        for (int dx = -7; dx <= 7; dx++) {
            for (int dz = -7; dz <= 7; dz++) {
                chunks.put(new ChunkPos(centerX + dx, centerZ + dz), true);
            }
        }
        order.addAll(chunks.keySet());
    }

    private void loadTerrain(Design design) {

        if (design == null) throw new SpawnException("Selecciona un diseño.");

        for (Map.Entry<ChunkPos, ChunkData> entry : design.chunkMap().entrySet()) {

            int[] chunk = entry.getValue().blocks();

            if (chunk == null) throw new SpawnException("El diseño «" + design.name()
                    + "» no guarda los bloques. Vuelve a crearlo desde el schematic (botón +).");

            int baseX = (entry.getKey().getX() + 7) * 16;
            int baseZ = (entry.getKey().getZ() + 7) * 16;

            /* Designs saved by older versions have no usable heightmap: it is computed from the blocks. */
            int[][] heightmap = entry.getValue().heightmap();
            boolean storedHeights = entry.getValue().tileEntities() != null && heightmap != null;

            if (storedHeights) {
                for (int dx = 0; dx < 16; dx++) {
                    for (int dz = 0; dz < 16; dz++) {
                        heights[(baseZ + dz) * SIZE + baseX + dx] = (short) heightmap[dx][dz];
                    }
                }
            }

            for (int block : chunk) {
                int x = baseX + (block & 15);
                int z = baseZ + (block >> 4 & 15);
                int y = block >> 8 & 255;
                int id = block >> 16 & 255;
                int data = block >> 24 & 15;

                if (id >= properties.length / 16) {
                    throw new SpawnException("El schematic tiene un bloque que no existe en 1.8: id " + id);
                }

                blocks[index(x, y, z)] = (short) (id << 4 | data);

                /* The heightmap is one above the highest block that stops light. */
                if (!storedHeights && (properties[id << 4 | data] & 255) != 0 && y + 1 > heights[z * SIZE + x]) {
                    heights[z * SIZE + x] = (short) (y + 1);
                }
            }
        }
    }

    /* One gametick of mob spawning. MobType has the same order as EnumCreatureType. */
    void tick(Rand random) {

        for (MobType type : MobType.values()) {

            if (type == MobType.PASSIVE || switches.get(type)) continue;

            for (ChunkPos chunk : order) {

                int x = chunk.getX() * 16 + random.nextInt(16);
                int z = chunk.getZ() * 16 + random.nextInt(16);
                int height = heights[(z - originZ) * SIZE + (x - originX)];
                int y = random.nextInt(((height >> 4) + 1) << 4);

                if (has(x, y, z, NORMAL_CUBE)) continue;

                for (int pack = 0; pack < 3; pack++) {
                    simulatePack(random, type, x, y, z);
                }
            }
        }
    }

    private void simulatePack(Rand random, MobType type, int x, int y, int z) {

        boolean entryChosen = false;

        for (int attempt = 0; attempt < 4; attempt++) {
            x += random.nextInt(6) - random.nextInt(6);
            random.nextInt(1);
            random.nextInt(1);
            z += random.nextInt(6) - random.nextInt(6);

            double centerX = x + 0.5;
            double centerZ = z + 0.5;

            if (distanceSq(centerX - playerX, y - playerY, centerZ - playerZ) < MIN_DISTANCE_SQ) continue;

            if (worldSpawn != null && distanceSq(centerX - worldSpawn.x, y - worldSpawn.y,
                    centerZ - worldSpawn.z) < MIN_DISTANCE_SQ) continue;

            if (!entryChosen) {
                if (type != MobType.HOSTILE) return; // empty spawn list: the pack is abandoned
                random.nextInt(10);                  // weighted choice: enderman, weight 10
                entryChosen = true;
            }

            if (spawnable(x, y, z)) {
                random.nextFloat();                  // yaw of the new entity
                if (endermanFits(x, y, z) && lightAt(x, y, z) < 8) {
                    throw new SpawnException("Puede aparecer un enderman en " + x + " " + y + " " + z
                            + ". Ilumina la zona, pon slabs o marca el mobswitch de hostiles.");
                }
            }
        }
    }

    private static double distanceSq(double dx, double dy, double dz) {
        return dx * dx + dy * dy + dz * dz;
    }

    private static int index(int x, int y, int z) {
        return (y * SIZE + z) * SIZE + x;
    }

    /* Properties of the block at world coordinates; air outside the schematic. */
    private int propertiesAt(int x, int y, int z) {
        return properties[stateAt(x, y, z)];
    }

    private int stateAt(int x, int y, int z) {
        int localX = x - originX;
        int localZ = z - originZ;
        if (localX < 0 || localX >= SIZE || localZ < 0 || localZ >= SIZE || y < 0 || y >= HEIGHT) return 0;
        return blocks[index(localX, y, localZ)];
    }

    private boolean has(int x, int y, int z, int bit) {
        return (propertiesAt(x, y, z) & bit) != 0;
    }

    /* SpawnerAnimals.canCreatureTypeSpawnAtLocation for a mob that spawns on the ground. */
    private boolean spawnable(int x, int y, int z) {
        if (!has(x, y - 1, z, SOLID_TOP)) return false;
        int below = stateAt(x, y - 1, z) >> 4;
        return below != BEDROCK && below != BARRIER
                && !has(x, y, z, NORMAL_CUBE | LIQUID)
                && !has(x, y + 1, z, NORMAL_CUBE);
    }

    /* Room for a 2.9 blocks tall enderman, without liquids. */
    private boolean endermanFits(int x, int y, int z) {
        return !has(x, y, z, COLLIDES | LIQUID)
                && !has(x, y + 1, z, COLLIDES | LIQUID)
                && !has(x, y + 2, z, COLLIDES_LOW | LIQUID);
    }

    /* World.getLightFromNeighbors. The End has no sky light, only block light. */
    private int lightAt(int x, int y, int z) {
        if (blockLight == null) computeBlockLight();
        if (!has(x, y, z, NEIGHBOR_BRIGHTNESS)) return storedLight(x, y, z);

        int light = storedLight(x, y + 1, z);
        light = Math.max(light, storedLight(x + 1, y, z));
        light = Math.max(light, storedLight(x - 1, y, z));
        light = Math.max(light, storedLight(x, y, z + 1));
        return Math.max(light, storedLight(x, y, z - 1));
    }

    private int storedLight(int x, int y, int z) {
        int localX = x - originX;
        int localZ = z - originZ;
        if (localX < 0 || localX >= SIZE || localZ < 0 || localZ >= SIZE || y < 0 || y >= HEIGHT) return 0;
        return blockLight[index(localX, y, localZ)];
    }

    /* Spreads the light of every emitting block, from the brightest level down. */
    private void computeBlockLight() {

        blockLight = new byte[SIZE * SIZE * HEIGHT];

        List<List<Integer>> queues = new ArrayList<>();
        for (int level = 0; level < 16; level++) queues.add(new ArrayList<>());

        for (int i = 0; i < blocks.length; i++) {
            int emission = properties[blocks[i]] >> 8 & 15;
            if (emission > 0) {
                blockLight[i] = (byte) emission;
                queues.get(emission).add(i);
            }
        }

        int[] step = {1, -1, SIZE, -SIZE, SIZE * SIZE, -SIZE * SIZE};

        for (int level = 15; level > 1; level--) {
            for (int from : queues.get(level)) {
                if (blockLight[from] != level) continue;

                int x = from % SIZE;
                int z = from / SIZE % SIZE;
                int y = from / (SIZE * SIZE);
                boolean[] inside = {x < SIZE - 1, x > 0, z < SIZE - 1, z > 0, y < HEIGHT - 1, y > 0};

                for (int side = 0; side < 6; side++) {
                    if (!inside[side]) continue;

                    int to = from + step[side];
                    int value = properties[blocks[to]];
                    int opacity = value & 255;
                    if (opacity >= 15 && (value >> 8 & 15) > 0) opacity = 1;
                    if (opacity >= 15) continue;

                    int light = level - Math.max(1, opacity);
                    if (light > blockLight[to]) {
                        blockLight[to] = (byte) light;
                        queues.get(light).add(to);
                    }
                }
            }
        }
    }
}
