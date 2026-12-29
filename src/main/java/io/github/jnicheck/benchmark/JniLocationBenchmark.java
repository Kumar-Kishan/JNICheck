package io.github.jnicheck.benchmark;

import io.github.jnicheck.Location;
import io.github.jnicheck.NativeBridge;
import io.github.jnicheck.PanamaBridge;
import io.github.jnicheck.SplitMix64;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Fork;
import org.openjdk.jmh.annotations.Level;
import org.openjdk.jmh.annotations.Measurement;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Param;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.annotations.TearDown;
import org.openjdk.jmh.annotations.Warmup;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;

/**
 * Comprehensive JMH benchmark comparing Pure Java, JNI (naive/cached objects, bulk array,
 * critical array, DirectByteBuffer), and Project Panama FFM (standard, critical off-heap,
 * critical heap array) using an identical SplitMix64 PRNG across Java and C++.
 */
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 3, time = 1, timeUnit = TimeUnit.SECONDS)
@Measurement(iterations = 5, time = 1, timeUnit = TimeUnit.SECONDS)
@Fork(value = 2, jvmArgsAppend = {"--enable-native-access=ALL-UNNAMED"})
@State(Scope.Thread)
public class JniLocationBenchmark {

    @Param({"1", "100", "10000"})
    public int count;

    private long seed;
    private double[] doubleBuffer;
    private MemorySegment heapSegment;
    private ByteBuffer directByteBuffer;
    private Arena offHeapArena;
    private MemorySegment offHeapSegment;

    @Setup(Level.Trial)
    public void setup() {
        seed = 0x517cc1b727220a95L;
        doubleBuffer = new double[count * 2];
        heapSegment = MemorySegment.ofArray(doubleBuffer);
        directByteBuffer = ByteBuffer.allocateDirect(count * 2 * Double.BYTES)
                .order(ByteOrder.nativeOrder());
        offHeapArena = Arena.ofConfined();
        offHeapSegment = offHeapArena.allocate(ValueLayout.JAVA_DOUBLE, (long) count * 2);

        // Eagerly initialize JNI & Panama handles outside benchmark measurement
        NativeBridge.fillDirectBuffer(directByteBuffer, 1, seed);
        PanamaBridge.fillOffHeapStandard(offHeapSegment, 1, seed);
    }

    @TearDown(Level.Trial)
    public void tearDown() {
        if (offHeapArena != null) {
            offHeapArena.close();
        }
    }

    @Benchmark
    public Location[] b01_java_objects_splitmix() {
        SplitMix64 rng = new SplitMix64(seed++);
        Location[] locations = new Location[count];
        for (int i = 0; i < count; i++) {
            locations[i] = new Location(rng.nextRange(0.0, 100.0), rng.nextRange(100.0, 200.0));
        }
        return locations;
    }

    @Benchmark
    public Location[] b02_java_objects_threadLocalRandom() {
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        Location[] locations = new Location[count];
        for (int i = 0; i < count; i++) {
            locations[i] = new Location(rng.nextDouble(0.0, 100.0), rng.nextDouble(100.0, 200.0));
        }
        return locations;
    }

    @Benchmark
    public double[] b03_java_doubleArray_splitmix() {
        SplitMix64 rng = new SplitMix64(seed++);
        double[] out = doubleBuffer;
        for (int i = 0; i < count; i++) {
            out[i * 2] = rng.nextRange(0.0, 100.0);
            out[i * 2 + 1] = rng.nextRange(100.0, 200.0);
        }
        return out;
    }

    @Benchmark
    public Location[] b04_jni_objects_naive() {
        return NativeBridge.getLocationsNaive(count, seed++);
    }

    @Benchmark
    public Location[] b05_jni_objects_cached() {
        return NativeBridge.getLocationsCached(count, seed++);
    }

    @Benchmark
    public double[] b06_jni_doubleArray_region() {
        NativeBridge.fillDoubleArrayRegion(doubleBuffer, count, seed++);
        return doubleBuffer;
    }

    @Benchmark
    public double[] b07_jni_doubleArray_critical() {
        NativeBridge.fillDoubleArrayCritical(doubleBuffer, count, seed++);
        return doubleBuffer;
    }

    @Benchmark
    public ByteBuffer b08_jni_directBuffer() {
        NativeBridge.fillDirectBuffer(directByteBuffer, count, seed++);
        return directByteBuffer;
    }

    @Benchmark
    public MemorySegment b09_panama_offHeap_standard() {
        PanamaBridge.fillOffHeapStandard(offHeapSegment, count, seed++);
        return offHeapSegment;
    }

    @Benchmark
    public MemorySegment b10_panama_offHeap_critical() {
        PanamaBridge.fillOffHeapCritical(offHeapSegment, count, seed++);
        return offHeapSegment;
    }

    @Benchmark
    public double[] b11_panama_heapArray_critical() {
        PanamaBridge.fillHeapSegmentCritical(heapSegment, count, seed++);
        return doubleBuffer;
    }
}
