// Copyright 2026 YiJin (易劲)
// SPDX-License-Identifier: Apache-2.0
// Standalone NDK test. Run with the packed surface asset as the first argument.
#include "../../main/cpp/bench_surface.h"
#include <cassert>
#include <cstdio>
#include <fstream>
#include <iterator>

using namespace layertrace::bench;

int main(int argc, char** argv) {
    assert(argc==2);
    std::ifstream input(argv[1],std::ios::binary);
    std::vector<uint8_t> data(std::istreambuf_iterator<char>(input),{});
    assert(data.size()==4578912);
    constexpr int w=256,h=192,n=w*h;
    std::vector<uint32_t> map(n*2);
    auto depth=reinterpret_cast<float*>(map.data()+n);
    std::fill_n(depth,n,-INFINITY);
    double pose[]={125,125,24,3,1,0,0,1,0,w/2,h/2,.43,.24};
    Surface surface{{map.data(),depth,w,h,pose}};
    assert(!surface.draw(data.data(),3));
    assert(!surface.draw(data.data(),data.size()-1));
    assert(surface.draw(data.data(),data.size()));
    Paths empty(nullptr,0);
    surface.colorize(empty,nullptr);
    int hull=0;
    for(int i=0;i<n;++i) {
        if(!map[i]) continue;
        assert(std::isfinite(depth[i]));
        const int layer=map[i]>>24;
        assert(layer>=1 && layer<=Layers);
        ++hull;
    }
    assert(hull>8000 && hull<26000);

    // A completed point, a future point, a window and a foreground bead.
    uint32_t ref[]={0x02112233,0x04123456,0,0x02112233,0,0,0,0};
    auto z=reinterpret_cast<float*>(ref+4);
    z[0]=z[3]=.3f;
    z[2]=-INFINITY;
    const float raw[]={.31f,.2f,-.1f,.76f};
    uint32_t output[4];
    auto paint=[&](int completed) {
        std::fill_n(output,4,0xff123400u);
        compose(ref,4,1,completed,0,0,1,1,0,raw,output,nullptr,[](int,int){return 0u;});
    };
    paint(2);
    assert(output[0]==0xff112233 && output[1]==0xff123400 && !output[2] && output[3]==0xff123400);
    paint(Layers);
    assert(output[1]==0xff123456 && output[3]==0xff112233);
    paint(1);
    assert(output[0]==0xff123400 && output[1]==0xff123400 && raw[3]==.76f);
    std::printf("Projection, bounds, cutaway, foreground and rewind passed (%d visible pixels)\n",hull);
}
