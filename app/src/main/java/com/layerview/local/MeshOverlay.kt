// Copyright 2026 YiJin (易劲)
// SPDX-License-Identifier: Apache-2.0
package com.layerview.local

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.opengl.Matrix
import android.view.View
import com.google.android.filament.utils.ModelViewer

/** Draw the selected instance's box using exactly the same model and camera as Filament. */
internal class MeshOverlay(context: Context) : View(context) {
    private lateinit var viewer: ModelViewer
    private var node = 0
    private val model = FloatArray(16)
    private val view = FloatArray(16)
    private val projection = DoubleArray(16)
    private val clip = FloatArray(16)
    private val mv = FloatArray(16)
    private val mvp = FloatArray(16)
    private val corners = FloatArray(32)
    private val point = FloatArray(4)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
    private val density = resources.displayMetrics.density
    var bounds: Extent? = null
        set(value) {
            if (field !== value) {
                field = value
                invalidate()
            }
        }

    // The generated asset contains one mesh node. Its world transform includes
    // both the initial tilt and the viewer's normalization to a unit cube.
    fun bind(viewer: ModelViewer) {
        this.viewer = viewer
        node = viewer.engine.transformManager.getInstance(requireNotNull(viewer.asset).entities.single())
    }

    private fun updateMatrix() {
        viewer.engine.transformManager.getWorldTransform(node, model)
        viewer.camera.getViewMatrix(view)
        viewer.camera.getCullingProjectionMatrix(projection)
        for (i in clip.indices) clip[i] = projection[i].toFloat()
        Matrix.multiplyMM(mv, 0, view, 0, model, 0)
        Matrix.multiplyMM(mvp, 0, clip, 0, mv, 0)
    }

    fun frame() {
        val box = bounds ?: return
        updateMatrix()
        var changed = false
        for (i in 0..7) {
            point[0] = (if (i and 1 == 0) box.low else box.high)[0]
            point[1] = (if (i and 2 == 0) box.low else box.high)[2]
            point[2] = -(if (i and 4 == 0) box.low else box.high)[1]
            point[3] = 1f
            val j = i * 4
            val x = corners[j]
            val y = corners[j+1]
            val w = corners[j+3]
            Matrix.multiplyMV(corners, j, mvp, 0, point, 0)
            if (corners[j+3] > 0f) {
                corners[j] = (1f + corners[j]/corners[j+3]) * width * .5f
                corners[j+1] = (1f - corners[j+1]/corners[j+3]) * height * .5f
            }
            if (x != corners[j] || y != corners[j+1] || w != corners[j+3]) changed = true
        }
        if (changed) invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        if (bounds == null) return
        for (pass in 0..1) {
            paint.strokeWidth = density * if (pass == 0) 2.8f else 1.4f
            paint.color = if (pass == 0) 0x99152622.toInt() else 0xffffd378.toInt()
            for (i in 0..7) for (axis in 0..2) {
                val j = i or (1 shl axis)
                if (i != j && corners[4*i+3] > 0 && corners[4*j+3] > 0) {
                    canvas.drawLine(corners[4*i], corners[4*i+1], corners[4*j], corners[4*j+1], paint)
                }
            }
        }
    }

    fun ray(x: Float, y: Float, onRay: (FloatArray, FloatArray) -> Unit) {
        if (width == 0 || height == 0) return
        updateMatrix()
        val inverse = FloatArray(16)
        if (!Matrix.invertM(inverse, 0, mvp, 0)) return
        fun unproject(z: Float): FloatArray {
            val p = floatArrayOf(2*x/width-1, 1-2*y/height, z, 1f)
            val result = FloatArray(4)
            Matrix.multiplyMV(result, 0, inverse, 0, p, 0)
            for (i in 0..2) result[i] /= result[3]
            return result
        }
        val origin = unproject(-1f)
        val end = unproject(.99f)
        onRay(origin, FloatArray(3) { end[it] - origin[it] })
    }
}
