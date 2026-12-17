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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import android.opengl.Matrix
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.*
import com.google.android.filament.utils.ModelViewer
import java.text.NumberFormat
import kotlinx.coroutines.CoroutineScope
import kotlin.math.*

@Stable
internal class ModelPose(
    initialYaw: Float = -24f, initialPitch: Float = 32f,
    x: Float = 0f, y: Float = 0f, factor: Float? = null, move: Boolean = false,
    private val homeZoom:Float=1f
) {
    var yaw by mutableFloatStateOf(initialYaw)
    var pitch by mutableFloatStateOf(initialPitch)
    var panX by mutableFloatStateOf(x)
    var panY by mutableFloatStateOf(y)
    var zoom by mutableFloatStateOf(factor ?: homeZoom)
    var panning by mutableStateOf(move)

    private val motion=CameraMotion()
    private fun destination()=CameraPosition(Math.toRadians(yaw.toDouble()),Math.toRadians(pitch.toDouble()),zoom,panX,panY)
    val camera get()=motion.frame ?: destination()
    val animating get()=motion.frame!=null

    fun animateControl(scope:CoroutineScope,factor:Float?=null) {
        val from=destination()
        if(factor==null) reset() else transform(0f,0f,factor,true)
        motion.start(scope,from,destination(),if(factor==null) 280 else 165)
    }

    fun takeOver() {
        val current=motion.stop() ?: return
        yaw=Math.toDegrees(current.yaw).toFloat()
        pitch=Math.toDegrees(current.pitch).toFloat()
        panX=current.x
        panY=current.y
        zoom=current.zoom
    }

    fun reset() {
        yaw = -24f
        pitch = 32f
        zoom = homeZoom
        panX = 0f
        panY = 0f
    }

    fun transform(dx: Float, dy: Float, scale: Float, multi: Boolean,anchor:Offset=Offset.Zero) {
        if(panning || multi) {
            val next=(zoom*scale).coerceIn(.35f,12f)
            panX=anchoredPan(panX,anchor.x,dx,zoom,next)
            panY=anchoredPan(panY,anchor.y,dy,zoom,next)
            zoom=next
        } else {
            yaw=(yaw+dx*260f)%360f
            pitch=(pitch+dy*210f).coerceIn(-90f,90f)
        }
    }

    companion object {
        val saver=listSaver<ModelPose,Any>(
            save={listOf(it.yaw,it.pitch,it.panX,it.panY,it.zoom,it.panning,it.homeZoom)},
            restore={ModelPose(it[0] as Float,it[1] as Float,it[2] as Float,it[3] as Float,it[4] as Float,
                it[5] as Boolean,it.getOrNull(6) as? Float ?: 1f)}
        )
    }
}

// Rotate around the center of the normalized model, independent of the slicer's origin.
// The mesh node has a 45° initial tilt. Applying the inverse here lets us orbit the build Z axis.
internal class ModelTransform(private val viewer: ModelViewer,mesh:Mesh) {
    private val transforms=viewer.engine.transformManager
    private val root=transforms.getInstance(requireNotNull(viewer.asset).root)
    private val home=FloatArray(16).also { transforms.getTransform(root,it) }
    // Filament normalized the entire scene, including the reference plane.
    // Keep the camera framed on the model even for tiny parts on a large bed.
    private val framing=if(mesh.plate==null) 1f else with(mesh.bounds) {
        val horizontal=max(span(0),span(1))
        val span=max(1.25f*horizontal,.75f*(span(2)+horizontal)).coerceAtLeast(.001f)
        2f/(span*abs(home[0]).coerceAtLeast(1e-8f))
    }
    private val adjust=FloatArray(16)
    private val matrix=FloatArray(16)
    private val projection=DoubleArray(16)
    private var width=0
    private var height=0
    private var zoom=0f
    private var x=0f
    private var y=0f
    private var yaw=0f
    private var pitch=0f

    fun update(w: Int,h: Int,pose: ModelPose) {
        if(w==0 || h==0) return
        val camera=pose.camera
        val nextYaw=Math.toDegrees(camera.yaw).toFloat()
        val nextPitch=Math.toDegrees(camera.pitch).toFloat()
        if(w==width && h==height && zoom==camera.zoom && x==camera.x && y==camera.y &&
            yaw==nextYaw && pitch==nextPitch) return
        width=w
        height=h
        zoom=camera.zoom
        x=camera.x
        y=camera.y
        yaw=nextYaw
        pitch=nextPitch
        viewer.cameraFocalLength=42f*min(1f,w.toFloat()/h)*zoom
        viewer.camera.getCullingProjectionMatrix(projection)
        val px=(8*x/projection[0]).toFloat()
        val py=(-8*y/projection[5]).toFloat()
        if(!px.isFinite() || !py.isFinite()) {width=0; return}
        Matrix.setIdentityM(adjust,0)
        Matrix.translateM(adjust,0,px,py,-4f)
        Matrix.rotateM(adjust,0,pitch,1f,0f,0f)
        Matrix.rotateM(adjust,0,yaw,0f,1f,0f)
        Matrix.rotateM(adjust,0,-45f,1f,0f,0f)
        Matrix.scaleM(adjust,0,framing,framing,framing)
        Matrix.translateM(adjust,0,0f,0f,4f)
        Matrix.multiplyMM(matrix,0,adjust,0,home,0)
        transforms.setTransform(root,matrix)
    }
}

@Composable
internal fun ViewTitle(pose:ModelPose) {
    Row(Modifier.fillMaxWidth().heightIn(min=40.dp).padding(horizontal=9.dp),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.view_3d),fontSize=13.sp,fontWeight=FontWeight.Bold)
        Text(stringResource(if(pose.panning) R.string.view_pan_hint else R.string.view_rotate_hint),
            Modifier.weight(1f),fontSize=11.sp,color=muted,maxLines=1,overflow=TextOverflow.Ellipsis,
            textAlign=androidx.compose.ui.text.style.TextAlign.End)
    }
}

@Composable
private fun ViewportAction(text:String,small:Boolean,active:Boolean?=null,description:String?=null,click:()->Unit) {
    val press=remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val fill by androidx.compose.animation.animateColorAsState(if(active==true) Color(0xffdae8dd) else tint,
        androidx.compose.animation.core.tween(160),label="gesture mode")
    Box(Modifier.widthIn(min=if(small) 32.dp else 40.dp).heightIn(min=39.dp).pressFeedback(press,.92f)
        .clip(RoundedCornerShape(10.dp)).background(fill)
        .clickable(press,LocalIndication.current,role=Role.Button,onClick=click).semantics {
            if(description!=null) contentDescription=description
            if(active!=null) selected=active
        }.padding(horizontal=if(small) 4.dp else 7.dp),contentAlignment=Alignment.Center) {
        Text(text,color=green,fontWeight=if(active==true) FontWeight.Bold else FontWeight.Medium,
            fontSize=if(description!=null) 17.sp else if(small) 12.sp else 13.sp,maxLines=1)
    }
}

@Composable
internal fun ViewportControls(zoom:Float,scale:(Float)->Unit,reset:()->Unit,
                              actions:@Composable RowScope.(Boolean)->Unit) {
    val locale=LocalConfiguration.current.locales[0]
    val percent=remember(locale) { NumberFormat.getPercentInstance(locale) }
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal=8.dp).padding(top=7.dp,bottom=8.dp)) {
        val small=maxWidth<340.dp
        val scrollable=maxWidth<238.dp || androidx.compose.ui.platform.LocalDensity.current.fontScale>1.2f
        Row(if(scrollable) Modifier.horizontalScroll(rememberScrollState()).widthIn(min=maxWidth) else Modifier.fillMaxWidth(),
            verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(if(small) 3.dp else 5.dp)) {
            actions(small)
            Spacer(Modifier.weight(1f))
            ZoomControls(percent.format(zoom),small,scale,reset)
        }
    }
}

@Composable
internal fun ZoomControls(percent:String,small:Boolean,scale:(Float)->Unit,reset:()->Unit) {
    ViewportAction("−",small,description=stringResource(R.string.zoom_out)) { scale(1/1.3f) }
    Text(percent,Modifier.widthIn(min=if(small) 36.dp else 44.dp),fontSize=13.sp,color=ink,maxLines=1,
        textAlign=androidx.compose.ui.text.style.TextAlign.Center)
    ViewportAction("+",small,description=stringResource(R.string.zoom_in)) { scale(1.3f) }
    ViewportAction(stringResource(R.string.reset),small,click=reset)
}

@Composable
internal fun ModelControls(pose: ModelPose) {
    val scope=rememberCoroutineScope()
    ViewportControls(pose.camera.zoom,{pose.animateControl(scope,it)},{pose.animateControl(scope)}) { small ->
        ViewportAction(stringResource(R.string.drag_orbit),small,!pose.panning) { pose.panning=false }
        ViewportAction(stringResource(R.string.drag_move),small,pose.panning) { pose.panning=true }
    }
}
