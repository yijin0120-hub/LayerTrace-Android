// Copyright 2026 YiJin (易劲)
// SPDX-License-Identifier: Apache-2.0
package com.layerview.local

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.NumberFormat
import java.util.concurrent.CancellationException

/** One token per import. Only the reader thread may advance past the last cancellable byte. */
internal class SliceReadProgress(val name:String,val download:Boolean=false,private val onCancel:()->Unit={}) {
    var percent by mutableIntStateOf(0)
        private set
    var unknownSize by mutableStateOf(download)
    var cancelled by mutableStateOf(false)
        private set
    private var abort: (() -> Unit)?=null

    // The download worker and the cancel button race to release one connection.
    @Synchronized fun attachRequest(stop:()->Unit) {
        checkActive()
        abort=stop
    }

    @Synchronized fun detachRequest():Boolean {
        val attached=abort!=null
        abort=null
        return attached
    }

    fun checkActive() {
        if(cancelled) throw CancellationException()
    }

    @Synchronized fun update(value:Int) {
        checkActive()
        percent=value
    }

    fun cancel() {
        val stop=synchronized(this) {
            if(percent>=100 || cancelled) return
            cancelled=true
            abort.also { abort=null }
        }
        onCancel()
        stop?.invoke()
    }
}

private data class LoadingInfo(val status:Int,val name:String?,val read:SliceReadProgress?)

@Composable
internal fun LoadingOverlay(vm:WorkshopState) {
    val busy=vm.busy
    val visible=remember { androidx.compose.animation.core.MutableTransitionState(false) }
    visible.targetState=busy
    val current=if(busy) LoadingInfo(vm.status,vm.loadingName,vm.reading) else null
    var last by remember { mutableStateOf<LoadingInfo?>(null) }
    if(current!=null) SideEffect { last=current }
    if(!busy && visible.isIdle) {
        if(last!=null) SideEffect { last=null }
        return
    }
    val info=current ?: last ?: return
    BackHandler(enabled=busy) { info.read?.cancel() }
    // Block input immediately, but let quick opens finish without flashing a dialog.
    if(busy) Spacer(Modifier.fillMaxSize().pointerInput(Unit) {
        awaitPointerEventScope {
            while(true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
        }
    })
    AnimatedVisibility(visible,enter=fadeIn(tween(180,65)),exit=fadeOut(tween(145))) {
        Box(Modifier.fillMaxSize().background(Color(0x32213e32)).safeDrawingPadding(),
            contentAlignment=Alignment.Center) {
            Surface(Modifier.widthIn(max=388.dp).fillMaxWidth(.85f).sectionEntrance(Unit),
                shape=RoundedCornerShape(22.dp),color=Color(0xfaffffff),
                border=BorderStroke(1.dp,line),shadowElevation=7.dp) {
                LoadingCard(info,busy)
            }
        }
    }
}

@Composable
private fun LoadingCard(info:LoadingInfo,busy:Boolean) {
    val locale=LocalConfiguration.current.locales[0]
    val percent=remember(locale) { NumberFormat.getPercentInstance(locale) }
    val read=info.read
    val cancellable=read!=null && read.percent<100
    val label=when {
        read?.cancelled==true -> R.string.web_cancelling
        cancellable && read?.download==true -> R.string.web_downloading
        cancellable -> R.string.reading_paths
        read!=null -> R.string.building_preview
        else -> info.status
    }
    Column(Modifier.animateContentSize(tween(180,easing=easeOut)).verticalScroll(rememberScrollState()).padding(17.dp)) {
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(13.dp)) {
            Box(Modifier.size(48.dp).background(tint,RoundedCornerShape(15.dp)),contentAlignment=Alignment.Center) {
                CircularProgressIndicator(Modifier.size(29.dp),strokeWidth=3.dp)
            }
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(5.dp)) {
                Text(stringResource(label),fontWeight=FontWeight.Bold,fontSize=16.sp,lineHeight=21.sp)
                val name=read?.name ?: info.name
                if(name!=null) Text(name,fontSize=12.sp,lineHeight=17.sp,color=muted,maxLines=2,overflow=TextOverflow.MiddleEllipsis)
            }
            if(read!=null && cancellable && !read.unknownSize) Text(percent.format(read.percent/100.0),color=green,fontWeight=FontWeight.Bold)
        }
        if(read!=null && cancellable) {
            val bar=Modifier.fillMaxWidth().padding(vertical=12.dp)
            if(read.unknownSize) LinearProgressIndicator(modifier=bar,trackColor=tint)
            else LinearProgressIndicator(progress={read.percent/100f},modifier=bar,trackColor=tint)
            TextButton(read::cancel,Modifier.align(Alignment.End),enabled=busy && !read.cancelled) { Text(stringResource(R.string.cancel)) }
        }
    }
}
