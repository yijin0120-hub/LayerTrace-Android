// Copyright 2026 YiJin (易劲)
// SPDX-License-Identifier: Apache-2.0
package com.layerview.local

import android.content.Context
import android.graphics.Bitmap
import androidx.core.graphics.createBitmap
import android.view.Choreographer
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.TextureView
import android.view.View
import android.widget.FrameLayout
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.*
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.viewinterop.AndroidView
import com.google.android.filament.IndirectLight
import com.google.android.filament.utils.ModelViewer
import com.google.android.filament.utils.Utils
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.conflate
import java.nio.ByteBuffer
import kotlin.math.*

internal object Raster {
    init { System.loadLibrary("layertrace") }
    external fun draw(bitmap: Bitmap, data: ByteBuffer, first: Int, detail: Int, end: Int, camera: DoubleArray,
                      palette: IntArray, hidden: Int, travel: ByteBuffer, travelFirst: Int, travelEnd: Int,
                      history: ByteBuffer?, clear: Boolean, partial: Int, fraction: Double,
                      surface: ByteBuffer?, completed: Int): Boolean
}

// Outer, inner, surface, infill, support, unclassified and travel.
val palette = intArrayOf(0xff935d,0xf6cd59,0xff7770,0xe76569,0x80ca81,0xd4f984,0x92aca9)
@OptIn(ExperimentalCoroutinesApi::class)
internal val renderer = Dispatchers.Default.limitedParallelism(1)

internal class PlaybackCache {
    var buffer: ByteBuffer? = null
    var key: FrameRequest? = null
    var paths = 0
    var hops = 0
}

internal data class FrameRequest(
    val size: IntSize, val yaw: Double, val pitch: Double, val zoom: Float,
    val panX: Float, val panY: Float, val layer: Int, val single: Boolean, val mask: Int, val shell: Boolean,
    val travel: Boolean, val cursor: Cursor?, val moving:Boolean, val orbit:Boolean
) {
    private data class Projection(val w:Int, val h:Int, val camera:DoubleArray)

    fun benchProjection(t:Trace): BenchProjection {
        val (w,h,camera)=projection(t,t.bounds)
        return BenchProjection(w,h,camera.toList(),false)
    }

    private fun projection(t:Trace, b:Extent): Projection {
        val limit=if(moving && !single && t.count>30000) 720.0 else 1280.0
        val ratio = min(1.0,limit/max(size.width,size.height))
        val w = max(1,(size.width*ratio).roundToInt())
        val h = max(1,(size.height*ratio).roundToInt())
        val sx = abs(cos(yaw))*b.span(0)+abs(sin(yaw))*b.span(1)
        val sy = (abs(sin(yaw))*b.span(0)+abs(cos(yaw))*b.span(1))*abs(sin(pitch))+b.span(2)*cos(pitch)
        val scale = if(orbit) min(w*.84/max(1.0,sx),h*.83/max(1.0,sy))*zoom
            else min(w*.92/max(1.0,sx),h*.90/max(1.0,sy))*zoom
        val camera = doubleArrayOf(b.center(0),b.center(1),if(single) t.heights[layer].toDouble() else b.center(2),
            scale,cos(yaw),sin(yaw),sin(pitch),cos(pitch),0.0,w*(.5+panX),h*(.5+panY),
            t.beadProfile.wall.toDouble(),t.beadProfile.nominal.toDouble())
        return Projection(w,h,camera)
    }

    fun render(t: Trace, cache: PlaybackCache, shared: Extent?=null, surface: ByteBuffer?=null): ImageBitmap {
        val b = shared ?: t.bounds
        val (w,h,camera)=projection(t,b)
        val end = cursor?.paths ?: t.ends[layer]
        val travelEnd = if (travel) cursor?.hops ?: t.travelEnds[layer] else 0
        // In cumulative playback a layer change alone does not change the projection.
        val key = if (cursor!=null || shared!=null) copy(layer=if(single) layer else 0,cursor=null) else null
        val reuse = key!=null && key==cache.key && cache.paths<=end && cache.hops<=travelEnd
        if (key!=null && (cache.buffer?.capacity() ?: 0)<w*h*8) cache.buffer=ByteBuffer.allocateDirect(w*h*8)
        if (key==null) cache.buffer=null
        // Shared comparisons start at the first numbered layer. Normal playback
        // still includes the complete sequence of priming and printing moves.
        val firstLayer=if(single) layer else if(shared!=null) t.firstPrintLayer else 0
        val start = if (reuse) cache.paths else t.layerStart(firstLayer)
        val detail = if (shell) t.layerStart(layer) else start
        val travelFirst = if (reuse) cache.hops else if (travel) t.travelStart(if(shell) layer else firstLayer) else 0
        val partial = when {
            cursor==null -> 0
            cursor.role!=6 -> 1
            travel -> 2
            else -> 0
        }
        val bmp = createBitmap(w,h)
        check(Raster.draw(bmp,t.bytes,start,detail,end,camera,palette,mask,t.travel,
            travelFirst,travelEnd,cache.buffer,!reuse,partial,cursor?.fraction ?: 0.0,
            surface,if (end==t.count) t.ends.size else cursor?.layer ?: layer))
        cache.key=key
        cache.paths=end
        cache.hops=travelEnd
        bmp.drawPlate(b,camera,single,t.settings.previewPlate)
        if (cursor!=null) bmp.drawNozzle(t,cursor,camera,mask)
        return bmp.asImageBitmap()
    }
}

@Composable
internal fun TraceView(t: Trace, layer: Int, single: Boolean, mask: Int, modifier: Modifier,
              cursor: Cursor?, fullscreen: Boolean, toggle: ()->Unit, showTravel: Boolean, demo:Boolean,
              pose:PathPose, sidebar:Boolean, scrubbing:Boolean, onFrame: (Cursor?)->Unit) {
    var size by remember { mutableStateOf(IntSize.Zero) }
    var image by remember { mutableStateOf<ImageBitmap?>(null) }
    val view=pose.view
    val scope=rememberCoroutineScope()
    var dragging by remember { mutableStateOf(false) }
    val moving=dragging || pose.animating || scrubbing
    val camera=pose.camera
    val zoom=camera.zoom
    val shell=pose.shell
    val canShowShell = cursor==null && !single && view!=0 && t.pathCounts[0]>0 && (mask and 1)==0
    val frame=FrameRequest(size,camera.yaw,camera.pitch,zoom,camera.x,camera.y,layer,single,mask,
        shell && canShowShell,showTravel,cursor,moving,orbit=view==1)
    val enhance=demo && !moving && view!=0 && !single && !frame.shell && mask==0 && !showTravel && size!=IntSize.Zero
    val projection=remember(t,enhance,size,camera) {
        if (enhance) frame.benchProjection(t) else null
    }
    val surface=rememberBenchSurface(t,projection)
    val request by rememberUpdatedState(frame to surface)
    val displayed by rememberUpdatedState(onFrame)
    LaunchedEffect(t) {
        // Finish the current frame and skip intermediate requests during scrubbing.
        val cache = PlaybackCache()
        snapshotFlow { request }.conflate().collect { (next,map) ->
            if (next.size.width>0 && next.size.height>0) {
                image = withContext(renderer) { next.render(t,cache,surface=map) }
                displayed(next.cursor)
            }
        }
    }
    Surface(modifier,shape=round,border=androidx.compose.foundation.BorderStroke(1.dp,line)) {
        Column(Modifier.padding(if(sidebar) 8.dp else 0.dp)) {
            if (!sidebar) PathViewControls(pose)
            Box(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(12.dp))
                .background(Brush.radialGradient(listOf(Color(0xff294039),Color(0xff172c27))))
                .onSizeChanged { size=it }) {
                image?.let { Image(it,t.layerDescription(layer),Modifier.fillMaxSize()) }
                    ?: CircularProgressIndicator(Modifier.align(Alignment.Center),color=Color(0xffbcfbd9))
                Spacer(Modifier.matchParentSize().canvasGestures(view,{ dragging=it },pose::takeOver) { delta,factor,multi,anchor ->
                    pose.transform(delta.x,delta.y,factor,multi,size,anchor)
                })
                ExpandButton(fullscreen,Modifier.align(Alignment.TopEnd).padding(8.dp),toggle)
            }
            ViewportControls(zoom,{pose.zoomBy(scope,it)},{pose.moveTo(scope,view)}) { small ->
                if (canShowShell) {
                    val label = stringResource(R.string.shell_toggle)
                    SmallAction(stringResource(if(shell) R.string.shell else R.string.all_paths),
                        Modifier.semantics { contentDescription=label; selected=shell }) { pose.shell=!shell }
                } else {
                    // Match the shell action's touch target so starting playback
                    // does not resize the scene and invalidate the frame cache.
                    Box(Modifier.heightIn(min=48.dp),contentAlignment=Alignment.CenterStart) {
                        val hint=stringResource(if(view==1) R.string.rotate else R.string.pan)
                        val short=stringResource(if(view==1) R.string.drag_orbit else R.string.drag_move)
                        Text(if(small) short else hint,Modifier.semantics { contentDescription=hint },
                            color=muted,fontSize=11.sp,maxLines=1)
                    }
                }
            }
        }
    }
}

private class MeshSurface(context: Context) : TextureView(context) {
    lateinit var pose: ModelPose
    private var previous = Offset.Zero
    private var span = 0f
    private var dragging = false
    private var pinched = false
    private val slop = android.view.ViewConfiguration.get(context).scaledTouchSlop
    var pick: ((Float,Float)->Unit)? = null
    private var tap: Offset? = null
    private val taps = GestureDetector(context, object: GestureDetector.SimpleOnGestureListener() {
        override fun onDown(e: MotionEvent) = true
        override fun onSingleTapUp(e: MotionEvent): Boolean {
            tap = Offset(e.x,e.y)
            return true
        }
    })

    override fun onTouchEvent(event: MotionEvent): Boolean {
        // AndroidView normally hands vertical movement back to Compose before
        // TextureView sees it. Own the entire stream, including pointer changes.
        when(event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                pose.takeOver()
                parent?.requestDisallowInterceptTouchEvent(true)
            }
            MotionEvent.ACTION_UP,MotionEvent.ACTION_CANCEL -> parent?.requestDisallowInterceptTouchEvent(false)
        }
        if (pick != null) taps.onTouchEvent(event)
        val multi=event.pointerCount>1
        val a=Offset(event.x,event.y)
        val b=if(multi) Offset(event.getX(1),event.getY(1)) else a
        val center=(a+b)*.5f
        val distance=(b-a).getDistance()
        when(event.actionMasked) {
            MotionEvent.ACTION_DOWN,MotionEvent.ACTION_POINTER_DOWN -> {
                pinched=multi
                previous=center
                span=distance
                dragging=multi
            }
            MotionEvent.ACTION_MOVE -> {
                if(pinched && !multi) return true
                val delta=center-previous
                if(!dragging && delta.getDistance()>slop) dragging=true
                if(dragging && width>0 && height>0) {
                    val factor=if(multi && span>slop && distance>slop) distance/span else 1f
                    pose.transform(delta.x/width,delta.y/height,factor,multi,previous.cameraAnchor(width,height))
                    previous=center
                    span=distance
                }
            }
            MotionEvent.ACTION_POINTER_UP -> {
                // Pointer indices compact after UP. Rebase on the remaining pair.
                dragging=event.pointerCount>=3
                if(dragging) {
                    val first=if(event.actionIndex==0) b else a
                    val second=if(event.actionIndex<=1) Offset(event.getX(2),event.getY(2)) else b
                    previous=(first+second)*.5f
                    span=(second-first).getDistance()
                }
            }
        }
        if (tap != null) performClick()
        return true
    }

    override fun performClick(): Boolean {
        val handled = super.performClick()
        val select = pick ?: return handled
        val point = tap ?: Offset(width*.5f,height*.5f)
        tap = null
        select(point.x,point.y)
        return true
    }
}

@Composable
internal fun MeshView(mesh: Mesh, pose: ModelPose, modifier: Modifier, selection: Int, onSelect: (Int)->Unit) {
    var error by remember { mutableStateOf(false) }
    val select by rememberUpdatedState(onSelect)
    val scope = rememberCoroutineScope()
    var pending by remember { mutableStateOf<Job?>(null) }
    LaunchedEffect(selection) { pending?.cancel() }
    if (error) {
        Box(modifier,contentAlignment=Alignment.Center) { Text(stringResource(R.string.err_gpu)) }
        return
    }
    AndroidView(modifier=modifier, factory={ context ->
        val frame = FrameLayout(context)
        frame.setBackgroundColor(0xff0c201d.toInt())
        val surface = MeshSurface(context)
        surface.pose = pose
        surface.contentDescription = context.getString(R.string.model)
        frame.addView(surface)
        try {
            Utils.init()
            val viewer = ModelViewer(surface)
            viewer.loadModelGlb(mesh.glb.duplicate().order(mesh.glb.order()))
            checkNotNull(viewer.asset)
            viewer.transformToUnitCube()
            val transform=ModelTransform(viewer,mesh)
            // Diffuse light preserves detail on shaded faces and in recesses.
            viewer.scene.indirectLight = IndirectLight.Builder()
                .irradiance(1, floatArrayOf(1f,1f,1f))
                .intensity(9500f)
                .build(viewer.engine)
            if (context.supportsPreviewDetail()) {
                viewer.view.ambientOcclusionOptions=viewer.view.ambientOcclusionOptions.apply {
                    enabled=true
                    radius=.18f
                    intensity=1.6f
                    power=1.4f
                    resolution=.5f
                }
            }
            val lights = viewer.engine.lightManager
            val sun = lights.getInstance(viewer.light)
            lights.setDirection(sun,.55f,-.66f,-.51f)
            lights.setIntensity(sun,60000f)
            val clear = viewer.renderer.clearOptions
            clear.clear = true
            clear.clearColor = floatArrayOf(.009f,.025f,.022f,1f)
            viewer.renderer.clearOptions = clear
            val overlay = if (mesh.instances.first().objectId.isEmpty()) null
                else MeshOverlay(context).also { it.bind(viewer); frame.addView(it) }
            if (overlay != null) {
                surface.isClickable = true
                surface.pick = { x,y ->
                    overlay.ray(x,y) { origin, direction ->
                        pending?.cancel()
                        pending = scope.launch {
                            select(withContext(Dispatchers.Default) { mesh.pick(origin,direction) })
                        }
                    }
                }
            }
            val loader=android.widget.ProgressBar(context)
            loader.indeterminateTintList=android.content.res.ColorStateList.valueOf(0xffb7f3ce.toInt())
            val diameter=(36*context.resources.displayMetrics.density).roundToInt()
            frame.addView(loader,FrameLayout.LayoutParams(diameter,diameter,android.view.Gravity.CENTER))
            val clock = Choreographer.getInstance()
            val loop = object : Choreographer.FrameCallback, View.OnAttachStateChangeListener {
                private var readyFrames=0
                private var loadedAt=0L
                private var lastStamp=0L
                override fun doFrame(time: Long) {
                    if (!surface.isAttachedToWindow) return
                    if (surface.isShown && surface.windowVisibility==View.VISIBLE) {
                        transform.update(surface.width,surface.height,pose)
                        viewer.render(time)
                        overlay?.frame()
                        if(readyFrames<3 && viewer.scene.renderableCount>0) {
                            // Choreographer ticks may repeat the same blank texture during a cold upload.
                            // Wait for new surface frames after the scene becomes renderable.
                            val stamp=surface.surfaceTexture?.timestamp ?: 0L
                            if(loadedAt==0L) {
                                loadedAt=time
                                lastStamp=stamp
                            }
                            if((stamp>0 && stamp!=lastStamp) || time-loadedAt>5_000_000_000L) {
                                lastStamp=stamp
                                if(++readyFrames==3) loader.animate().alpha(0f).setDuration(140)
                                    .withEndAction { frame.removeView(loader) }.start()
                            }
                        }
                    }
                    clock.postFrameCallback(this)
                }
                override fun onViewAttachedToWindow(v: View) { clock.postFrameCallback(this) }
                override fun onViewDetachedFromWindow(v: View) { clock.removeFrameCallback(this) }
            }
            surface.addOnAttachStateChangeListener(loop)
        } catch (_: Exception) { error=true }
        frame
    }, update={ frame ->
        (frame.getChildAt(1) as? MeshOverlay)?.bounds = mesh.instances.getOrNull(selection)?.bounds
    })
}
