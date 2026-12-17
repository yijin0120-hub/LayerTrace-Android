// Copyright 2026 YiJin (易劲)
// SPDX-License-Identifier: Apache-2.0
// CPU path rasterizer. Each view owns a color and depth buffer.
// Camera layout matches TraceView in Viewer.kt.
#pragma once
#include <algorithm>
#include <cmath>
#include <cstddef>
#include <cstdint>

namespace layertrace {
struct Point {
    double x, y, depth;
};

struct Raster {
    uint32_t *pixels;
    float *depths;
    int width, height;
    const double *pose;
    bool writeDepth = true;

    Point project(double x, double y, double z) const
    {
        x -= pose[0];
        y -= pose[1];
        const double forward = x * pose[5] + y * pose[4];
        const double depth = z * pose[6] - forward * pose[7];
        const double scale = pose[8] > 0 ? pose[3] * pose[8] / std::max(0.2 * pose[8], pose[8] - depth) : pose[3];
        return {(x * pose[4] - y * pose[5]) * scale + pose[9],
                -(forward * pose[6] + z * pose[7]) * scale + pose[10], depth};
    }

    static uint32_t shade(uint32_t rgb, double light)
    {
        const auto channel = [light](uint32_t c) { return static_cast<uint32_t>((c & 255u) * light + 0.5); };
        return channel(rgb >> 16) | (channel(rgb >> 8) << 8) | (channel(rgb) << 16);
    }

    // 主轴只扫描线段和两个端帽。按像素到有限线段的距离计算覆盖率，
    // 避免短线段换主轴时出现斜切缺口。投影深度仍沿原始线段插值。
    void road(Point a, Point b, double radius, uint32_t color, bool travel) const
    {
        if (!std::isfinite(a.x) || !std::isfinite(a.y) || !std::isfinite(b.x) || !std::isfinite(b.y)) return;
        const bool horizontal = std::abs(b.x - a.x) >= std::abs(b.y - a.y);
        if (!horizontal) {
            std::swap(a.x, a.y);
            std::swap(b.x, b.y);
        }
        if (a.x > b.x) std::swap(a, b);
        const int major = horizontal ? width : height;
        const int minor = horizontal ? height : width;
        const double reach = travel ? 1.0 : radius + 0.5;
        if (b.x < -reach || a.x > major - 1 + reach) return;
        const int first = static_cast<int>(std::max(0.0, std::ceil(a.x - reach)));
        const int last = static_cast<int>(std::min(major - 1.0, b.x + reach));
        const double span = b.x - a.x;
        const double inverse = span > 1e-9 ? 1.0 / span : 0;
        const double slope = (b.y - a.y) * inverse;
        const double normal = 1.0 / std::sqrt(1 + slope * slope);
        const double extent = reach / normal;
        const double near = std::max(pose[8] * 0.2, pose[8] - a.depth);
        const double far = std::max(pose[8] * 0.2, pose[8] - b.depth);
        const auto rim = radius > 1.5 ? color - ((color & 0xf0f0f0u) >> 4) : color;
        for (int x = first; x <= last; ++x) {
            const double along = std::clamp(x - a.x, 0.0, span);
            const double y = a.y + along * slope;
            if (!(y > -extent && y < minor + extent)) continue;
            const double t = inverse ? along * inverse : (a.depth > b.depth ? 0.0 : 1.0);
            const double ratio = pose[8] > 0 ? t * near / ((1 - t) * far + t * near) : t;
            const float depth = static_cast<float>(a.depth + (b.depth - a.depth) * ratio);
            const int low = std::max(0, static_cast<int>(std::ceil(y - extent)));
            const int high = std::min(minor - 1, static_cast<int>(y + extent));
            for (int row = low; row <= high; ++row) {
                const int i = horizontal ? row * width + x : x * width + row;
                if (depth < depths[i] - 0.00001f) continue;
                const double dx = x - a.x, dy = row - a.y;
                const double dot = dx + dy * slope;
                double d;
                if (dot <= 0) {
                    d = std::sqrt(dx * dx + dy * dy);
                } else if (x - b.x + (row - b.y) * slope >= 0) {
                    const double ex = x - b.x, ey = row - b.y;
                    d = std::sqrt(ex * ex + ey * ey);
                } else {
                    d = std::abs(dy - dx * slope) * normal;
                }
                const double coverage = std::min(1.0, reach - d);
                if (coverage <= 0) continue;
                const auto alpha = static_cast<uint32_t>(coverage * (travel ? 92 : 255) + 0.5);
                const auto previous = pixels[i] >> 24;
                if (!travel && coverage >= 0.5) {
                    if (writeDepth) depths[i] = depth;
                    const auto face = d < radius * 0.67 ? color : rim;
                    pixels[i] = face | (std::max(previous, alpha) << 24);
                } else if (alpha > previous) {
                    pixels[i] = color | (alpha << 24);
                }
            }
        }
    }

    void append(const float *moves, size_t count, const uint32_t *palette, size_t colors,
                uint32_t hidden, unsigned travelRole) const
    {
        const double tilt = std::min(1.0, std::abs(pose[6]));
        const double radius = std::clamp((pose[11] * tilt + pose[12] * std::abs(pose[7])) * pose[3] * 0.42,
                                         0.65, 9.5);
        for (size_t n = 0; n < count; ++n, moves += 6) {
            if (!(moves[5] >= 0 && moves[5] < colors)) continue;
            const auto role = static_cast<unsigned>(moves[5]);
            if (hidden & (1u << role)) continue;
            const double z = moves[4] - pose[2];
            const auto a = project(moves[0], moves[1], z);
            const auto b = project(moves[2], moves[3], z);
            const double dx = double(moves[2]) - moves[0], dy = double(moves[3]) - moves[1];
            const double across = dx * pose[4] - dy * pose[5];
            const double forward = dx * pose[5] + dy * pose[4];
            const double facing = std::min(1.0, std::abs(across * 0.87 + forward * 0.49)
                                                  / std::max(0.00001, std::sqrt(dx * dx + dy * dy)));
            const double light = 1 - (1 - facing) * 0.42 * (1 - tilt * tilt);
            road(a, b, radius, shade(palette[role], light), role >= travelRole);
        }
    }
};
} // namespace layertrace
