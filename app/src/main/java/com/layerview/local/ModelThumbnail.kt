// Copyright 2026 YiJin (易劲)
// SPDX-License-Identifier: Apache-2.0
package com.layerview.local

import android.graphics.Bitmap
import java.io.IOException
import java.io.OutputStream
import java.nio.ByteOrder
import kotlin.math.*

internal const val THUMB_WIDTH = 288
internal const val THUMB_HEIGHT = 216

// The app's GLB writer puts triangle indices after the 28-byte vertex records.
// Draw a small depth-tested orthographic view without creating another GPU scene.
internal fun Mesh.thumbnailPixels(): IntArray {
    val w = THUMB_WIDTH
    val h = THUMB_HEIGHT
    val out = IntArray(w*h)
    val depth = FloatArray(w*h) { Float.NEGATIVE_INFINITY }
    val data = glb.duplicate().order(ByteOrder.LITTLE_ENDIAN)
    val start = 28 + data.getInt(12)
    val indices = data.limit() - faces*12
    val cx = bounds.center(0).toFloat()
    val cy = bounds.center(2).toFloat()
    val cz = -bounds.center(1).toFloat()
    val sx = bounds.span(0)*.8f + bounds.span(1)*.6f
    val sy = bounds.span(2)*.8f + (bounds.span(0)*.6f + bounds.span(1)*.8f)*.6f
    val scale = .92f*min(w/max(.001f,sx),h/max(.001f,sy))
    val x = FloatArray(3)
    val y = FloatArray(3)
    val z = FloatArray(3)
    // Bound the work for heavily overlapping meshes. Sparse samples affect only the thumbnail.
    val perFace = max(1,24_000_000/faces)
    for (face in 0 until faces) {
        val at = indices+12*face
        val base = start+28*data.getInt(at)
        for (i in 0..2) {
            val pos = start+28*data.getInt(at+4*i)
            val a = data.getFloat(pos)-cx
            val b = data.getFloat(pos+4)-cy
            val c = data.getFloat(pos+8)-cz
            val front = .6f*a+.8f*c
            x[i] = w*.5f+(.8f*a-.6f*c)*scale
            y[i] = h*.5f+(.6f*front-.8f*b)*scale
            z[i] = .8f*front+.6f*b
        }
        val det = (y[1]-y[2])*(x[0]-x[2])+(x[2]-x[1])*(y[0]-y[2])
        if(abs(det)<1e-6f) continue
        val light = .42f+.58f*abs(-.32f*data.getFloat(base+12)+.84f*data.getFloat(base+16)+.43f*data.getFloat(base+20))
        fun channel(i: Int) = ((data.get(base+24+i).toInt() and 255)*light).toInt().coerceIn(0,255)
        val color = (255 shl 24) or (channel(0) shl 16) or (channel(1) shl 8) or channel(2)
        val left = max(0,x.min().toInt())
        val right = min(w-1,x.max().toInt())
        val bottom = min(h-1,y.max().toInt())
        val top = max(0,y.min().toInt())
        val area = (right-left+1)*(bottom-top+1)
        val step = if (area<=perFace) 1 else ceil(sqrt(area.toDouble()/perFace)).toInt()
        val ox = if (step==1) 0 else face%step
        val oy = if (step==1) 0 else (face/step)%step
        for (py in top+oy..bottom step step) for (px in left+ox..right step step) {
            val dx = px+.5f-x[2]; val dy = py+.5f-y[2]
            val u = ((y[1]-y[2])*dx+(x[2]-x[1])*dy)/det
            val v = ((y[2]-y[0])*dx+(x[0]-x[2])*dy)/det
            if (u<0 || v<0 || u+v>1) continue
            val d = u*z[0]+v*z[1]+(1-u-v)*z[2]
            val index = py*w+px
            if (d>depth[index]) { depth[index]=d; out[index]=color }
        }
    }
    return out
}

internal fun Mesh.writeThumbnail(output: OutputStream) {
    val image = Bitmap.createBitmap(thumbnailPixels(),THUMB_WIDTH,THUMB_HEIGHT,Bitmap.Config.ARGB_8888)
    try {
        if(!image.compress(Bitmap.CompressFormat.PNG,100,output)) throw IOException("Thumbnail encoding failed")
    } finally { image.recycle() }
}
