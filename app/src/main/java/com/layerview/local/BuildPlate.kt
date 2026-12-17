// Copyright 2026 YiJin (易劲)
// SPDX-License-Identifier: Apache-2.0
package com.layerview.local

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import kotlin.math.*

/** Draw behind the toolpaths using the same orthographic transform as the native renderer. */
internal fun Bitmap.drawPlate(b: Extent, camera: DoubleArray, single: Boolean, bed: PreviewPlate) {
    val canvas = Canvas(this)
    val scale = camera[3]
    val c = camera[4]
    val s = camera[5]
    val pitch = camera[6]
    val rise = camera[7]
    val originX = camera[9]
    val originY = camera[10] + (if (single) 0.0 else b.span(2)*.5)*scale*rise
    val rx=bed.width*.5
    val ry=bed.depth*.5
    val spacing=bed.spacing.toDouble()
    val nx=ceil(rx/spacing).toInt()-1
    val ny=ceil(ry/spacing).toInt()-1
    fun x(i:Double,j:Double) = (originX + (i*c-j*s)*scale).toFloat()
    fun y(i:Double,j:Double) = (originY - (i*s+j*c)*scale*pitch).toFloat()
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OVER)
        strokeWidth = 1.35f
        color = 0x3096e9c0
    }
    if (abs(pitch) > .05) {
        for(i in -nx..nx) {
            val d=i*spacing
            canvas.drawLine(x(d,-ry),y(d,-ry),x(d,ry),y(d,ry),paint)
        }
        for(i in -ny..ny) {
            val d=i*spacing
            canvas.drawLine(x(-rx,d),y(-rx,d),x(rx,d),y(rx,d),paint)
        }
        val plate = Path().apply {
            moveTo(x(-rx,-ry),y(-rx,-ry))
            lineTo(x(rx,-ry),y(rx,-ry))
            lineTo(x(rx,ry),y(rx,ry))
            lineTo(x(-rx,ry),y(-rx,ry))
            close()
        }
        paint.color = 0x6673cca9
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2f
        canvas.drawPath(plate,paint)
        paint.style = Paint.Style.FILL
        paint.color = 0x143fc591
        canvas.drawPath(plate,paint)
    } else {
        val extent=((rx*abs(c)+ry*abs(s))*scale).toFloat()
        canvas.drawLine(originX.toFloat()-extent,originY.toFloat(),originX.toFloat()+extent,originY.toFloat(),paint)
    }

    // Fixed-size orientation guide. Skip the axis pointing directly at the viewer.
    val unit = (min(width,height)/10f).coerceIn(10f,58f)
    val ax = unit*1.85f
    val ay = height-unit*1.85f
    paint.xfermode = null
    paint.textAlign = Paint.Align.CENTER
    paint.textSize = unit*.53f
    paint.strokeWidth = unit*.07f
    paint.strokeCap = Paint.Cap.ROUND
    fun axis(label: String, dx: Double, dy: Double, color: Int) {
        if (hypot(dx,dy)<.19) return
        val u = dx.toFloat()*unit
        val v = dy.toFloat()*unit
        paint.color = color
        canvas.drawLine(ax,ay,ax+u,ay+v,paint)
        canvas.drawText(label,ax+u*1.4f,ay+v*1.4f+paint.textSize*.34f,paint)
    }
    axis("X",c,-s*pitch,0xffffa694.toInt())
    axis("Y",-s,-c*pitch,0xffa2e7aa.toInt())
    axis("Z",0.0,-rise,0xff85caff.toInt())
    paint.color = 0xffe0f3ea.toInt()
    canvas.drawCircle(ax,ay,unit*.09f,paint)
}
