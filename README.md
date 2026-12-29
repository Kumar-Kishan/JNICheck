# JNICheck

A modern [JMH](https://github.com/openjdk/jmh) benchmark suite comparing **Pure Java**, **JNI**, and **Project Panama (Foreign Function & Memory API)** for generating batches of random `(latitude, longitude)` locations — evaluated side-by-side on **HotSpot (Eclipse Temurin 25 LTS)** and **GraalVM Community 25**.

## What Was Fixed From the Original Benchmark

The original version of this repo used a naive `System.nanoTime()` microbenchmark with several classic pitfalls that skewed results:

1. **Cold JVM & single iteration:** The loop executed `break;` on `i = 1` with zero JIT warmup, measuring interpreter/classloading latency instead of steady-state performance.
2. **Unfair PRNG comparison:** Java allocated `new Random()` on *every single double* (two `Random` objects per `Location`), while C++ called `rand()` (which takes a global lock on Windows/glibc and produces low-precision output).
3. **JNI anti-patterns & bugs:**
   - Called `FindClass("LLocation;")` (non-standard JNI descriptor syntax) and `GetMethodID` on every invocation instead of caching in `JNI_OnLoad`.
   - Never called `DeleteLocalRef` inside the loop, leaking local references on every iteration and risking JNI local-ref table overflow at large `count`.
   - Constructed Java objects via per-element `NewObject` + `SetObjectArrayElement` callbacks instead of bulk primitive transfer.
4. **Hardcoded broken build script:** `compile.sh` pointed at a non-existent `/usr/lib/jvm/java-9-oracle/linclude/linux` path without compiler optimization (`-O3`/`/O2`).

## Benchmark Suite Design

All deterministic benchmarks implement an **identical `SplitMix64` PRNG** in both Java (`SplitMix64.java`) and C++ (`splitmix64.hpp`) using the same IEEE-754 double conversion `(u64 >>> 11) * 0x1.0p-53`. `CorrectnessTest` verifies **bit-for-bit identical** output across every implementation for the same seed.

| Benchmark | Approach | Memory / Transfer Strategy |
|---|---|---|
| `b01_java_objects_splitmix` | Pure Java | Allocates `Location[count]` with `SplitMix64` |
| `b02_java_objects_threadLocalRandom` | Pure Java | Allocates `Location[count]` with `ThreadLocalRandom` |
| `b03_java_doubleArray_splitmix` | Pure Java | Fills pre-allocated `double[2 * count]` (zero GC) |
| `b04_jni_objects_naive` | JNI | `FindClass`/`GetMethodID` every call + `NewObject` + `DeleteLocalRef` |
| `b05_jni_objects_cached` | JNI | Cached global `jclass` & `jmethodID` in `JNI_OnLoad` + `DeleteLocalRef` |
| `b06_jni_doubleArray_region` | JNI | Fills C++ TLS buffer + bulk `SetDoubleArrayRegion` copy |
| `b07_jni_doubleArray_critical` | JNI | Zero-copy pinned Java `double[]` via `GetPrimitiveArrayCritical` |
| `b08_jni_directBuffer` | JNI | Zero-copy off-heap `DirectByteBuffer` via `GetDirectBufferAddress` |
| `b09_panama_offHeap_standard` | Panama FFM | Standard `Linker.downcallHandle` into off-heap `MemorySegment` |
| `b10_panama_offHeap_critical` | Panama FFM | `Linker.Option.critical(false)` into off-heap `MemorySegment` |
| `b11_panama_heapArray_critical` | Panama FFM | `Linker.Option.critical(true)` directly into Java `double[]` |

## Toolchain & Setup (`mise`)

This repo includes a [`mise.toml`](mise.toml) pinning JDK 25 and Maven 3.9.16, and supports running comparisons across HotSpot and GraalVM:

```powershell
# Install toolchains via mise
mise install
mise install java@graalvm-community-25
```

Requires **CMake 3.25+** and a **C++20 compiler** (MSVC via Visual Studio Build Tools on Windows, or GCC/Clang on Linux/macOS).

## Build, Test & Run

### Windows (PowerShell)

```powershell
# 1. Build native jnicheck.dll (Release) + compile JMH fat JAR + run bit-parity tests
.\build.ps1

# 2. Run full JMH comparison on both HotSpot 25 and GraalVM Community 25
.\run-benchmarks.ps1

# Optional: full publication-grade run with GC profiler
.\run-benchmarks.ps1 -WarmupIterations 3 -MeasurementIterations 5 -Forks 2 -WithGcProfiler
```

### Linux / macOS

```bash
cmake -S . -B build/cmake -DCMAKE_BUILD_TYPE=Release
cmake --build build/cmake
mvn clean package

# Run on HotSpot
mise exec java@temurin-25 -- java -jar target/benchmarks.jar

# Run on GraalVM
mise exec java@graalvm-community-25 -- java -jar target/benchmarks.jar
```

## Benchmark Results (HotSpot 25 vs GraalVM 25)

**Environment:** AMD Ryzen 7 9800X3D (8C/16T), Windows 11 (NT 10.0.26300), MSVC 19.52 (`/O2`), JMH 1.37 (`-wi 3 -w 500ms -i 3 -r 500ms -f 1`, `AverageTime`, **lower is better**).

- **HotSpot:** Eclipse Temurin OpenJDK `25.0.5.1+2-LTS` (C2 JIT)
- **GraalVM:** GraalVM Community Edition `25.0.2+10-jvmci-b01` (Graal JIT)

### `count = 1` (Call Boundary Latency, `ns/op`)

| Benchmark | HotSpot 25 (`ns/op`) | GraalVM 25 (`ns/op`) |
|---|---:|---:|
| `b03_java_doubleArray_splitmix` | 3.13 | **1.82** |
| `b11_panama_heapArray_critical` | **3.45** | 3.70 |
| `b10_panama_offHeap_critical` | 3.98 | **3.73** |
| `b01_java_objects_splitmix` | **4.49** | 6.11 |
| `b02_java_objects_threadLocalRandom` | 6.26 | **5.66** |
| `b09_panama_offHeap_standard` | **7.73** | 7.85 |
| `b06_jni_doubleArray_region` | **15.59** | 17.21 |
| `b08_jni_directBuffer` | 17.55 | **17.39** |
| `b07_jni_doubleArray_critical` | **21.78** | 22.36 |
| `b05_jni_objects_cached` | 104.29 | **102.29** |
| `b04_jni_objects_naive` | 364.09 | **324.46** |

### `count = 100` (Medium Batch, `ns/op`)

| Benchmark | HotSpot 25 (`ns/op`) | GraalVM 25 (`ns/op`) |
|---|---:|---:|
| `b11_panama_heapArray_critical` | **127.62** | 131.71 |
| `b10_panama_offHeap_critical` | 130.03 | **129.48** |
| `b03_java_doubleArray_splitmix` | 175.97 | **130.25** |
| `b09_panama_offHeap_standard` | **132.93** | 134.97 |
| `b08_jni_directBuffer` | **140.08** | 144.17 |
| `b07_jni_doubleArray_critical` | **144.45** | 146.43 |
| `b06_jni_doubleArray_region` | **196.07** | 208.08 |
| `b01_java_objects_splitmix` | 364.63 | **318.52** |
| `b02_java_objects_threadLocalRandom` | 487.45 | **418.07** |
| `b05_jni_objects_cached` | **7,538.74** | 7,819.08 |
| `b04_jni_objects_naive` | 7,859.61 | **7,576.92** |

### `count = 10,000` (Large Batch Throughput, `ns/op`)

| Benchmark | HotSpot 25 (`ns/op`) | GraalVM 25 (`ns/op`) |
|---|---:|---:|
| `b09_panama_offHeap_standard` | 12,290 | **12,263** |
| `b03_java_doubleArray_splitmix` | 16,909 | **12,633** |
| `b07_jni_doubleArray_critical` | 12,671 | **12,668** |
| `b08_jni_directBuffer` | **12,724** | 12,746 |
| `b11_panama_heapArray_critical` | **12,732** | 12,837 |
| `b10_panama_offHeap_critical` | **12,734** | 12,781 |
| `b06_jni_doubleArray_region` | **16,672** | 17,012 |
| `b01_java_objects_splitmix` | 27,718 | **26,190** |
| `b02_java_objects_threadLocalRandom` | 48,387 | **40,018** |
| `b04_jni_objects_naive` | 737,167 | **732,037** |
| `b05_jni_objects_cached` | 808,364 | **749,973** |

## Key Takeaways

1. **Creating Java objects from JNI is ~27–29× slower than Pure Java:** At `count = 10,000`, `b04`/`b05` (~732–808 µs) are crushed by pure Java `Location[]` (`26–28 µs`). Caching `jclass`/`jmethodID` saves ~260 ns at `count = 1` (3.5× faster), but is completely drowned out by per-element `NewObject` + `SetObjectArrayElement` JNI callback overhead at scale.
2. **Project Panama FFM crushes JNI on call boundary latency:** At `count = 1`, standard Panama FFM (`7.7 ns`) is **>2× faster** than JNI `DirectByteBuffer` (`17.5 ns`), and `Linker.Option.critical(true)` on a Java `double[]` (`3.45 ns`) is **~5–6× faster** than JNI `GetPrimitiveArrayCritical` (`21.8 ns`).
3. **Zero-copy native transfer is ~60× faster than JNI `Object[]`:** Switching from per-object JNI callbacks to flat primitive arrays (`GetPrimitiveArrayCritical`, `DirectByteBuffer`, or Panama `MemorySegment`) drops `count = 10,000` from ~750 µs down to ~12.3–12.8 µs.
4. **GraalVM 25 closes the gap with C++ in Pure Java:** While HotSpot C2's pure Java `double[]` loop (`16.9 µs`) trails MSVC `/O2` C++ (`12.3–12.7 µs`) by ~25%, **GraalVM 25's Graal JIT compiles the exact same Java `SplitMix64` loop to `12.6 µs`** — effectively matching native C++ with zero native interop!
