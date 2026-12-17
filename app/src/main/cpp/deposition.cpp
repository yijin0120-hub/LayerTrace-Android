// Copyright 2026 YiJin (易劲)
// SPDX-License-Identifier: Apache-2.0
#include <android/bitmap.h>
#include <jni.h>
#include <algorithm>
#include <cmath>
#include <cstdint>
#include <limits>
#include <vector>
#include "bench_surface.h"

namespace {
using Pixel = uint32_t;
struct Point {
    float x, y, z;
    Point operator+(Point v) const { return {x+v.x, y+v.y, z+v.z}; }
    Point operator-(Point v) const { return {x-v.x, y-v.y, z-v.z}; }
    Point operator*(float a) const { return {x*a,y*a,z*a}; }
};

Pixel shade(unsigned rgb, float light) {
    auto channel=[light](unsigned x) { return unsigned(std::min(255.f,(x&255)*light)); };
    return 0xff000000u | channel(rgb>>16) | (channel(rgb>>8)<<8) | (channel(rgb)<<16);
}

// Orthographic image coordinates with a linear depth channel. All lengths passed
// to the print head and the swept bead geometry are in millimeters.
struct Scene {
    int w,h;
    Pixel* pixels;
    float* depth;
    const float* p;

    Point vector(float x,float y,float z) const {
        const float f=x*p[5]+y*p[4];
        return {(x*p[4]-y*p[5])*p[3], -(f*p[6]+z*p[7])*p[3], z*p[6]-f*p[7]};
    }
    Point project(float x,float y,float z) const {
        return vector(x-p[0],y-p[1],z-p[2])+Point{p[8],p[9],0};
    }

    // Interpolate depth along both edges, then across the scanline. Clip before
    // converting to integers so long out-of-frame moves do not expand the loop.
    void triangle(Point a,Point b,Point c,Pixel color) const {
        if (a.y>b.y) std::swap(a,b);
        if (b.y>c.y) std::swap(b,c);
        if (a.y>b.y) std::swap(a,b);
        if (c.y<=0 || a.y>=h || c.y-a.y<1e-6f) return;
        const int top=int(std::ceil(std::max(0.f,a.y)));
        const int bottom=int(std::ceil(std::min(float(h),c.y)));
        if (top>=bottom) return;
        const Point ac=(c-a)*(1.f/(c.y-a.y));
        const Point ab=(b-a)*(1.f/std::max(.000001f,b.y-a.y));
        const Point bc=(c-b)*(1.f/std::max(.000001f,c.y-b.y));
        for (int y=top;y<bottom;++y) {
            Point l=a+ac*(y-a.y);
            Point r=y<b.y ? a+ab*(y-a.y) : b+bc*(y-b.y);
            if(l.x>r.x) std::swap(l,r);
            if(r.x<=0 || l.x>=w || r.x-l.x<1e-6f) continue;
            const int start=int(std::ceil(std::max(0.f,l.x)));
            const int stop=int(std::ceil(std::min(float(w),r.x)));
            const float dz=(r.z-l.z)/(r.x-l.x);
            float z=l.z+dz*(start-l.x);
            for (int x=start;x<stop;++x,z+=dz) {
                const int k=y*w+x;
                if(z<depth[k]) continue;
                depth[k]=z;
                pixels[k]=color;
            }
        }
    }

    void quad(Point a,Point b,Point c,Point d,Pixel color) const {
        triangle(a,b,c,color);
        triangle(a,c,d,color);
    }

    Pixel bedPixel(int x,int y) const {
        const Point center=project(p[0],p[1],p[10]);
        const float thickness=std::clamp(p[13]*.14f*p[3],3.f,12.f);
        const float pitch=p[6];
        const float forward=(center.y-y)/(p[3]*pitch);
        const float across=(x-center.x)/p[3];
        const float u=across*p[4]+forward*p[5];
        const float v=-across*p[5]+forward*p[4];
        const float margin=std::min(p[11]-std::abs(u),p[12]-std::abs(v));
        const float dx=float(x)/w-.5f,dy=float(y)/h-.48f;
        Pixel color=shade(0x173932,1.f-.9f*(dx*dx+dy*dy));
        if (margin>=0) {
            const float gu=std::abs(u-std::round(u/p[13])*p[13]);
            const float gv=std::abs(v-std::round(v/p[13])*p[13]);
            const float edge=margin*p[3];
            const float grid=std::min(gu,gv)*p[3];
            color=shade(edge<1.7f ? 0x72b699 : 0x284942,
                1.f-.18f*dy+std::max(0.f,1.35f-grid)*.56f);
        } else if (margin*p[3]*pitch>=-thickness) {
            const float f=forward+thickness/(p[3]*pitch);
            if(std::abs(across*p[4]+f*p[5])<=p[11] && std::abs(-across*p[5]+f*p[4])<=p[12])
                color=shade(0x0f241e,1.f);
        }
        return color;
    }

    void bed() const {
        for(int y=0;y<h;++y) {
            for(int x=0;x<w;++x) {
                const int i=y*w+x;
                pixels[i]=bedPixel(x,y);
                depth[i]=-std::numeric_limits<float>::infinity();
            }
        }
    }

    void bead(const float* m,const float* dims,float fraction) const {
        const float dx=m[2]-m[0],dy=m[3]-m[1];
        const float len=std::sqrt(dx*dx+dy*dy);
        if(len<1e-7f || fraction<=0) return;
        const float vx=dx/len,vy=dy/len;
        const float radius=std::max(.50f/p[3],.42f*(m[5]==0 ? dims[1] : dims[2]));
        const float rise=dims[0]*.5f;
        const Point a=project(m[0],m[1],m[4]-rise);
        const Point along=vector(vx,vy,0);
        const Point b=a+along*(len*fraction);
        const float pad=(radius+rise)*p[3]*2+2;
        if(std::max(a.x,b.x)<-pad || std::min(a.x,b.x)>w+pad ||
           std::max(a.y,b.y)<-pad || std::min(a.y,b.y)>h+pad) return;

        // A flattened octagonal cross-section has a broad contact patch and curved shoulders.
        // Adjacent paths overlap at joints. End caps close both exposed ends of a run.
        const Point across=vector(-vy,vx,0);
        const Point vertical=vector(0,0,1);
        const Point side=across*radius;
        const Point up=vertical*rise;
        const Point join=along*std::min(.32f*radius,.45f*len*fraction);
        const Point head=a-join,tail=b+(fraction==1.f ? join : Point{0,0,0});
        const float face=across.z>=0 ? 1.f : -1.f;
        const float light=.93f+.07f*std::abs(vx*p[4]-vy*p[5]);
        const unsigned base=0x80e8b7;
        const Point outer=side*face;
        const Point edge=outer*.68f;
        auto wall=[&](Point u,Point v,float value) {
            quad(head+u,tail+u,tail+v,head+v,shade(base,value*light));
        };
        wall(up-edge,up+edge,1.04f);
        wall(up+edge,outer+up*.42f,1.04f);
        wall(outer+up*.42f,outer-up*.42f,.91f);
        wall(outer-up*.42f,edge-up,.73f);
        if (std::abs(across.z)<p[6]*.62f) wall(up-edge,up*.42f-outer,.86f);
        const Point cap=along.z>0 ? tail : head;
        const Pixel endColor=shade(base,.75f+.14f*std::abs(along.z));
        quad(cap+up-edge,cap+up+edge,cap-up+edge,cap-up-edge,endColor);
        for(float sign : {-1.f,1.f}) {
            const Point rim=cap+outer*sign;
            const Point inner=cap+edge*sign;
            quad(inner+up,rim+up*.42f,rim-up*.42f,inner-up,endColor);
        }
    }

    // Estimate the larger surface normal from neighboring depth samples. At a
    // silhouette use the center depth instead of mixing in the distant background.
    void lightSurface(const Pixel* source) const {
        const int r=std::clamp(std::min(w,h)/155,2,8);
        const float scale=p[3]/r;
        for(int y=r;y<h-r;++y) for(int x=r;x<w-r;++x) {
            const int k=y*w+x;
            const float center=depth[k];
            if(!std::isfinite(center)) continue;
            auto delta=[&](int i) {
                const float d=(depth[i]-center)*scale;
                return std::abs(d)>6.f ? 0.f : d;
            };
            const float a=delta(k-r), b=delta(k+r), c=delta(k-r*w), d=delta(k+r*w);
            const float dx=(b-a)*.5f,dy=(d-c)*.5f;
            const float lambert=(.50f*dx+.74f*dy+.45f)/std::sqrt(1+dx*dx+dy*dy);
            const float occlusion=std::clamp((a+b+c+d)*.055f,0.f,.21f);
            const float light=.52f+.58f*std::max(0.f,lambert)-occlusion;
            const Pixel p0=source[k],p1=source[k-1],p2=source[k+1],p3=source[k-w],p4=source[k+w];
            auto channel=[&](int shift) {
                const float average=(((p0>>shift)&255)*4 + ((p1>>shift)&255) + ((p2>>shift)&255)
                    + ((p3>>shift)&255) + ((p4>>shift)&255))*.125f;
                return unsigned(std::min(255.f,average*light))<<shift;
            };
            pixels[k]=0xff000000u|channel(0)|channel(8)|channel(16);
        }
    }

    void nozzle(const float* tip) const {
        const Point base=project(tip[0],tip[1],tip[2]);
        const float unit=std::clamp(p[14]*.031f*p[3],std::min(w,h)*.013f,
                                    std::min(w,h)*.023f)/p[3];
        const Point up=vector(0,0,unit);
        const unsigned brass=tip[3]<0 ? 0x82bcff : 0xffbd52;
        auto band=[&](float z,float bottom,float top,float to,unsigned color,int sides=20) {
            const float delta=6.2831853f/sides;
            Point last=vector(unit,0,0);
            for(int i=1;i<=sides;++i) {
                const float a=delta*i;
                const Point next=vector(unit*std::cos(a),unit*std::sin(a),0);
                const float n=a-delta*.5f;
                const float facing=-std::sin(n)*p[4]-std::cos(n)*p[5];
                const float gleam=std::pow(std::max(0.f,std::cos(n+2.2f)),16.f);
                const float light=.61f+.35f*std::max(0.f,facing)+.47f*gleam;
                quad(base+up*z+last*bottom,base+up*z+next*bottom,
                     base+up*to+next*top,base+up*to+last*top,shade(color,light));
                last=next;
            }
        };
        band(.02f,.14f,.14f,.32f,brass);
        band(.32f,.14f,.70f,1.18f,brass);
        band(1.18f,.70f,.89f,1.34f,0xffd483,6);
        band(1.34f,.89f,.89f,1.91f,brass,6);
        band(1.91f,.89f,.60f,2.05f,0xffdc96,6);
        band(2.05f,.60f,.60f,2.43f,0x81969d);
        band(2.43f,.60f,1.08f,2.48f,0x273942);
        band(2.48f,1.08f,1.08f,3.55f,0x52656a);
        band(3.55f,1.08f,.94f,3.72f,0x9aadb3);
        band(3.72f,.94f,0.f,3.72f,0x84969a);
        band(2.72f,1.09f,1.09f,2.89f,brass);
        band(3.72f,.5f,.5f,4.05f,0x38484b);
        band(4.05f,.5f,0.f,4.05f,0x455c60);
    }
};
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_layerview_local_DepositionRaster_draw(JNIEnv* env, jobject, jobject bitmap,
        jobject paths, jint start, jint end, jintArray limits, jfloatArray dimensions,
        jfloatArray camera, jfloatArray nozzle, jobject storage, jboolean clear, jobject surface) {
    AndroidBitmapInfo info{};
    if(AndroidBitmap_getInfo(env,bitmap,&info) || info.format!=ANDROID_BITMAP_FORMAT_RGBA_8888 ||
       !info.width || !info.height || info.width>2048 || info.height>2048 || info.stride!=info.width*4 ||
       env->GetArrayLength(camera)!=15 || env->GetArrayLength(nozzle)!=4 ||
       start<0 || end<start || jlong(end)*24>env->GetDirectBufferCapacity(paths)) return false;
    const size_t n=info.width*info.height;
    if(env->GetDirectBufferCapacity(storage)<jlong(n)*12) return false;
    auto* saved=static_cast<Pixel*>(env->GetDirectBufferAddress(storage));
    auto* data=static_cast<const float*>(env->GetDirectBufferAddress(paths));
    if(!saved || !data) return false;
    const int layers=env->GetArrayLength(limits);
    if(layers<1 || layers>6000 || env->GetArrayLength(dimensions)!=layers*3) return false;
    float pose[15],tip[4];
    env->GetFloatArrayRegion(camera,0,15,pose);
    env->GetFloatArrayRegion(nozzle,0,4,tip);
    for(float v:pose) if(!std::isfinite(v)) return false;
    for(float v:tip) if(!std::isfinite(v)) return false;
    if(pose[3]<=0 || pose[6]<=0 || pose[11]<=0 || pose[12]<=0 || pose[13]<=0 || pose[14]<=0) return false;
    std::vector<jint> ends(layers);
    std::vector<float> dims(layers*3);
    env->GetIntArrayRegion(limits,0,layers,ends.data());
    env->GetFloatArrayRegion(dimensions,0,layers*3,dims.data());
    if(end>ends.back() || jlong(ends.back())*24>env->GetDirectBufferCapacity(paths)) return false;
    auto* depth=reinterpret_cast<float*>(saved+n);
    Scene scene{int(info.width),int(info.height),saved,depth,pose};
    if(clear) scene.bed();
    int layer=int(std::upper_bound(ends.begin(),ends.end(),start)-ends.begin());
    for(int i=start;i<end;++i) {
        while(layer<layers && i>=ends[layer]) ++layer;
        if(layer>=layers) return false;
        scene.bead(data+6*i,dims.data()+layer*3,1.f);
    }
    void* target=nullptr;
    if(AndroidBitmap_lockPixels(env,bitmap,&target)) return false;
    scene.pixels=static_cast<Pixel*>(target);
    std::copy_n(saved,n,scene.pixels);
    if(end>0) scene.lightSurface(saved);
    if(end<ends.back()) {
        scene.depth=depth+n;
        std::copy_n(depth,n,scene.depth);
    }
    if(surface && end>0) {
        const int completed=int(std::upper_bound(ends.begin(),ends.end(),end)-ends.begin());
        layertrace::bench::compose(layertrace::bench::reference(env,surface,n),scene.w,scene.h,
            completed,pose[2],pose[9],pose[3],pose[6],pose[7],depth,scene.pixels,depth+n,
            [&](int x,int y){ return scene.bedPixel(x,y); });
    }
    // The active fraction and print head can move in either direction without
    // leaving traces in the accumulated geometry or its depth buffer.
    if(end<ends.back()) {
        if(tip[3]>0) {
            while(layer<layers && end>=ends[layer]) ++layer;
            if(layer<layers) scene.bead(data+6*end,dims.data()+layer*3,tip[3]);
        }
        scene.nozzle(tip);
    }
    AndroidBitmap_unlockPixels(env,bitmap);
    return true;
}
