#pragma once

#include <cstdint>

namespace jnicheck {

/**
 * Deterministic SplitMix64 PRNG matching io.github.jnicheck.SplitMix64 bit-for-bit.
 * Uses the same IEEE-754 double conversion as java.util.SplittableRandom:
 *   (next_u64() >> 11) * 2^-53
 */
struct SplitMix64 {
    uint64_t state;

    explicit constexpr SplitMix64(uint64_t seed) noexcept : state(seed) {}

    constexpr uint64_t next_u64() noexcept {
        uint64_t z = (state += 0x9e3779b97f4a7c15ULL);
        z = (z ^ (z >> 30)) * 0xbf58476d1ce4e5b9ULL;
        z = (z ^ (z >> 27)) * 0x94d049bb133111ebULL;
        return z ^ (z >> 31);
    }

    inline double next_double() noexcept {
        return static_cast<double>(next_u64() >> 11) * 0x1.0p-53;
    }

    inline double next_range(double minVal, double maxVal) noexcept {
        return minVal + next_double() * (maxVal - minVal);
    }
};

inline void fill_locations_buffer(double* out, int32_t count, uint64_t seed) noexcept {
    SplitMix64 rng(seed);
    for (int32_t i = 0; i < count; ++i) {
        out[static_cast<size_t>(i) * 2]     = rng.next_range(0.0, 100.0);
        out[static_cast<size_t>(i) * 2 + 1] = rng.next_range(100.0, 200.0);
    }
}

} // namespace jnicheck
