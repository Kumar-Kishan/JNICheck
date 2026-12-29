package io.github.jnicheck;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CorrectnessTest {

    @ParameterizedTest
    @CsvSource({
            "1, 42",
            "17, 123456789",
            "1000, -987654321"
    })
    void allImplementationsProduceBitIdenticalLocations(int count, long seed) {
        // Pure Java reference
        SplitMix64 rng = new SplitMix64(seed);
        double[] expected = new double[count * 2];
        for (int i = 0; i < count; i++) {
            double lat = rng.nextRange(0.0, 100.0);
            double lon = rng.nextRange(100.0, 200.0);
            assertTrue(lat >= 0.0 && lat < 100.0, "latitude out of range: " + lat);
            assertTrue(lon >= 100.0 && lon < 200.0, "longitude out of range: " + lon);
            expected[i * 2] = lat;
            expected[i * 2 + 1] = lon;
        }

        // JNI naive Object[]
        assertLocationsMatch(expected, NativeBridge.getLocationsNaive(count, seed), "jni_naive");

        // JNI cached Object[]
        assertLocationsMatch(expected, NativeBridge.getLocationsCached(count, seed), "jni_cached");

        // JNI SetDoubleArrayRegion
        double[] regionBuf = new double[count * 2];
        NativeBridge.fillDoubleArrayRegion(regionBuf, count, seed);
        assertDoublesBitIdentical(expected, regionBuf, "jni_region");

        // JNI GetPrimitiveArrayCritical
        double[] criticalBuf = new double[count * 2];
        NativeBridge.fillDoubleArrayCritical(criticalBuf, count, seed);
        assertDoublesBitIdentical(expected, criticalBuf, "jni_critical");

        // JNI DirectByteBuffer
        ByteBuffer directBuf = ByteBuffer.allocateDirect(count * 2 * Double.BYTES)
                .order(ByteOrder.nativeOrder());
        NativeBridge.fillDirectBuffer(directBuf, count, seed);
        double[] directOut = new double[count * 2];
        directBuf.asDoubleBuffer().get(directOut);
        assertDoublesBitIdentical(expected, directOut, "jni_directBuffer");

        // Panama FFM off-heap standard & critical + heap array critical
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment offHeap = arena.allocate(ValueLayout.JAVA_DOUBLE, (long) count * 2);

            PanamaBridge.fillOffHeapStandard(offHeap, count, seed);
            assertDoublesBitIdentical(expected, offHeap.toArray(ValueLayout.JAVA_DOUBLE), "panama_offHeap_standard");

            offHeap.fill((byte) 0);
            PanamaBridge.fillOffHeapCritical(offHeap, count, seed);
            assertDoublesBitIdentical(expected, offHeap.toArray(ValueLayout.JAVA_DOUBLE), "panama_offHeap_critical");

            double[] panamaHeap = new double[count * 2];
            PanamaBridge.fillHeapSegmentCritical(MemorySegment.ofArray(panamaHeap), count, seed);
            assertDoublesBitIdentical(expected, panamaHeap, "panama_heapArray_critical");
        }
    }

    private static void assertLocationsMatch(double[] expected, Location[] actual, String label) {
        assertEquals(expected.length / 2, actual.length, label + " length");
        for (int i = 0; i < actual.length; i++) {
            assertEquals(
                    Double.doubleToRawLongBits(expected[i * 2]),
                    Double.doubleToRawLongBits(actual[i].getLatitude()),
                    label + " lat mismatch at " + i);
            assertEquals(
                    Double.doubleToRawLongBits(expected[i * 2 + 1]),
                    Double.doubleToRawLongBits(actual[i].getLongitude()),
                    label + " lon mismatch at " + i);
        }
    }

    private static void assertDoublesBitIdentical(double[] expected, double[] actual, String label) {
        assertEquals(expected.length, actual.length, label + " length");
        for (int i = 0; i < expected.length; i++) {
            assertEquals(
                    Double.doubleToRawLongBits(expected[i]),
                    Double.doubleToRawLongBits(actual[i]),
                    label + " mismatch at index " + i);
        }
    }
}
