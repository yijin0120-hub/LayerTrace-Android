// Copyright 2026 YiJin (易劲)
// SPDX-License-Identifier: Apache-2.0
package com.layerview.local

import android.content.ContentResolver
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.IntentCompat

// Android Files may report .stl as application/vnd.ms-pki.stl. Like generic
// binary data, this ambiguous type needs a supported extension on the document.
internal val printTypes=mapOf(
    "text/x-gcode" to "gcode",
    "text/gcode" to "gcode",
    "application/x-gcode" to "gcode",
    "application/gcode" to "gcode",
    "model/gcode" to "gcode",
    "application/x-gco" to "gco",
    "text/x-gco" to "gco",
    "model/stl" to "stl",
    "model/x.stl-binary" to "stl",
    "model/x.stl-ascii" to "stl",
    "application/sla" to "stl",
    "application/x-stl" to "stl",
    "application/stl" to "stl",
    "application/x-sla" to "stl",
    "model/3mf" to "3mf",
    "application/vnd.ms-package.3dmanufacturing-3dmodel+xml" to "3mf",
    "application/vnd.ms-3mfdocument" to "3mf",
    "application/x-3mf" to "3mf",
    "application/3mf" to "3mf",
    "application/vnd.3mf" to "3mf"
)
private val formats=setOf("gcode","gco","3mf","stl")

internal fun printFileName(display:String?,segment:String?,mime:String?):String {
    fun leaf(name:String?)=name?.substringAfterLast('/')?.substringAfterLast('\\')
        ?.filterNot { it.isISOControl() || it in '\u202a'..'\u202e' || it in '\u2066'..'\u2069' }
        ?.trim()?.takeIf { it.isNotEmpty() && it!="." && it!=".." }
    val label=leaf(display)
    val path=leaf(segment)
    // Some file managers hide the extension in DISPLAY_NAME but include it in the URI.
    // Never override an explicit (possibly unsupported) suffix supplied by the provider.
    val name=if(label!=null && '.' !in label && path!=null && Import.Any.accepts(path)) path else label ?: path
    if(name!=null && '.' in name) {
        validate(name.substringAfterLast('.').lowercase() in formats,R.string.err_format)
        return name.takeLast(512)
    }
    val ext=printTypes[mime?.substringBefore(';')?.trim()?.lowercase()]
        ?: fail(if(name==null) R.string.err_name else R.string.err_format)
    return (name?.takeLast(500) ?: "LayerTrace")+".$ext"
}

internal fun ContentResolver.printName(uri:Uri,hint:String?=null):String {
    val display=try {
        query(uri,arrayOf(OpenableColumns.DISPLAY_NAME),null,null,null)?.use { rows ->
            val i=rows.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if(i>=0 && rows.moveToFirst()) rows.getString(i) else null
        }
    } catch(_:IllegalArgumentException) { null }
    catch(_:UnsupportedOperationException) { null }
    val type=if(hint in printTypes || '.' in (display ?: uri.lastPathSegment).orEmpty().substringAfterLast('/'))
        hint else getType(uri) ?: hint
    return printFileName(display,uri.lastPathSegment,type)
}

// A sender can supply the same item in data, EXTRA_STREAM and ClipData.
internal fun <T:Any> singleDocument(data:T?,stream:T?,clip:T?,count:Int):T? {
    if(count !in 0..1 || (count==1 && clip==null)) return null
    return listOfNotNull(data,stream,clip).distinct().singleOrNull()
}

internal data class IncomingFile(val uri:Uri?,val mime:String?=null)

internal fun Intent.incomingFile():IncomingFile? {
    if(action!=Intent.ACTION_VIEW && action!=Intent.ACTION_SEND) return null
    if(flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY!=0) return null
    val invalid=IncomingFile(null)
    return try {
        val stream=IntentCompat.getParcelableExtra(this,Intent.EXTRA_STREAM,Uri::class.java)
        if(hasExtra(Intent.EXTRA_STREAM) && stream==null) return invalid
        val clip=clipData
        val count=clip?.itemCount ?: 0
        val uri=singleDocument(data,stream,if(count==1) clip?.getItemAt(0)?.uri else null,count)
        if(uri?.scheme!=ContentResolver.SCHEME_CONTENT || uri.authority.isNullOrBlank()) invalid
        else IncomingFile(uri,type)
    } catch(_:RuntimeException) {
        // An invalid parcel must not interrupt an existing preview.
        invalid
    }
}
