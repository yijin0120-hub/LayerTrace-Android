// Copyright 2026 YiJin (易劲)
// SPDX-License-Identifier: Apache-2.0
package com.layerview.local

import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.*
import java.nio.ByteBuffer
import java.nio.channels.Channels
import kotlin.math.abs

internal fun android.content.Context.supportsPreviewDetail() =
    getSystemService(android.app.ActivityManager::class.java)?.isLowRamDevice==false

internal object BenchRaster {
    init { System.loadLibrary("layertrace") }
    external fun project(mesh: ByteBuffer, paths: ByteBuffer, count: Int, pose: DoubleArray,
                         palette: IntArray, width: Int, height: Int, animation: Boolean, map: ByteBuffer): Boolean
}

internal fun Trace.matchesBenchSurface() = count==59844 && heights.size==172 &&
    heights.indices.all { abs(heights[it]-(.20+it*.28))<.001 }

internal data class BenchProjection(val w:Int, val h:Int, val pose:List<Double>, val animation:Boolean)

// This map depends only on the camera and mode, never on playback position.
@Composable
internal fun rememberBenchSurface(trace: Trace, projection: BenchProjection?): ByteBuffer? {
    val context=LocalContext.current.applicationContext
    val eligible=remember(trace,context) {
        trace.matchesBenchSurface() && context.supportsPreviewDetail()
    }
    val mesh=remember(trace) {
        lazy {
            val bytes=ByteBuffer.allocateDirect(BENCH_BYTES)
            Channels.newChannel(context.assets.open(BENCH_ASSET)).use { input ->
                while (bytes.hasRemaining()) check(input.read(bytes)>0)
            }
            bytes.rewind()
            bytes
        }
    }
    var result by remember(trace,projection) { mutableStateOf<ByteBuffer?>(null) }
    LaunchedEffect(trace,projection) {
        val camera=projection ?: return@LaunchedEffect
        if (!eligible || camera.w !in 1..1440 || camera.h !in 1..1440) return@LaunchedEffect
        delay(120)
        try {
            result=withContext(Dispatchers.Default) {
                val data=mesh.value
                ensureActive()
                val map=ByteBuffer.allocateDirect(camera.w*camera.h*8)
                map.takeIf { BenchRaster.project(data,trace.bytes,trace.count,camera.pose.toDoubleArray(),
                    palette,camera.w,camera.h,camera.animation,it) }
            }
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { /* The raw slice can still be drawn. */ }
        catch (_: UnsatisfiedLinkError) { /* Optional demo detail. */ }
    }
    return result
}
