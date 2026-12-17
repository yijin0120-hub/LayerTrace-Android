// Copyright 2026 YiJin (易劲)
// SPDX-License-Identifier: Apache-2.0
package com.layerview.local

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import android.graphics.Bitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.onSizeChanged
import androidx.core.graphics.createBitmap
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.conflate
import java.nio.ByteBuffer
import kotlin.math.*

internal object DepositionRaster {
    init { System.loadLibrary("layertrace") }
    external fun draw(bitmap: Bitmap, paths: ByteBuffer, start: Int, end: Int,
        ends: IntArray, dimensions: FloatArray, camera: FloatArray, tip: FloatArray,
        history: ByteBuffer, clear: Boolean, surface: ByteBuffer?): Boolean
}

internal data class PrintCamera(val w: Int, val h: Int, val yaw: Float, val pitch: Float,
                                val zoom: Float, val panX: Float, val panY: Float) {
    fun parameters(trace: Trace, floor: Double): FloatArray {
        val b=trace.bounds
        val yawRad=Math.toRadians(yaw.toDouble())
        val pitchRad=Math.toRadians(pitch.coerceIn(4f,89f).toDouble())
        val ca=cos(yawRad)
        val sa=sin(yawRad)
        val sp=sin(pitchRad)
        val cp=cos(pitchRad)
        val z=max(.01,b.high[2]-floor)
        val largest=max(1.0,max(b.span(0),b.span(1)).toDouble())
        val margin=largest*.05
        val x=b.span(0)*.5+margin
        val y=b.span(1)*.5+margin
        val width=2*(x*abs(ca)+y*abs(sa))
        val along=(y*abs(ca)+x*abs(sa))*sp
        val headroom=largest*.07
        val height=along*2+(z+headroom)*cp
        val scale=min(.94*w/width,.94*h/height)*zoom
        val plate=trace.settings.previewPlate
        return floatArrayOf(b.center(0).toFloat(),b.center(1).toFloat(),(floor+(z+headroom)*.5).toFloat(),
            scale.toFloat(),ca.toFloat(),sa.toFloat(),sp.toFloat(),cp.toFloat(),
            w*(.5f+panX),h*(.5f+panY),floor.toFloat(),plate.width*.5f,plate.depth*.5f,plate.spacing,
            min(x,y).toFloat()) // Marker scale follows the paths, independent of bed dimensions.
    }
}

private data class DepositFrame(val camera: PrintCamera, val cursor: Cursor?, val surface: ByteBuffer?)

private class Deposition(val trace: Trace, val profile: BeadProfile) {
    private var history=ByteBuffer.allocateDirect(0)
    private var camera: PrintCamera?=null
    private var paths=0

    fun render(frame: DepositFrame): ImageBitmap {
        val c=frame.camera
        val tip=frame.cursor
        val end=tip?.paths ?: trace.count
        val clear=c!=camera || end<paths
        val bytes=c.w*c.h*12
        if (history.capacity()<bytes) history=ByteBuffer.allocateDirect(bytes)
        val bitmap=createBitmap(c.w,c.h)
        val marker=if(tip==null) FloatArray(4) else floatArrayOf(tip.x.toFloat(),tip.y.toFloat(),
            tip.z.toFloat(),if(tip.role==6) -1f else tip.fraction.toFloat())
        check(DepositionRaster.draw(bitmap,trace.bytes,if(clear) 0 else paths,end,profile.ends,profile.sizes,
            c.parameters(trace,profile.floor),marker,history,clear,frame.surface))
        paths=end
        camera=c
        return bitmap.asImageBitmap()
    }
}

@Composable
internal fun DepositionView(player: PathPlayer, pose: ModelPose, fullscreen: Boolean, toggle: ()->Unit,
                            demo: Boolean, showTitle:Boolean, wide:Boolean, onFailure: ()->Unit) {
    val trace=player.trace
    var size by remember { mutableStateOf(IntSize.Zero) }
    var image by remember { mutableStateOf<ImageBitmap?>(null) }
    val fail by rememberUpdatedState(onFailure)
    val profile=trace.beadProfile
    var dragging by remember { mutableStateOf(false) }
    val moving=dragging || pose.animating || player.scrubbing
    val view=pose.camera
    val limit=if(moving && trace.count>30000) 720.0 else 1440.0
    val scale=min(1.0,limit/max(size.width,size.height).coerceAtLeast(1))
    val camera=PrintCamera((size.width*scale).roundToInt(),(size.height*scale).roundToInt(),
        Math.toDegrees(view.yaw).toFloat(),Math.toDegrees(view.pitch).toFloat(),view.zoom,view.x,view.y)
    val projection=remember(trace,camera,demo,moving) {
        if (!demo || moving) null else {
            val p=camera.parameters(trace,profile.floor)
            val view=p.take(8).map { it.toDouble() } + listOf(0.0,p[8].toDouble(),p[9].toDouble(),
                profile.wall.toDouble(),profile.nominal.toDouble())
            BenchProjection(camera.w,camera.h,view,true)
        }
    }
    val surface=rememberBenchSurface(trace,projection)
    val frame by rememberUpdatedState(DepositFrame(camera,player.cursor,surface))
    LaunchedEffect(trace) {
        try {
            val scene=Deposition(trace,profile)
            snapshotFlow {frame}.conflate().collect { next ->
                if (next.camera.w>0 && next.camera.h>0) {
                    image=withContext(Dispatchers.Default) { scene.render(next) }
                    player.displayed=next.cursor
                }
            }
        } catch(e: CancellationException) { throw e }
        catch (_: Exception) { fail() }
        catch (_: UnsatisfiedLinkError) { fail() }
    }
    Surface(Modifier.fillMaxSize(),shape=round,border=BorderStroke(1.dp,line)) {
        Column(Modifier.padding(horizontal=if(wide) 8.dp else 0.dp).padding(top=if(showTitle) 0.dp else 8.dp)) {
            if(showTitle) ViewTitle(pose)
            Box(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(12.dp)).background(Color(0xff122d27))
                .onSizeChanged { size=it }) {
                image?.let { Image(it,stringResource(R.string.animation_title),Modifier.fillMaxSize()) }
                    ?: CircularProgressIndicator(Modifier.align(Alignment.Center),color=Color(0xffb7f3ce))
                Spacer(Modifier.matchParentSize().canvasGestures(pose,{ dragging=it },pose::takeOver) { delta,scale,multi,anchor ->
                    pose.transform(delta.x/size.width.coerceAtLeast(1),delta.y/size.height.coerceAtLeast(1),scale,multi,anchor)
                    pose.pitch=pose.pitch.coerceIn(4f,89f)
                })
                ExpandButton(fullscreen,Modifier.align(Alignment.TopEnd).padding(9.dp),toggle)
            }
            ModelControls(pose)
        }
    }
}
