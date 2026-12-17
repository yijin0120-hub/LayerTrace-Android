// Copyright 2026 YiJin (易劲)
// SPDX-License-Identifier: Apache-2.0
#include <android/bitmap.h>
#include <jni.h>
#include <limits>
#include <vector>
#include "trace_raster.h"
#include "bench_surface.h"

extern "C" JNIEXPORT jboolean JNICALL
Java_com_layerview_local_BenchRaster_project(JNIEnv* env, jobject, jobject mesh, jobject paths,
        jint count, jdoubleArray pose, jintArray colors, jint w, jint h, jboolean animation, jobject map) {
    using namespace layertrace::bench;
    if (w<1 || h<1 || w>1440 || h>1440 || count!=jint(Segments) ||
        env->GetArrayLength(pose)!=13 || env->GetArrayLength(colors)!=7 ||
        env->GetDirectBufferCapacity(paths)<jlong(count)*24 ||
        env->GetDirectBufferCapacity(map)!=jlong(w)*h*8) return false;
    auto* data=static_cast<const uint8_t*>(env->GetDirectBufferAddress(mesh));
    auto* moves=static_cast<const float*>(env->GetDirectBufferAddress(paths));
    auto* pixels=static_cast<uint32_t*>(env->GetDirectBufferAddress(map));
    if (!data || !moves || !pixels) return false;
    double camera[13];
    jint palette[7];
    env->GetDoubleArrayRegion(pose,0,13,camera);
    env->GetIntArrayRegion(colors,0,7,palette);
    for (double v:camera) if (!std::isfinite(v) || std::abs(v)>1e7) return false;
    if (camera[3]<1e-6 || camera[8]!=0) return false;
    auto* depth=reinterpret_cast<float*>(pixels+w*h);
    std::fill_n(pixels,w*h,0u);
    std::fill_n(depth,w*h,-std::numeric_limits<float>::infinity());
    try {
        Surface surface{{pixels,depth,w,h,camera}};
        if (!surface.draw(data,env->GetDirectBufferCapacity(mesh))) return false;
        Paths index(moves,count);
        surface.colorize(index,animation ? nullptr : reinterpret_cast<const uint32_t*>(palette));
        return true;
    } catch (const std::bad_alloc&) { return false; }
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_layerview_local_Raster_draw(JNIEnv *env, jobject, jobject bitmap, jobject memory,
                                    jint first, jint detail, jint end, jdoubleArray pose, jintArray colors, jint hidden,
                                    jobject travel, jint travelFirst, jint travelEnd,
                                    jobject history, jboolean clear, jint partial, jdouble fraction,
                                    jobject surface, jint completed) {
    AndroidBitmapInfo info{};
    if (AndroidBitmap_getInfo(env, bitmap, &info) || info.format != ANDROID_BITMAP_FORMAT_RGBA_8888 ||
        info.width > 2048 || info.height > 2048 || !info.width || !info.height || info.stride != 4 * info.width ||
        env->GetArrayLength(pose) != 13 || env->GetArrayLength(colors) != 7 ||
        travelFirst < 0 || travelEnd < travelFirst || jlong(travelEnd)*24 > env->GetDirectBufferCapacity(travel) ||
        first < 0 || detail < first || detail > end || jlong(end) * 24 > env->GetDirectBufferCapacity(memory) ||
        !(fraction >= 0 && fraction <= 1) ||
        (partial == 1 && (jlong(end)+1)*24 > env->GetDirectBufferCapacity(memory)) ||
        (partial == 2 && (jlong(travelEnd)+1)*24 > env->GetDirectBufferCapacity(travel))) return false;
    auto *moves = static_cast<const float *>(env->GetDirectBufferAddress(memory));
    auto *hops = static_cast<const float *>(env->GetDirectBufferAddress(travel));
    if (!moves || !hops) return false;
    double camera[13];
    jint palette[7];
    env->GetDoubleArrayRegion(pose, 0, 13, camera);
    env->GetIntArrayRegion(colors, 0, 7, palette);
    for (auto v : camera) if (!std::isfinite(v)) return false;
    size_t n = info.width * info.height;
    // The per-view direct buffer is accessed exclusively on the serial renderer.
    // Only completed segments enter it. Scrubbing backwards invalidates both planes.
    uint32_t *saved = nullptr;
    std::vector<float> scratch;
    if (history) {
        if (env->GetDirectBufferCapacity(history) < jlong(n)*8) return false;
        saved = static_cast<uint32_t *>(env->GetDirectBufferAddress(history));
        if (!saved) return false;
    } else scratch.resize(n);
    auto *depth = saved ? reinterpret_cast<float *>(saved + n) : scratch.data();
    void *address = nullptr;
    if (AndroidBitmap_lockPixels(env, bitmap, &address)) return false;
    auto *pixels = static_cast<uint32_t *>(address);
    if (!saved || clear) {
        std::fill_n(saved ? saved : pixels, n, 0u);
        std::fill_n(depth, n, -std::numeric_limits<float>::infinity());
    }
    layertrace::Raster view{saved ? saved : pixels,depth,int(info.width),int(info.height),camera};
    // Shell mode keeps all selected roles on the active layer. Role 0 includes overhang walls.
    auto *rgb = reinterpret_cast<uint32_t *>(palette);
    if (detail > first) view.append(moves + first * 6, detail - first, rgb, 6, hidden | 0x3Eu, 6);
    view.append(moves + detail * 6, end - detail, rgb, 6, hidden, 6);
    if (travelEnd > travelFirst)
        view.append(hops + travelFirst * 6, travelEnd - travelFirst, rgb, 7, 0, 6);
    if (saved) std::copy_n(saved, n, pixels);
    if (surface) layertrace::bench::compose(layertrace::bench::reference(env,surface,n),
        view.width,view.height,completed,camera[2],camera[10],camera[3],camera[6],camera[7],
        depth,pixels,nullptr,[](int,int){ return 0u; });
    if (fraction > 0 && (partial == 1 || partial == 2)) {
        float segment[6];
        std::copy_n(partial == 1 ? moves + end * 6 : hops + travelEnd * 6, 6, segment);
        for (int i=0; i<2; ++i) segment[i+2] = segment[i] + (segment[i+2]-segment[i])*fraction;
        layertrace::Raster foreground{pixels,depth,int(info.width),int(info.height),camera,false};
        foreground.append(segment,1,rgb,7,hidden,6);
    }
    // Canvas expects premultiplied RGBA.
    for (size_t i=0; i<n; i++) {
        const auto p=pixels[i], a=p>>24;
        if (a && a!=255) {
            auto mul=[a](uint32_t c){ return ((c&255)*a+127)/255; };
            pixels[i]=(a<<24)|(mul(p>>16)<<16)|(mul(p>>8)<<8)|mul(p);
        }
    }
    AndroidBitmap_unlockPixels(env, bitmap);
    return true;
}
