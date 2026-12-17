// Copyright 2026 YiJin (易劲)
// SPDX-License-Identifier: Apache-2.0
package com.layerview.local

import kotlin.math.*

/** One empty sample around the grid closes the top, bottom and sides.
 * Samples lie at cell centers. The surface vertex of each mixed cube sits
 * at the average of its occupied-to-empty edge crossings (surface nets). */
internal class PrintVolume(val bounds: Extent, resolution: Int) {
    private val pitch = max(.12f,(0..2).maxOf { bounds.span(it) }/resolution)
    val size = IntArray(3) { ceil(bounds.span(it)/pitch).toInt().coerceIn(2,resolution)+2 }
    val step = FloatArray(3) { bounds.span(it)/(size[it]-2) }
    private val nx=size[0]
    private val ny=size[1]
    private val nz=size[2]
    private val plane=nx*ny
    private val samples=BooleanArray(plane*nz)

    fun deposit(section: BooleanArray, bottom: Float, top: Float) {
        val first=floor((bottom-bounds.low[2])/step[2]+.0001f).toInt().coerceIn(0,nz-3)+1
        val last=ceil((top-bounds.low[2])/step[2]-.0001f).toInt().coerceIn(first,nz-2)
        for(i in section.indices) if(section[i]) {
            for(z in first..last) samples[z*plane+i]=true
        }
    }

    // Visit mixed cells in scan order. The three other vertices of a crossing
    // are already available in the current or previous Z plane.
    private inline fun cells(checkActive:()->Unit, visit:(Int,Int)->Unit) {
        for(z in 0 until nz-1) {
            checkActive()
            for(y in 0 until ny-1) {
                var mask=0
                for(x in 0 until nx) {
                    val i=z*plane+y*nx+x
                    mask=((mask shr 1) and 0x55) or
                        (if(samples[i]) 2 else 0) or (if(samples[i+nx]) 8 else 0) or
                        (if(samples[i+plane]) 32 else 0) or (if(samples[i+plane+nx]) 128 else 0)
                    if(x>0 && mask!=0 && mask!=255) visit(i-1,mask)
                }
            }
        }
    }

    fun surface(maxQuads:Int,checkActive:()->Unit): Mesh? {
        var vertices=0
        var quads=0
        cells(checkActive) { _,mask ->
            vertices++
            val signs=if(mask and 1==0) mask else mask.inv()
            quads+=Integer.bitCount(signs and 0x16)
            if(quads>maxQuads || vertices>maxQuads*2) return null
        }
        if(quads==0) return null
        val ids=IntArray(plane*2)
        val xyz=FloatArray(vertices*3)
        val corners=IntArray(quads*4)
        var next=0
        var at=0
        fun quad(i:Int,u:Int,v:Int,inside:Boolean) {
            corners[at++]=ids[i%ids.size]
            corners[at++]=ids[(i-if(inside) u else v)%ids.size]
            corners[at++]=ids[(i-u-v)%ids.size]
            corners[at++]=ids[(i-if(inside) v else u)%ids.size]
        }
        cells(checkActive) { i,mask ->
            val v=offset[mask]
            ids[i%ids.size]=next
            xyz[next++]=i%nx+v[0]
            xyz[next++]=i/nx%ny+v[1]
            xyz[next++]=i/plane+v[2]
            val inside=mask and 1!=0
            val signs=if(inside) mask.inv() else mask
            if(signs and 2!=0) quad(i,nx,plane,inside)
            if(signs and 4!=0) quad(i,plane,1,inside)
            if(signs and 16!=0) quad(i,1,nx,inside)
        }

        // Relax only along existing quad edges. No spatial welding across gaps,
        // disconnected paths or opposite walls of a hole.
        val sums=FloatArray(xyz.size)
        val degree=IntArray(vertices)
        for(p in corners) degree[p/3]++
        // Keep narrow features from shrinking while filtering the layer steps.
        val original=xyz.copyOf()
        repeat(7) {
            checkActive()
            sums.fill(0f)
            for(i in corners.indices step 4) for(j in 0..3) {
                val a=corners[i+j]
                val b=corners[i+(j+1)%4]
                for(k in 0..2) {
                    sums[a+k]+=xyz[b+k]
                    sums[b+k]+=xyz[a+k]
                }
            }
            for(p in xyz.indices step 3) {
                val weight=.25f/degree[p/3]
                for(k in 0..2) {
                    val idx=p+k
                    val smooth=xyz[idx]*.5f+sums[idx]*weight
                    xyz[idx]=smooth.coerceIn(original[idx]-.45f,original[idx]+.45f)
                }
            }
        }
        // Fit the smoothed surface back to the original deposition envelope.
        val extent=Extent()
        for(p in xyz.indices step 3) extent.add(xyz[p],xyz[p+1],xyz[p+2])
        if ((0..2).any { extent.span(it)<=0 }) return null
        val scale=FloatArray(3) { bounds.span(it)/extent.span(it) }
        for(p in xyz.indices step 3) for(k in 0..2) {
            xyz[p+k]=bounds.low[k]+(xyz[p+k]-extent.low[k])*scale[k]
        }

        // One area-weighted normal per quad avoids a lighting seam along the
        // triangulation diagonal. Share each vertex in the indexed GLB.
        checkActive()
        sums.fill(0f)
        for(i in corners.indices step 4) {
            val a=corners[i]; val b=corners[i+1]; val c=corners[i+2]; val d=corners[i+3]
            val ux=xyz[c]-xyz[a]; val uy=xyz[c+1]-xyz[a+1]; val uz=xyz[c+2]-xyz[a+2]
            val vx=xyz[d]-xyz[b]; val vy=xyz[d+1]-xyz[b+1]; val vz=xyz[d+2]-xyz[b+2]
            for(j in i..i+3) {
                val p=corners[j]
                sums[p]+=uy*vz-uz*vy
                sums[p+1]+=uz*vx-ux*vz
                sums[p+2]+=ux*vy-uy*vx
            }
        }
        val glb=meshBuffer(bounds,vertices,quads*6)
        for(p in xyz.indices step 3) {
            glb.putFloat(xyz[p]).putFloat(xyz[p+2]).putFloat(-xyz[p+1])
            val x=sums[p]; val y=sums[p+1]; val z=sums[p+2]
            val len=sqrt(x*x+y*y+z*z)
            if(len>0f) glb.putFloat(x/len).putFloat(z/len).putFloat(-y/len)
            else glb.putFloat(0f).putFloat(1f).putFloat(0f)
            glb.put((MINT shr 16).toByte()).put((MINT shr 8).toByte()).put(MINT.toByte()).put(255.toByte())
        }
        for(i in corners.indices step 4) {
            val a=corners[i]/3; val b=corners[i+1]/3; val c=corners[i+2]/3; val d=corners[i+3]/3
            glb.putInt(a).putInt(b).putInt(c)
            glb.putInt(a).putInt(c).putInt(d)
        }
        glb.flip()
        val part=MeshInstance("","",null,bounds,0,quads*2)
        return Mesh(glb,bounds,listOf(part),quads*2)
    }

    companion object {
        // Geometry depends only on which of the eight samples are filled.
        private val offset=Array(256) { mask ->
            val center=FloatArray(3)
            var edges=0
            for (i in 0..7) for(axis in 0..2) {
                val j=i or (1 shl axis)
                if(j==i || ((mask shr i) xor (mask shr j)) and 1 == 0) continue
                edges++
                for (k in 0..2) if (k!=axis) {
                    center[k]+=if(i and (1 shl k)==0) -.5f else .5f
                }
            }
            if(edges>0) for(k in 0..2) center[k]=center[k]/edges
            center
        }
    }
}
