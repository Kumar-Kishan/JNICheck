package io.github.jnicheck;

import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * JNI bridge for the native {@code jnicheck} library.
 */
public final class NativeBridge {
    private static final String LIB_NAME = "jnicheck";
    private static final Path LOADED_LIBRARY_PATH;

    static {
        LOADED_LIBRARY_PATH = resolveAndLoadLibrary();
    }

    private NativeBridge() {}

    private static Path resolveAndLoadLibrary() {
        String mappedName = System.mapLibraryName(LIB_NAME);

        // 1. Explicit directory property (-Djnicheck.lib.dir=...)
        String configuredDir = System.getProperty("jnicheck.lib.dir");
        if (configuredDir != null && !configuredDir.isBlank()) {
            Path candidate = Path.of(configuredDir, mappedName).toAbsolutePath().normalize();
            if (Files.isRegularFile(candidate)) {
                System.load(candidate.toString());
                return candidate;
            }
        }

        // 2. Default CMake output directory relative to working directory
        Path defaultCandidate = Path.of("build", "native", mappedName).toAbsolutePath().normalize();
        if (Files.isRegularFile(defaultCandidate)) {
            System.load(defaultCandidate.toString());
            return defaultCandidate;
        }

        // 3. Fallback to java.library.path
        System.loadLibrary(LIB_NAME);
        return null;
    }

    public static Path getLoadedLibraryPath() {
        return LOADED_LIBRARY_PATH;
    }

    public static native Location[] getLocationsNaive(int count, long seed);

    public static native Location[] getLocationsCached(int count, long seed);

    public static native void fillDoubleArrayRegion(double[] out, int count, long seed);

    public static native void fillDoubleArrayCritical(double[] out, int count, long seed);

    public static native void fillDirectBuffer(ByteBuffer directBuffer, int count, long seed);
}
