package io.github.jnicheck;

import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SymbolLookup;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;
import java.nio.file.Path;

/**
 * Project Panama Foreign Function &amp; Memory (FFM) bridge calling {@code jnicheck_fill_locations}.
 */
public final class PanamaBridge {
    private static final String SYMBOL_NAME = "jnicheck_fill_locations";

    private static final MethodHandle FILL_STANDARD;
    private static final MethodHandle FILL_CRITICAL_OFFHEAP;
    private static final MethodHandle FILL_CRITICAL_HEAP;

    static {
        Linker linker = Linker.nativeLinker();
        Path libPath = NativeBridge.getLoadedLibraryPath();
        SymbolLookup lookup = (libPath != null)
                ? SymbolLookup.libraryLookup(libPath, Arena.global())
                : SymbolLookup.loaderLookup();

        MemorySegment symbol = lookup.find(SYMBOL_NAME)
                .orElseThrow(() -> new UnsatisfiedLinkError("Symbol not found: " + SYMBOL_NAME));

        FunctionDescriptor descriptor = FunctionDescriptor.ofVoid(
                ValueLayout.ADDRESS,
                ValueLayout.JAVA_INT,
                ValueLayout.JAVA_LONG
        );

        FILL_STANDARD = linker.downcallHandle(symbol, descriptor);
        FILL_CRITICAL_OFFHEAP = linker.downcallHandle(symbol, descriptor, Linker.Option.critical(false));
        FILL_CRITICAL_HEAP = linker.downcallHandle(symbol, descriptor, Linker.Option.critical(true));
    }

    private PanamaBridge() {}

    public static void fillOffHeapStandard(MemorySegment segment, int count, long seed) {
        try {
            FILL_STANDARD.invokeExact(segment, count, seed);
        } catch (Throwable t) {
            throw new RuntimeException(t);
        }
    }

    public static void fillOffHeapCritical(MemorySegment segment, int count, long seed) {
        try {
            FILL_CRITICAL_OFFHEAP.invokeExact(segment, count, seed);
        } catch (Throwable t) {
            throw new RuntimeException(t);
        }
    }

    public static void fillHeapSegmentCritical(MemorySegment heapSegment, int count, long seed) {
        try {
            FILL_CRITICAL_HEAP.invokeExact(heapSegment, count, seed);
        } catch (Throwable t) {
            throw new RuntimeException(t);
        }
    }
}
