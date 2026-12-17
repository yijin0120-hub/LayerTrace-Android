// Copyright 2026 YiJin (易劲)
// SPDX-License-Identifier: Apache-2.0
package com.layerview.local

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput

// Camera offsets use fractions of the viewport measured from its center.
internal fun Offset.cameraAnchor(width:Int,height:Int)=
    Offset(x/width.coerceAtLeast(1)-.5f,y/height.coerceAtLeast(1)-.5f)

// Carry the point under the previous centroid to the new one, even at the zoom limits.
internal fun anchoredPan(pan:Float,anchor:Float,delta:Float,zoom:Float,next:Float):Float {
    val limit=.5f+next*.65f
    return (pan+(pan-anchor)*(next/zoom-1f)+delta).coerceIn(-limit,limit)
}

// Install on the canvas below its floating buttons. Capture before the page's
// scroll detector, even when a drag starts vertically or leaves the viewport.
internal fun Modifier.canvasGestures(key:Any, moving:(Boolean)->Unit, takeOver:()->Unit,
                                     transform:(Offset,Float,Boolean,Offset)->Unit) =
    pointerInput(key) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed=false,pass=PointerEventPass.Initial).consume()
            takeOver()
            var pending=Offset.Zero
            var dragging=false
            var pinched=false
            try {
                do {
                    val event=awaitPointerEvent(PointerEventPass.Initial)
                    val multi=event.changes.count { it.pressed }>1
                    if(multi) pinched=true
                    val delta=event.calculatePan()
                    val zoom=event.calculateZoom()
                    if(event.changes.any { it.previousPressed!=it.pressed }) {
                        // Rebase on a changed pointer set, so lifting one finger never rotates the view.
                        dragging=multi
                        pending=Offset.Zero
                    } else if(!pinched || multi) {
                        pending+=delta
                        if(multi || pending.getDistance()>viewConfiguration.touchSlop) dragging=true
                        if(dragging && (pending!=Offset.Zero || zoom!=1f)) {
                            moving(true)
                            val anchor=if(multi) event.calculateCentroid(useCurrent=false)
                                .cameraAnchor(size.width,size.height) else Offset.Zero
                            transform(pending,zoom,multi,anchor)
                            pending=Offset.Zero
                        }
                    }
                    event.changes.forEach { it.consume() }
                } while(event.changes.any { it.pressed })
            } finally {
                moving(false)
            }
        }
    }
