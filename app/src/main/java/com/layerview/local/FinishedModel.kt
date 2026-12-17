// Copyright 2026 YiJin (易劲)
// SPDX-License-Identifier: Apache-2.0
package com.layerview.local

import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.ZipFile
import kotlin.math.*

internal enum class ModelSource(val label: Int) {
    Demo(R.string.solid_demo), Detailed(R.string.solid_detailed), Embedded(R.string.solid_embedded),
    Contours(R.string.solid_contours), Paths(R.string.solid_paths)
}

internal data class FinishedModel(val mesh: Mesh, val source: ModelSource)

internal const val BENCH_BYTES=4578912
internal const val BENCH_ASSET="3dbenchy-surface.bin"

// Only the fixed, bundled mesh uses this layout. Preserve smooth normals and
// shared vertices instead of expanding 313,326 triangles to separate corners.
internal fun detailedBenchy(input: InputStream): FinishedModel {
    val data=ByteBuffer.wrap(input.readBytes()).order(ByteOrder.LITTLE_ENDIAN)
    require(data.remaining()==BENCH_BYTES && data.int==0x3153544c)
    val vertices=224886
    val indices=939978
    val bounds=Extent().apply {
        add(-30f,-15.502f,0f)
        add(30f,15.502f,48f)
    }
    val glb=meshBuffer(bounds,vertices,indices)
    val corners=glb.duplicate().order(glb.order())
    corners.position(glb.limit()-indices*4)
    fun unsigned()=data.short.toInt() and 65535
    var base=0
    repeat(40) {
        val n=data.int
        val count=data.int
        require(n in 1..65535 && base+n<=vertices && count in 3..indices && count%3==0)
        repeat(n) {
            val x=(unsigned()-32000)*.001f
            val y=(unsigned()-18000)*.001f
            val z=unsigned()*.001f
            val nx=data.short/32767f
            val ny=data.short/32767f
            val nz=data.short/32767f
            glb.putFloat(x).putFloat(z).putFloat(-y)
            glb.putFloat(nx).putFloat(nz).putFloat(-ny)
            glb.put((MINT shr 16).toByte()).put((MINT shr 8).toByte()).put(MINT.toByte()).put(255.toByte())
        }
        repeat(count) {
            val index=unsigned()
            require(index<n)
            corners.putInt(base+index)
        }
        base+=n
    }
    require(base==vertices && !data.hasRemaining() && !corners.hasRemaining())
    glb.rewind()
    val part=MeshInstance("","",null,bounds,0,indices/3)
    return FinishedModel(Mesh(glb,bounds,listOf(part),indices/3),ModelSource.Detailed)
}

internal fun benchyModel(input: InputStream): FinishedModel {
    val data = ByteBuffer.wrap(input.readBytes()).order(ByteOrder.LITTLE_ENDIAN)
    val coords = data.int
    val indices = data.int
    require(coords in 3..750000 && indices in 3..750000 && coords%3==0 && indices%3==0)
    require(data.remaining()==(coords+indices)*4)
    val vertices = FloatArray(coords) { data.float }
    val geo = Geometry(indices/3)
    repeat(indices) {
        val index = data.int
        require(index in 0 until coords/3)
        val i = index*3
        geo.vertex(vertices[i],vertices[i+1],vertices[i+2],MINT)
    }
    geo.endInstance("","",null)
    return FinishedModel(geo.finish(),ModelSource.Demo)
}

internal fun embeddedModel(doc: Document, zip: ZipFile): FinishedModel? {
    if (doc.plates.size!=1) return null
    val t = doc.preview as? Trace ?: return null
    val mesh = try { readAssembly(zip,t.settings.previewPlate) } catch (_: Exception) { return null }
    val dimensions = modelBounds(t) ?: return null
    for (axis in 0..2) {
        val size = mesh.bounds.span(axis)
        val tolerance = max(if(axis==2) 1f else 2f, size*.08f)
        if (abs(size-dimensions.span(axis))>tolerance) return null
    }
    return FinishedModel(mesh,ModelSource.Embedded)
}

private fun Trace.setting(name: String): Float? =
    info[name]?.substringBefore(';')?.trim()?.toFloatOrNull()?.takeIf { it in .01f..3f }

private fun Trace.width() = setting("outer_wall_line_width") ?: setting("nozzle_diameter") ?: .42f

private fun Trace.bottom(layer: Int) = heights[layer]-beadProfile.sizes[layer*3]

internal fun modelBounds(t: Trace): Extent? {
    val fit=Extent()
    for (layer in t.heights.indices) {
        val bottom=t.bottom(layer)
        val top=t.heights[layer]
        for (i in t.layerStart(layer) until t.ends[layer]) {
            if (t.auxiliary[i]) continue
            val pos=i*24
            fit.add(t.bytes.getFloat(pos),t.bytes.getFloat(pos+4),bottom)
            fit.add(t.bytes.getFloat(pos+8),t.bytes.getFloat(pos+12),top)
        }
    }
    if (!fit.low[0].isFinite()) return null
    for (axis in 0..1) {
        fit.low[axis] -= t.width()/2
        fit.high[axis] += t.width()/2
    }
    return fit
}

/** A bounded grid is built only on demand. Each occupied cross-section contributes
 * to the same volume, so a hole or a disconnected island can span several layers. */
internal fun reconstruct(t: Trace, detailed: Boolean = true, checkActive: ()->Unit = {}): FinishedModel {
    val fit = modelBounds(t) ?: fail(R.string.solid_unavailable)
    validate((0..2).all { fit.span(it)>.00001f },R.string.solid_unavailable)
    val resolutions=if(detailed) intArrayOf(224,180,144,112,82,54,32) else intArrayOf(172,118,82,54,32)
    for (resolution in resolutions) {
        val volume = PrintVolume(fit,resolution)
        val slicer = Sections(t,volume)
        slicer.build(checkActive)
        val mesh = volume.surface(if(detailed) 240_000 else 75_000,checkActive) ?: continue
        return FinishedModel(mesh,if(slicer.contours>0) ModelSource.Contours else ModelSource.Paths)
    }
    fail(R.string.solid_unavailable)
}

private class Sections(val t: Trace, val volume: PrintVolume) {
    private val width=t.width()
    private val tolerance=max(.15f,width*1.8f)
    private val grid=volume.size
    private val dx=volume.step[0]
    private val dy=volume.step[1]
    private val section=BooleanArray(grid[0]*grid[1])
    private val rows=Array(grid[1]) { ArrayList<Float>() }
    private var work=0L
    var contours=0
        private set

    private fun coord(i: Int, k: Int) = t.bytes.getFloat(24*i+4*k)
    private fun x(value: Float) = (value-volume.bounds.low[0])/dx+.5f
    private fun y(value: Float) = (value-volume.bounds.low[1])/dy+.5f
    private fun outer(i: Int) = !t.auxiliary[i] && coord(i,5)==0f
    private fun connected(a: Int,b: Int) =
        abs(coord(a,2)-coord(b,0))<.002f && abs(coord(a,3)-coord(b,1))<.002f

    fun build(checkActive: ()->Unit) {
        for (layer in t.heights.indices) {
            checkActive()
            val first=t.layerStart(layer)
            val end=t.ends[layer]
            var i=first
            var closed=false
            var open=false
            while(i<end) {
                if (!outer(i)) { i++; continue }
                val start=i++
                while(i<end && outer(i) && connected(i-1,i)) i++
                val gap=hypot(coord(i-1,2)-coord(start,0),coord(i-1,3)-coord(start,1))
                if (i-start>=3 && gap<=tolerance) {
                    for (k in start until i) edge(coord(k,0),coord(k,1),coord(k,2),coord(k,3))
                    edge(coord(i-1,2),coord(i-1,3),coord(start,0),coord(start,1))
                    closed=true
                } else open=true
            }
            if (closed) {
                fill()
                contours++
            }
            for (k in first until end) {
                if (!t.auxiliary[k] && (!closed || open || outer(k))) stroke(k)
            }
            volume.deposit(section,t.bottom(layer),t.heights[layer])
            section.fill(false)
        }
    }

    // Half-open scanlines avoid counting a shared endpoint twice. Pairing all loops
    // by parity, rather than filling their bounding boxes, keeps nested holes open.
    private fun edge(ax: Float,ay: Float,bx: Float,by: Float) {
        val y0=y(ay)
        val y1=y(by)
        val start=ceil(min(y0,y1)).toInt().coerceAtLeast(1)
        val stop=ceil(max(y0,y1)).toInt().coerceAtMost(grid[1]-1)
        if(start>=stop) return
        work += stop-start
        validate(work<40_000_000 && stop-start+intersections<500_000,R.string.solid_unavailable)
        intersections+=stop-start
        val x0=x(ax)
        val slope=(x(bx)-x0)/(y1-y0)
        for (row in start until stop) rows[row].add(x0+(row-y0)*slope)
    }

    private var intersections=0
    private fun fill() {
        for ((row,list) in rows.withIndex()) {
            if(list.isEmpty()) continue
            list.sort()
            for(i in 1 until list.size step 2) {
                val left=ceil(list[i-1]).toInt().coerceIn(1,grid[0]-1)
                val right=ceil(list[i]).toInt().coerceIn(left,grid[0]-1)
                section.fill(true,row*grid[0]+left,row*grid[0]+right)
            }
            list.clear()
        }
        intersections=0
    }

    private fun stroke(i: Int) {
        val ax=x(coord(i,0))
        val ay=y(coord(i,1))
        val vx=x(coord(i,2))-ax
        val vy=y(coord(i,3))-ay
        val count=ceil(max(abs(vx),abs(vy))*1.35f).toInt().coerceAtLeast(1)
        work+=count
        validate(work<40_000_000,R.string.solid_unavailable)
        val rx=(width*.5f/dx).coerceAtMost(4f)
        val ry=(width*.5f/dy).coerceAtMost(4f)
        for (n in 0..count) {
            val px=ax+vx*n/count
            val py=ay+vy*n/count
            val cx=px.roundToInt().coerceIn(1,grid[0]-2)
            val cy=py.roundToInt().coerceIn(1,grid[1]-2)
            section[cy*grid[0]+cx]=true
            if(rx<=.5f && ry<=.5f) continue
            val left=ceil(px-rx).toInt().coerceAtLeast(1)
            val right=floor(px+rx).toInt().coerceAtMost(grid[0]-2)
            val from=ceil(py-ry).toInt().coerceAtLeast(1)
            val to=floor(py+ry).toInt().coerceAtMost(grid[1]-2)
            for(row in from..to) for(col in left..right) {
                val u=(col-px)/rx
                val v=(row-py)/ry
                if(u*u+v*v<=1f) section[row*grid[0]+col]=true
            }
        }
    }
}
