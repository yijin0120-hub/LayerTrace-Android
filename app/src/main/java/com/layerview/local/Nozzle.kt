// Copyright 2026 YiJin (易劲)
// SPDX-License-Identifier: Apache-2.0
package com.layerview.local

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import kotlin.math.*

/** Project the live tip with the same camera as the rasterized paths. Never bake it into history. */
internal fun Bitmap.drawNozzle(t: Trace, tip: Cursor, camera: DoubleArray, mask: Int) {
    val canvas = Canvas(this)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    val scale = camera[3]
    val z = (tip.z-camera[2])*camera[7]
    fun sx(x: Double,y: Double) =
        (camera[9]+((x-camera[0])*camera[4]-(y-camera[1])*camera[5])*scale).toFloat()
    fun sy(x: Double,y: Double) =
        (camera[10]-(((x-camera[0])*camera[5]+(y-camera[1])*camera[4])*camera[6]+z)*scale).toFloat()
    val x = sx(tip.x,tip.y)
    val y = sy(tip.x,tip.y)
    val unit = (min(width,height)/420f).coerceIn(.85f,2.2f)
    val moving = tip.role==6
    if (!moving && tip.paths in 0 until t.count && (mask and (1 shl tip.role))==0) {
        // Follow only contiguous extrusion, stopping at a move, a role change or a layer boundary.
        var budget = 19*unit/scale
        var px = tip.x
        var py = tip.y
        val path = Path()
        path.moveTo(x,y)
        val last = max(t.layerStart(tip.layer),tip.paths-48)
        for (i in tip.paths downTo last) {
            val pos = i*24
            if (i!=tip.paths && (t.bytes.getFloat(pos+8).toDouble()!=px ||
                t.bytes.getFloat(pos+12).toDouble()!=py || t.bytes.getFloat(pos+20).toInt()!=tip.role)) break
            val dx = t.bytes.getFloat(pos)-px
            val dy = t.bytes.getFloat(pos+4)-py
            val length = hypot(dx,dy)
            if (length==0.0) continue
            val fraction = min(1.0,budget/length)
            px += dx*fraction
            py += dy*fraction
            path.lineTo(sx(px,py),sy(px,py))
            budget -= length
            if (budget<=0) break
        }
        paint.style=Paint.Style.STROKE
        paint.strokeCap=Paint.Cap.ROUND
        paint.strokeWidth=1.7f*unit
        paint.color=0xfffff1a9.toInt()
        canvas.drawPath(path,paint)
    }
    canvas.translate(x,y)
    canvas.scale(unit,unit)
    val accent = if(moving) 0xffb7caff.toInt() else 0xffffce69.toInt()
    paint.style=Paint.Style.FILL
    paint.color=0xaa112b28.toInt()
    canvas.drawCircle(0f,0f,5.6f,paint)
    paint.color=accent
    canvas.drawCircle(0f,0f,3f,paint)
    paint.strokeWidth=1.3f
    paint.style=Paint.Style.STROKE
    canvas.drawCircle(0f,0f,6f,paint)
    val nozzle=Path().apply {
        moveTo(-6f,-21f); lineTo(6f,-21f); lineTo(6f,-15f)
        lineTo(2f,-9f); lineTo(-2f,-9f); lineTo(-6f,-15f); close()
    }
    paint.style=Paint.Style.FILL_AND_STROKE
    paint.color=0xff183331.toInt()
    canvas.drawPath(nozzle,paint)
    paint.style=Paint.Style.FILL
    paint.color=accent
    canvas.drawPath(nozzle,paint)
    paint.color=0x660e3028
    canvas.drawRect(-6f,-17f,6f,-15f,paint)
}
