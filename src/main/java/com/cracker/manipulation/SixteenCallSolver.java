package com.cracker.manipulation;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;

/*
 * Every world random state whose next 16 calls to nextInt(16) return the given values.
 *
 * It answers the same question as the LattiCG reversal, but the lattice of 16 consecutive calls never
 * changes, so it is reduced only once and every question after that takes microseconds. That makes it
 * possible to try the many orders in which hoppers of the same hash bucket may tick.
 */
final class SixteenCallSolver {

    private static final int CALLS = 16;
    private static final long MODULUS = 1L << 48;
    private static final long MASK = MODULUS - 1;
    private static final long HALF_RANGE = 1L << 43;

    private final long[][] basis = new long[CALLS][CALLS];
    private final double[][] orthogonal = new double[CALLS][CALLS];
    private final double[][] mu = new double[CALLS][CALLS];
    private final double[] norm = new double[CALLS];

    /* State after call i = multiplier^i * (state after call 0) + offsets[i]. */
    private final long[] offsets = new long[CALLS];
    private final long inverse;

    SixteenCallSolver() {

        long multiplier = Reversal.lcg.multiplier;
        long power = 1;

        for (int i = 0; i < CALLS; i++) {
            basis[0][i] = power;
            power = power * multiplier & MASK;
            if (i > 0) {
                basis[i][i] = MODULUS;
                offsets[i] = offsets[i - 1] * multiplier + Reversal.lcg.addend & MASK;
            }
        }

        inverse = BigInteger.valueOf(multiplier).modInverse(BigInteger.valueOf(MODULUS)).longValue();

        reduce();
    }

    /* The states before the first of the 16 calls. */
    List<Long> solve(int[] values) {

        long[] low = new long[CALLS];
        double[] target = new double[CALLS];

        for (int i = 0; i < CALLS; i++) {
            low[i] = ((long) values[i] << 44) - offsets[i] & MASK;
            target[i] = low[i] + HALF_RANGE;
        }

        double[] coordinates = new double[CALLS];
        for (int k = 0; k < CALLS; k++) coordinates[k] = dot(target, orthogonal[k]) / norm[k];

        List<Long> states = new ArrayList<>();
        double radius = (double) CALLS * HALF_RANGE * HALF_RANGE * 1.000001;

        enumerate(CALLS - 1, radius, coordinates, new long[CALLS], low, states);

        return states;
    }

    /* Fincke-Pohst: every lattice point inside the sphere around the middle of the box. */
    private void enumerate(int level, double remaining, double[] coordinates, long[] chosen, long[] low,
            List<Long> states) {

        double center = coordinates[level];
        for (int j = level + 1; j < CALLS; j++) center -= mu[j][level] * chosen[j];

        double width = Math.sqrt(remaining / norm[level]);

        for (long z = (long) Math.ceil(center - width); z <= (long) Math.floor(center + width); z++) {

            chosen[level] = z;
            double left = remaining - (z - center) * (z - center) * norm[level];
            if (left < 0) continue;

            if (level > 0) {
                enumerate(level - 1, left, coordinates, chosen, low, states);
                continue;
            }

            long first = 0;
            boolean inside = true;

            for (int i = 0; i < CALLS && inside; i++) {
                long value = 0;
                for (int k = 0; k < CALLS; k++) value += chosen[k] * basis[k][i];
                inside = value >= low[i] && value < low[i] + 2 * HALF_RANGE;
                if (i == 0) first = value;
            }

            if (inside) states.add((first - Reversal.lcg.addend) * inverse & MASK);
        }
    }

    private static double dot(double[] a, double[] b) {
        double sum = 0;
        for (int i = 0; i < CALLS; i++) sum += a[i] * b[i];
        return sum;
    }

    private void orthogonalize() {

        for (int i = 0; i < CALLS; i++) {
            double[] vector = new double[CALLS];
            for (int d = 0; d < CALLS; d++) vector[d] = basis[i][d];

            for (int d = 0; d < CALLS; d++) orthogonal[i][d] = vector[d];

            for (int j = 0; j < i; j++) {
                mu[i][j] = dot(vector, orthogonal[j]) / norm[j];
                for (int d = 0; d < CALLS; d++) orthogonal[i][d] -= mu[i][j] * orthogonal[j][d];
            }

            norm[i] = dot(orthogonal[i], orthogonal[i]);
        }
    }

    /* Textbook LLL. With 16 vectors it is cheap enough to orthogonalize again after every change. */
    private void reduce() {

        orthogonalize();
        int k = 1;

        while (k < CALLS) {

            for (int j = k - 1; j >= 0; j--) {
                long times = Math.round(mu[k][j]);
                if (times == 0) continue;
                for (int d = 0; d < CALLS; d++) basis[k][d] -= times * basis[j][d];
                orthogonalize();
            }

            if (norm[k] >= (0.99 - mu[k][k - 1] * mu[k][k - 1]) * norm[k - 1]) {
                k++;

            } else {
                long[] swap = basis[k];
                basis[k] = basis[k - 1];
                basis[k - 1] = swap;
                orthogonalize();
                k = Math.max(k - 1, 1);
            }
        }
    }
}
