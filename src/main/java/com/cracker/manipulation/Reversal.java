package com.cracker.manipulation;

import com.cracker.exception.AppException;
import com.cracker.minecraft.BlockPos;
import com.cracker.minecraft.Minecraft;
import com.cracker.minecraft.MinecraftVersion;
import com.cracker.settings.ReversalSettings;
import com.cracker.translation.ErrorKey;
import com.cracker.translation.OperationKey;
import com.seedfinding.latticg.reversal.DynamicProgram;
import com.seedfinding.latticg.reversal.calltype.java.JavaCalls;
import com.seedfinding.latticg.util.LCG;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.OptionalLong;
import java.util.Set;

public class Reversal {

  public static final LCG lcg = LCG.JAVA;

  public static final int HOPPERS = 16;
  public static final int INVENTORIES_ABOVE_HOPPER = 16;

  /* Most tick orders tried for hoppers that share a hash bucket (a few microseconds each). */
  private static final long ORDER_SEARCH_LIMIT = 500_000;

  private long reversedSeed;

    public long getReversedSeed() {
    return reversedSeed;
  }
  
  private final ReversalSettings settings;
  private final List<Integer> readings;
  
  private final MinecraftVersion version;

  /* Tile entities of the hoppers chunk in the order the game loads them (block coordinates), if known. */
  private List<BlockPos> gameOrder = List.of();

  /* Which typed reading ticks first, second, third... */
  private int[] tickOrder;

  public void setGameOrder(List<BlockPos> gameOrder) {
    this.gameOrder = gameOrder;
  }

  public Reversal(ReversalSettings settings, List<Integer> readings, MinecraftVersion version) {

	this.settings = settings;
    this.readings = readings;
    this.version = version;
  }

  public void reverseSeed() throws AppException {

    int[] bucket = hopperBuckets();
    tickOrder = tickOrder(bucket);

    DynamicProgram dp = DynamicProgram.create(lcg);
    
    List<Integer> orderedReadings = generateReadings();

    for (int index = 0; index < HOPPERS; index++) {
      dp.add(JavaCalls.nextInt(INVENTORIES_ABOVE_HOPPER).equalTo(orderedReadings.get(index)));
    }

    OptionalLong seed = dp.reverse().findFirst();

    reversedSeed = seed.isPresent() ? seed.getAsLong() : searchTickOrders(bucket);
  }
  
  /*
   * Hoppers tick in the order in which their chunk's HashMap of tile entities is iterated: by bucket and,
   * inside a bucket, in the order in which they were put there, which is not the order they are typed in.
   * When the first order gives no seed, the others are tried.
   */
  private long searchTickOrders(int[] bucket) throws AppException {

    List<int[]> groups = new ArrayList<>(); // first and one past last position of every shared bucket
    List<List<int[]>> arrangements = new ArrayList<>();
    long combinations = 1;

    for (int start = 0, end; start < HOPPERS; start = end) {

      for (end = start + 1; end < HOPPERS && bucket[tickOrder[end]] == bucket[tickOrder[start]]; end++);

      if (end - start < 2) continue;

      List<int[]> group = new ArrayList<>();
      arrange(Arrays.copyOfRange(tickOrder, start, end), new int[end - start], new boolean[end - start], 0, group);

      groups.add(new int[] {start, end});
      arrangements.add(group);
      combinations = Math.min(combinations * group.size(), ORDER_SEARCH_LIMIT + 1);
    }

    if (groups.isEmpty() || combinations == 1 || combinations > ORDER_SEARCH_LIMIT) {
      throw new AppException(OperationKey.REVERSAL, ErrorKey.NO_SEED_FOUND);
    }

    SixteenCallSolver solver = new SixteenCallSolver();
    int[] order = tickOrder.clone();
    int[] values = new int[HOPPERS];
    Long found = null;

    for (long combination = 0; combination < combinations; combination++) {

      long rest = combination;

      for (int g = 0; g < groups.size(); g++) {
        List<int[]> group = arrangements.get(g);
        int[] arrangement = group.get((int) (rest % group.size()));
        rest /= group.size();
        System.arraycopy(arrangement, 0, order, groups.get(g)[0], arrangement.length);
      }

      for (int i = 0; i < HOPPERS; i++) values[i] = readings.get(order[i]);

      for (long state : solver.solve(values)) {

        if (found != null && found != state) {
          throw new AppException(OperationKey.REVERSAL, ErrorKey.SEVERAL_HOPPER_ORDERS);
        }

        found = state;
        tickOrder = order.clone();
      }
    }

    if (found == null) throw new AppException(OperationKey.REVERSAL, ErrorKey.NO_SEED_FOUND);

    return found;
  }

  /* Every order of the hoppers of a bucket that produces a different sequence of readings. */
  private void arrange(int[] hoppers, int[] current, boolean[] used, int position, List<int[]> result) {

    if (position == hoppers.length) {
      result.add(current.clone());
      return;
    }

    Set<Integer> tried = new HashSet<>();

    for (int i = 0; i < hoppers.length; i++) {

      if (used[i] || !tried.add(readings.get(hoppers[i]))) continue;

      used[i] = true;
      current[position] = hoppers[i];
      arrange(hoppers, current, used, position + 1, result);
      used[i] = false;
    }
  }

  /* The readings in tick order. */
  private List<Integer> generateReadings() {

    List<Integer> ordered = new ArrayList<>(HOPPERS);
    for (int hopper : tickOrder) ordered.add(readings.get(hopper));

    return ordered;
  }

  /* The block a typed hopper coordinate stands for: before 1.8 negative ones are typed one higher. */
  public static BlockPos hopperBlock(BlockPos typed, MinecraftVersion version) {

    if (version == MinecraftVersion.v1_8_to_1_8_9) return typed;

    return new BlockPos(typed.x < 0 ? typed.x - 1 : typed.x, typed.y, typed.z < 0 ? typed.z - 1 : typed.z);
  }

  /* HashMap bucket of every hopper. Without coordinates every hopper is on its own, in typing order. */
  private int[] hopperBuckets() throws AppException {

    int[] bucket = new int[HOPPERS];

    if (!settings.useCoordinates()) {
      for (int i = 0; i < HOPPERS; i++) bucket[i] = i;
      return bucket;
    }

    int tripleCount = (settings.tileEntities() + 2) / 3;

    int nextPowerOf2 = tripleCount <= 1 ? 1 : Integer.highestOneBit(tripleCount - 1) << 1;

    /* A HashMap doubles once it is more than 3/4 full. */
    int capacity = Math.max(16, nextPowerOf2 << 2);
    while (capacity * 3 / 4 < HOPPERS) capacity <<= 1;

    Set<BlockPos> positions = new HashSet<>();

    for (int i = 0; i < HOPPERS; i++) {

      BlockPos block = hopperBlock(settings.hopperCoordinates().get(i), version);

      if (!positions.add(block)) {
        throw new AppException(OperationKey.REVERSAL, ErrorKey.DUPLICATE_HOPPERS);
      }

      /* The key of the chunk's map: before 1.8 it holds the coordinates inside the chunk. */
      BlockPos key = version == MinecraftVersion.v1_8_to_1_8_9 ? new BlockPos(block.x, block.y, block.z)
          : new BlockPos(block.x & (Minecraft.CHUNK_SIDE_LENGTH - 1), block.y,
              block.z & (Minecraft.CHUNK_SIDE_LENGTH - 1));
      key.setVersion(version);

      int hash = key.hashCode();
      bucket[i] = (hash ^ (hash >>> 16)) & (capacity - 1);
    }

    return bucket;
  }

  private int[] tickOrder(int[] bucket) {

    Integer[] hoppers = new Integer[HOPPERS];
    int[] rank = new int[HOPPERS];

    for (int i = 0; i < HOPPERS; i++) {
      hoppers[i] = i;
      rank[i] = settings.useCoordinates()
          ? gameOrder.indexOf(hopperBlock(settings.hopperCoordinates().get(i), version)) : 0;
    }

    /* The sort is stable: hoppers the game order does not know about stay in typing order. */
    Arrays.sort(hoppers, Comparator.<Integer>comparingInt(i -> bucket[i]).thenComparingInt(i -> rank[i]));

    int[] order = new int[HOPPERS];
    for (int i = 0; i < HOPPERS; i++) order[i] = hoppers[i];

    return order;
  }
}
