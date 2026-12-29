#include <jni.h>
#include <cstdint>
#include <vector>

#include "splitmix64.hpp"

#ifdef _WIN32
#define JNICHECK_EXPORT __declspec(dllexport)
#else
#define JNICHECK_EXPORT __attribute__((visibility("default")))
#endif

namespace {

jclass g_locationClass = nullptr;
jmethodID g_locationCtor = nullptr;

// Reused per-thread staging buffer for SetDoubleArrayRegion so we measure JNI transfer,
// not OS heap allocation noise on every call.
thread_local std::vector<jdouble> tls_double_buffer;

} // namespace

extern "C" {

JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM* vm, void* /*reserved*/) {
    JNIEnv* env = nullptr;
    if (vm->GetEnv(reinterpret_cast<void**>(&env), JNI_VERSION_21) != JNI_OK) {
        return JNI_ERR;
    }

    jclass localClass = env->FindClass("io/github/jnicheck/Location");
    if (localClass == nullptr) {
        return JNI_ERR;
    }

    g_locationClass = static_cast<jclass>(env->NewGlobalRef(localClass));
    env->DeleteLocalRef(localClass);
    if (g_locationClass == nullptr) {
        return JNI_ERR;
    }

    g_locationCtor = env->GetMethodID(g_locationClass, "<init>", "(DD)V");
    if (g_locationCtor == nullptr) {
        env->DeleteGlobalRef(g_locationClass);
        g_locationClass = nullptr;
        return JNI_ERR;
    }

    return JNI_VERSION_21;
}

JNIEXPORT void JNICALL JNI_OnUnload(JavaVM* vm, void* /*reserved*/) {
    JNIEnv* env = nullptr;
    if (vm->GetEnv(reinterpret_cast<void**>(&env), JNI_VERSION_21) == JNI_OK) {
        if (g_locationClass != nullptr) {
            env->DeleteGlobalRef(g_locationClass);
            g_locationClass = nullptr;
            g_locationCtor = nullptr;
        }
    }
}

/**
 * Naive JNI approach (mirrors the original Hello.cpp, but fixes local-ref leaks
 * via DeleteLocalRef so large counts don't overflow the JNI local reference table,
 * and uses the same SplitMix64 PRNG for an apples-to-apples comparison).
 */
JNIEXPORT jobjectArray JNICALL
Java_io_github_jnicheck_NativeBridge_getLocationsNaive(
        JNIEnv* env, jclass /*clazz*/, jint count, jlong seed) {
    jclass locationClass = env->FindClass("io/github/jnicheck/Location");
    if (locationClass == nullptr) {
        return nullptr;
    }
    jmethodID ctor = env->GetMethodID(locationClass, "<init>", "(DD)V");
    if (ctor == nullptr) {
        env->DeleteLocalRef(locationClass);
        return nullptr;
    }

    jobjectArray locations = env->NewObjectArray(count, locationClass, nullptr);
    if (locations == nullptr) {
        env->DeleteLocalRef(locationClass);
        return nullptr;
    }

    jnicheck::SplitMix64 rng(static_cast<uint64_t>(seed));
    for (jint i = 0; i < count; ++i) {
        double lat = rng.next_range(0.0, 100.0);
        double lon = rng.next_range(100.0, 200.0);
        jobject obj = env->NewObject(locationClass, ctor, lat, lon);
        if (obj == nullptr) {
            env->DeleteLocalRef(locationClass);
            return nullptr;
        }
        env->SetObjectArrayElement(locations, i, obj);
        env->DeleteLocalRef(obj);
    }

    env->DeleteLocalRef(locationClass);
    return locations;
}

/**
 * Optimized JNI Object[] creation: uses jclass/jmethodID cached in JNI_OnLoad
 * and frees local references on every iteration.
 */
JNIEXPORT jobjectArray JNICALL
Java_io_github_jnicheck_NativeBridge_getLocationsCached(
        JNIEnv* env, jclass /*clazz*/, jint count, jlong seed) {
    jobjectArray locations = env->NewObjectArray(count, g_locationClass, nullptr);
    if (locations == nullptr) {
        return nullptr;
    }

    jnicheck::SplitMix64 rng(static_cast<uint64_t>(seed));
    for (jint i = 0; i < count; ++i) {
        double lat = rng.next_range(0.0, 100.0);
        double lon = rng.next_range(100.0, 200.0);
        jobject obj = env->NewObject(g_locationClass, g_locationCtor, lat, lon);
        if (obj == nullptr) {
            return nullptr;
        }
        env->SetObjectArrayElement(locations, i, obj);
        env->DeleteLocalRef(obj);
    }

    return locations;
}

/**
 * Bulk JNI primitive transfer using SetDoubleArrayRegion.
 * Avoids per-object JVM callbacks completely; copies native buffer into Java double[].
 */
JNIEXPORT void JNICALL
Java_io_github_jnicheck_NativeBridge_fillDoubleArrayRegion(
        JNIEnv* env, jclass /*clazz*/, jdoubleArray outArray, jint count, jlong seed) {
    const size_t totalDoubles = static_cast<size_t>(count) * 2;
    if (tls_double_buffer.size() < totalDoubles) {
        tls_double_buffer.resize(totalDoubles);
    }

    jnicheck::fill_locations_buffer(
            tls_double_buffer.data(), static_cast<int32_t>(count), static_cast<uint64_t>(seed));
    env->SetDoubleArrayRegion(outArray, 0, count * 2, tls_double_buffer.data());
}

/**
 * Zero-copy JNI primitive array fill using GetPrimitiveArrayCritical.
 * Pins the Java double[] directly in GC (no intermediate copy on HotSpot/GraalVM).
 */
JNIEXPORT void JNICALL
Java_io_github_jnicheck_NativeBridge_fillDoubleArrayCritical(
        JNIEnv* env, jclass /*clazz*/, jdoubleArray outArray, jint count, jlong seed) {
    auto* ptr = static_cast<double*>(env->GetPrimitiveArrayCritical(outArray, nullptr));
    if (ptr == nullptr) {
        return;
    }

    jnicheck::fill_locations_buffer(ptr, static_cast<int32_t>(count), static_cast<uint64_t>(seed));
    env->ReleasePrimitiveArrayCritical(outArray, ptr, 0);
}

/**
 * Zero-copy off-heap JNI fill using DirectByteBuffer via GetDirectBufferAddress.
 */
JNIEXPORT void JNICALL
Java_io_github_jnicheck_NativeBridge_fillDirectBuffer(
        JNIEnv* env, jclass /*clazz*/, jobject directBuffer, jint count, jlong seed) {
    auto* ptr = static_cast<double*>(env->GetDirectBufferAddress(directBuffer));
    if (ptr == nullptr) {
        return;
    }

    jnicheck::fill_locations_buffer(ptr, static_cast<int32_t>(count), static_cast<uint64_t>(seed));
}

/**
 * Plain C ABI entry point invoked directly by Java's Project Panama FFM API
 * (standard downcall, critical(false) off-heap, and critical(true) heap array).
 */
JNICHECK_EXPORT void jnicheck_fill_locations(double* out, int32_t count, uint64_t seed) noexcept {
    jnicheck::fill_locations_buffer(out, count, seed);
}

} // extern "C"
