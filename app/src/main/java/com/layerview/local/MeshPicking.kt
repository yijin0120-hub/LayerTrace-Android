// Copyright 2026 YiJin (易劲)
// SPDX-License-Identifier: Apache-2.0
package com.layerview.local

import java.nio.ByteOrder

// The ray is in the GLB's local, Y-up space. Read the triangle records in place.
// A double-sided hit is needed because the material also shows back faces.
internal fun Mesh.pick(origin: FloatArray, direction: FloatArray): Int {
    val data = glb.duplicate().order(ByteOrder.LITTLE_ENDIAN)
    val start = 28 + data.getInt(12)
    val indices = data.limit() - faces*12
    val dx = direction[0].toDouble()
    val dy = direction[1].toDouble()
    val dz = direction[2].toDouble()
    var closest = Double.POSITIVE_INFINITY
    var hit = -1
    for ((index, part) in instances.withIndex()) {
        for (face in part.firstFace until part.firstFace + part.faces) {
            val at = indices + face*12
            val pos = start + data.getInt(at)*28
            val a = start + data.getInt(at+4)*28
            val b = start + data.getInt(at+8)*28
            val x = data.getFloat(pos).toDouble()
            val y = data.getFloat(pos + 4).toDouble()
            val z = data.getFloat(pos + 8).toDouble()
            val ax = data.getFloat(a) - x
            val ay = data.getFloat(a+4) - y
            val az = data.getFloat(a+8) - z
            val bx = data.getFloat(b) - x
            val by = data.getFloat(b+4) - y
            val bz = data.getFloat(b+8) - z
            val px = dy*bz - dz*by
            val py = dz*bx - dx*bz
            val pz = dx*by - dy*bx
            val det = ax*px + ay*py + az*pz
            if (det == 0.0) continue
            val tx = origin[0] - x
            val ty = origin[1] - y
            val tz = origin[2] - z
            val u = (tx*px + ty*py + tz*pz) / det
            if (u < 0 || u > 1) continue
            val qx = ty*az - tz*ay
            val qy = tz*ax - tx*az
            val qz = tx*ay - ty*ax
            val v = (dx*qx + dy*qy + dz*qz) / det
            if (v < 0 || u + v > 1) continue
            val distance = (bx*qx + by*qy + bz*qz) / det
            if (distance > 0 && distance < closest) {
                closest = distance
                hit = index
            }
        }
    }
    return hit
}
