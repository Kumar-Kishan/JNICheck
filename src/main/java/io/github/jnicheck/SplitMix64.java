package io.github.jnicheck;

/**
 * Deterministic SplitMix64 PRNG matching {@code src/main/cpp/splitmix64.hpp} bit-for-bit.
 */
public final class SplitMix64 {
    private long state;

    public SplitMix64(long seed) {
        this.state = seed;
    }

    public long nextLong() {
        long z = (state += 0x9e3779b97f4a7c15L);
        z = (z ^ (z >>> 30)) * 0xbf58476d1ce4e5b9L;
        z = (z ^ (z >>> 27)) * 0x94d049bb133111ebL;
        return z ^ (z >>> 31);
    }

    public double nextDouble() {
        return (nextLong() >>> 11) * 0x1.0p-53;
    }

    public double nextRange(double minVal, double maxVal) {
        return minVal + nextDouble() * (maxVal - minVal);
    }
}
