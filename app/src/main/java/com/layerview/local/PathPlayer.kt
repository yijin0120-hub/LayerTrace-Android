// Copyright 2026 YiJin (易劲)
// SPDX-License-Identifier: Apache-2.0
package com.layerview.local

import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

@Stable
internal class PathPlayer(
    val trace: Trace, initialLayer: Int = trace.heights.lastIndex, local: Boolean = false,
    offset: Double = 0.0, started: Boolean = false, rate: Float = 1f, isolated: Boolean = false,
    val animation: Boolean = false
) {
    private var selected by mutableIntStateOf(initialLayer)
    var layerOnly by mutableStateOf(local)
        private set
    var single by mutableStateOf(isolated)
    var playing by mutableStateOf(false)
        private set
    var speed by mutableFloatStateOf(rate)
    var scrubbing by mutableStateOf(false)
        private set
    private var active by mutableStateOf(started || animation)
    private var position by mutableDoubleStateOf(offset)
    private val range by derivedStateOf { PlaybackRange(trace,if(layerOnly) selected else null,animation) }
    val finished get() = active && position>=range.end
    val progress get() = range.progress(position)
    val cursor by derivedStateOf {
        when {
            !active || finished -> null
            animation -> trace.timeline.animationCursor(trace,position)
            else -> trace.timeline.locate(trace,position)
        }
    }
    val layer get() = cursor?.layer ?: if (finished && !layerOnly) trace.heights.lastIndex else selected
    // Rendering may trail the clock. Keep the role and height in sync with the visible tip.
    var displayed by mutableStateOf<Cursor?>(null)
    val labelCursor get() = if(playing) displayed ?: cursor else cursor
    val visibleLayer by derivedStateOf { labelCursor?.layer ?: layer }

    fun pause() { playing=false }

    fun scrub(dragging:Boolean) {
        if(dragging) pause()
        scrubbing=dragging
    }

    fun scrubLayer(index:Int) {
        // A short drag can round back to the same layer. Stop the clock without
        // discarding a partial path until a different layer is actually selected.
        if(index==layer) pause() else selectLayer(index)
    }

    fun playPause() {
        if (playing) return pause()
        if (finished) position=range.start
        displayed=null
        active=true
        playing=true
    }

    fun selectLayer(index: Int) {
        pause()
        selected=index.coerceIn(trace.heights.indices)
        active=animation
        position=if(animation) trace.timeline.animationStart(trace,selected) else trace.timeline.start(trace,selected)
    }

    fun switchRange() {
        if(animation) return
        val shown=visibleLayer
        pause()
        selected=shown
        layerOnly=!layerOnly
        single=layerOnly
        seek(0f)
    }

    fun seek(fraction: Float) {
        pause()
        active=true
        position=range.seek(fraction.toDouble())
    }

    suspend fun runClock() {
        var anchor = position
        var rate = speed
        var start = withFrameNanos { it }
        var previous = start
        while(playing) {
            val now = withFrameNanos { it }
            if (!playing) break
            if (now-previous < 30_000_000L && rate==speed) continue
            previous=now
            position=range.advance(anchor,(now-start)/1e6,rate)
            if(rate!=speed) {
                start=now
                anchor=position
                rate=speed
            }
            if (finished) pause()
        }
    }

    companion object {
        fun saver(trace: Trace, animation: Boolean) = listSaver<PathPlayer,Any>(
            save={ listOf(it.selected,it.layerOnly,it.position,it.active,it.speed,it.single) },
            restore={ PathPlayer(trace,it[0] as Int,it[1] as Boolean,it[2] as Double,it[3] as Boolean,
                it[4] as Float,it[5] as Boolean,animation) }
        )
    }
}

@Composable
internal fun rememberPlayer(trace: Trace, animation: Boolean=false): PathPlayer {
    val player=rememberSaveable(trace,animation,saver=PathPlayer.saver(trace,animation)) {
        PathPlayer(trace,animation=animation)
    }
    val owner=LocalLifecycleOwner.current
    DisposableEffect(owner,player) {
        val observer=LifecycleEventObserver { _, event -> if(event==Lifecycle.Event.ON_PAUSE) player.pause() }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(player,player.playing) {
        if(player.playing) player.runClock()
    }
    return player
}
