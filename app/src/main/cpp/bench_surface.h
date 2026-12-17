// Copyright 2026 YiJin (易劲)
// SPDX-License-Identifier: Apache-2.0
// Projection of the bundled 3DBenchy, adapted from LayerTrace for HarmonyOS.
#pragma once
#include "trace_raster.h"
#include <vector>
#include <cstring>
#include <jni.h>
#include <limits>

namespace layertrace::bench {
constexpr int Columns = 64, Rows = 36, Layers = 172;
constexpr double FirstZ = .20, LayerHeight = .28;
constexpr size_t Segments = 59844;

inline uint16_t read16(const uint8_t* p) { return uint16_t(p[0] | unsigned(p[1]) << 8); }
inline uint32_t read32(const uint8_t* p) { return read16(p) | uint32_t(read16(p+2)) << 16; }

struct Link {
    int next;
    unsigned move;
};

// One millimeter cells in the coordinate frame of the bundled slice.
struct Paths {
    const float *moves;
    std::vector<int> heads;
    std::vector<Link> links;

    Paths(const float *data, size_t count) : moves(data), heads(Columns * Rows * Layers, -1)
    {
        for (size_t i = 0; i < count; ++i) {
            const float *m = moves + i * 6;
            if (!(m[5] >= 0 && m[5] < 6 && m[4] >= 0 && m[4] <= 49)) continue;
            const int layer = static_cast<int>(std::round((m[4] - FirstZ) / LayerHeight));
            if (layer < 0 || layer >= Layers) continue;
            const double x = m[0] - 93, y = m[1] - 107, dx = m[2] - m[0], dy = m[3] - m[1];
            if (!(x >= 0 && x < Columns && y >= 0 && y < Rows &&
                  x + dx >= 0 && x + dx < Columns && y + dy >= 0 && y + dy < Rows)) continue;
            const int steps = std::max(1, int(std::ceil(std::max(std::abs(dx), std::abs(dy)) * 2)));
            int last = -1;
            for (int s = 0; s <= steps; ++s) {
                const int cell = (layer * Rows + int(y + dy * s / steps)) * Columns + int(x + dx * s / steps);
                if (cell == last) continue;
                links.push_back({heads[cell], static_cast<unsigned>(i)});
                heads[cell] = static_cast<int>(links.size() - 1);
                last = cell;
            }
        }
    }

    // 以线段最近点判断类型，短弧的端点与长直线使用相同的权重。
    // 陡壁优先表面的外墙，避免内填充从曲面边缘露出。
    int closest(double x, double y, int layer, double vertical, double &distance) const
    {
        if (layer < 0 || layer >= Layers) return -1;
        const int cx = int(x - 93), cy = int(y - 107);
        int role = -1;
        double best = 1.5;
        for (int row = std::max(0, cy - 1); row <= std::min(Rows - 1, cy + 1); ++row) {
            for (int col = std::max(0, cx - 1); col <= std::min(Columns - 1, cx + 1); ++col) {
                const int cell = (layer * Rows + row) * Columns + col;
                for (int k = heads[cell]; k >= 0; k = links[k].next) {
                    const float *m = moves + links[k].move * 6;
                    const double dx = m[2] - m[0], dy = m[3] - m[1];
                    const double u = x - m[0], v = y - m[1];
                    const double t = std::clamp((u * dx + v * dy) / std::max(1e-12, dx * dx + dy * dy), 0.0, 1.0);
                    const double ex = u - dx * t, ey = v - dy * t;
                    const double d2 = ex * ex + ey * ey;
                    const int type = int(m[5]);
                    const double score = d2 + ((type == 0) ? 0.0 : 0.32 * vertical);
                    if (score < best) {
                        best = score;
                        distance = d2;
                        role = type;
                    }
                }
            }
        }
        return role;
    }
};

struct Vertex {
    Point screen;
    double light, vertical;
};

struct Surface {
    Raster view;

    Vertex vertex(const uint8_t* point) const
    {
        const double *pose = view.pose;
        const double x = 93 + read16(point)*.001, y = 107 + read16(point+2)*.001;
        const double z = read16(point+4)*.001;
        const Point v = view.project(x,y,z-pose[2]);
        auto normal = [](const uint8_t* p) { return int16_t(read16(p))/32767.0; };
        const double nx = normal(point+6), ny = normal(point+8), nz = normal(point+10);
        const double side = nx*pose[4]-ny*pose[5];
        const double front = -ny*pose[4]-nx*pose[5];
        const double light = std::clamp(.66+.33*nz+.18*front-.24*side, .40, 1.0);
        return {v, light, std::clamp(1-nz*nz, 0.0, 1.0)};
    }

    // Interpolate depth and lighting together. Look up paths only for the visible surface.
    void triangle(const Vertex &a, const Vertex &b, const Vertex &c) const
    {
        const Point &p = a.screen, &q = b.screen, &r = c.screen;
        const double bx = q.x - p.x, by = q.y - p.y, cx = r.x - p.x, cy = r.y - p.y;
        const double det = bx * cy - by * cx;
        if (std::abs(det) < 1e-9) return;
        const int x0 = std::max(0, int(std::ceil(std::min({p.x, q.x, r.x}))));
        const int x1 = std::min(view.width - 1, int(std::floor(std::max({p.x, q.x, r.x}))));
        const int y0 = std::max(0, int(std::ceil(std::min({p.y, q.y, r.y}))));
        const int y1 = std::min(view.height - 1, int(std::floor(std::max({p.y, q.y, r.y}))));
        for (int y = y0; y <= y1; ++y) {
            for (int x = x0; x <= x1; ++x) {
                const double u = ((x - p.x) * cy - (y - p.y) * cx) / det;
                const double v = ((y - p.y) * bx - (x - p.x) * by) / det;
                if (u < -1e-7 || v < -1e-7 || u + v > 1.0000001) continue;
                const double wa = 1-u-v, wb = u, wc = v;
                const double depth = wa*p.depth + wb*q.depth + wc*r.depth;
                const int i = y * view.width + x;
                if (depth <= view.depths[i]) continue;
                view.depths[i] = float(depth);
                const double light = (wa * a.light + wb * b.light + wc * c.light);
                const double wall = (wa * a.vertical + wb * b.vertical + wc * c.vertical);
                view.pixels[i] = uint32_t(light * 255 + 0.5) | (uint32_t(wall * 255 + 0.5) << 8);
            }
        }
    }

    bool draw(const uint8_t* bytes, size_t size) const {
        if (size < 4 || std::memcmp(bytes,"LTS1",4)) return false;
        size_t offset=4;
        std::vector<Vertex> vertices;
        for (int band=0; band<40; ++band) {
            if (size-offset<8) return false;
            const auto n=read32(bytes+offset), count=read32(bytes+offset+4);
            offset+=8;
            if (!n || n>65535 || !count || count%3 || 12ull*n+2ull*count>size-offset) return false;
            vertices.clear();
            vertices.reserve(n);
            for (unsigned j=0; j<n; ++j,offset+=12) {
                const auto v=vertex(bytes+offset);
                if (!(std::abs(v.screen.x)<1e8 && std::abs(v.screen.y)<1e8)) return false;
                vertices.push_back(v);
            }
            for (unsigned j=0; j<count; j+=3,offset+=6) {
                const auto a=read16(bytes+offset), b=read16(bytes+offset+2), c=read16(bytes+offset+4);
                if (a>=n || b>=n || c>=n) return false;
                triangle(vertices[a],vertices[b],vertices[c]);
            }
        }
        return offset==size;
    }

    // Opposite samples cancel on a plane. Nearby walls shade the deck and window recesses.
    double occlusion(int x, int y, int r) const {
        if (x<r || x+r>=view.width || y<r || y+r>=view.height) return 0;
        const int i=y*view.width+x;
        const float scale=float(view.pose[3])/r;
        auto slope=[&](int offset) {
            const float d=(view.depths[i+offset]-view.depths[i])*scale;
            return std::isfinite(d) && std::abs(d)<12.f ? std::clamp(d,-3.f,3.f) : 0.f;
        };
        auto pair=[&](int offset) { return std::max(0.f,slope(offset)+slope(-offset)); };
        const int row=r*view.width;
        return std::min(.36f,.043f*(pair(r)+pair(row)+.7f*(pair(row+r)+pair(row-r))));
    }

    // Store one-based completion layer in the high byte. Zero is outside the hull.
    void colorize(const Paths& paths, const uint32_t* palette) const {
        const double* p=view.pose;
        const double fade=std::clamp(LayerHeight*p[3]-1,0.,1.);
        const int radius=std::clamp(int(.48*p[3]),2,12);
        for (int y=0; y<view.height; ++y) {
            const double up=(p[10]-y)/p[3];
            for (int x=0; x<view.width; ++x) {
                const int i=y*view.width+x;
                if (!view.pixels[i]) continue;
                const double depth=view.depths[i], z=p[2]+up*p[7]+depth*p[6];
                const double level=(z-FirstZ)/LayerHeight;
                const int layer=int(std::clamp(std::ceil(level-.0001),0.,double(Layers-1)));
                const double wall=(view.pixels[i]>>8)/255., light=(view.pixels[i]&255)/255.;
                uint32_t rgb=0x80e8b7;
                double d2=0;
                if (palette || wall<.65) {
                    const double across=(x-p[9])/p[3], forward=up*p[6]-depth*p[7];
                    const double px=p[0]+across*p[4]+forward*p[5], py=p[1]-across*p[5]+forward*p[4];
                    int role=paths.closest(px,py,layer,wall,d2);
                    if (role<0) role=paths.closest(px,py,layer-1,wall,d2);
                    if (role<0 && palette) {
                        view.pixels[i]=0;
                        view.depths[i]=std::numeric_limits<float>::infinity();
                        continue;
                    }
                    if (palette) rgb=palette[role];
                }
                const double groove=std::max(0.,1-std::abs(level-std::round(level))*4);
                const double ridge=wall*groove+(1-wall)*std::min(1.,d2*20);
                const double shadow=.55*occlusion(x,y,radius)+.45*occlusion(x,y,radius*3);
                const double brightness=light*(1-fade*.16*ridge)*(1-shadow);
                view.pixels[i]=(uint32_t(layer+1)<<24)|Raster::shade(rgb,brightness);
            }
        }
    }
};

inline const uint32_t* reference(JNIEnv* env, jobject map, size_t n) {
    if (!map || env->GetDirectBufferCapacity(map)!=jlong(n)*8) return nullptr;
    return static_cast<const uint32_t*>(env->GetDirectBufferAddress(map));
}

// Composite into the displayed frame only. The playback cache stays reversible.
template<class Background>
void compose(const uint32_t* ref, int w, int h, int completed, double centerZ, double centerY,
             double scale, double sinPitch, double cosPitch, const float* raw, uint32_t* out,
             float* displayDepth, Background background) {
    if (!ref || completed<=0) return;
    const auto* depths=reinterpret_cast<const float*>(ref+w*h);
    const double cutoff=FirstZ+(completed-1)*LayerHeight;
    const bool done=completed>=Layers;
    for (int y=0; y<h; ++y) {
        const double base=centerZ+(centerY-y)/scale*cosPitch;
        for (int x=0; x<w; ++x) {
            const int i=y*w+x;
            const uint32_t pixel=ref[i];
            if (!pixel) {
                if (!std::isfinite(raw[i]) || depths[i]>0) continue;
                if (!done && base+raw[i]*sinPitch>=cutoff-LayerHeight) continue;
                out[i]=background(x,y);
                if (displayDepth) displayDepth[i]=-std::numeric_limits<float>::infinity();
                continue;
            }
            if (int(pixel>>24)>completed) continue;
            if (!done && raw[i]>depths[i] && base+raw[i]*sinPitch>cutoff+.01) continue;
            unsigned edge=0;
            if (x && x+1<w && y && y+1<h)
                edge=!ref[i-1]+!ref[i+1]+!ref[i-w]+!ref[i+w];
            const unsigned a=255-42*edge;
            if (displayDepth) {
                displayDepth[i]=depths[i];
                if (edge) {
                    const auto bg=background(x,y);
                    auto mix=[=](int shift) {
                        return (((pixel>>shift&255)*a+(bg>>shift&255)*(255-a)+127)/255)<<shift;
                    };
                    out[i]=0xff000000u|mix(0)|mix(8)|mix(16);
                    continue;
                }
            }
            out[i]=(a<<24)|(pixel&0xffffff);
        }
    }
}
} // namespace layertrace::bench
