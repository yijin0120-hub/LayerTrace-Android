// Copyright 2026 YiJin (易劲)
// SPDX-License-Identifier: Apache-2.0
package com.layerview.local

import android.content.ActivityNotFoundException
import android.content.ContentResolver
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext

// MIME labels vary by provider. Unknown print extensions commonly arrive as
// octet-stream. Keep this exception out of the table used to infer file names.
internal fun Import.mimeTypes(platformType:(String)->String?={ null },honor:Boolean=false):Array<String> = buildSet {
    printTypes.forEach { (mime,ext) -> if(ext in extensions) add(mime) }
    if("stl" in extensions) add("application/vnd.ms-pki.stl")
    for(ext in extensions) {
        val mime=platformType(ext)?.substringBefore(';')?.trim()?.lowercase()
        if(mime!=null && '/' in mime && '*' !in mime) add(mime)
        else add("application/octet-stream")
    }
    // Providers may disagree with the platform map. Limit the additional
    // text and archive fallbacks to the reported Honor compatibility issue.
    if(honor) {
        add("application/octet-stream")
        if("gcode" in extensions) add("text/plain")
        if("3mf" in extensions) {
            add("application/zip")
            add("application/x-zip-compressed")
        }
    }
}.toTypedArray()

@Composable
internal fun rememberPrintPicker(onOpen:(Import,Uri)->Unit):(Import)->Unit {
    var request by rememberSaveable { mutableStateOf<Import?>(null) }
    val context=LocalContext.current
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val mode=request
        request=null
        if(mode!=null && result.resultCode==android.app.Activity.RESULT_OK) {
            val data=result.data
            val uri=data?.data ?: data?.clipData?.takeIf { it.itemCount==1 }?.getItemAt(0)?.uri
            if(uri?.scheme==ContentResolver.SCHEME_CONTENT && !uri.authority.isNullOrBlank()) onOpen(mode,uri)
            else Toast.makeText(context,R.string.err_incoming,Toast.LENGTH_LONG).show()
        }
    }
    return { mode ->
        if(request==null) {
            val honor=Build.BRAND.equals("honor",true) || Build.MANUFACTURER.equals("honor",true)
            val types=mode.mimeTypes(MimeTypeMap.getSingleton()::getMimeTypeFromExtension,honor)
            val document=Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType("*/*")
                .putExtra(Intent.EXTRA_MIME_TYPES,types)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            request=mode
            try {
                try { picker.launch(document) }
                catch(_:ActivityNotFoundException) {
                    picker.launch(Intent(document).setAction(Intent.ACTION_GET_CONTENT))
                }
            } catch(_:ActivityNotFoundException) {
                request=null
                Toast.makeText(context,R.string.err_incoming,Toast.LENGTH_LONG).show()
            } catch(_:SecurityException) {
                request=null
                Toast.makeText(context,R.string.err_access,Toast.LENGTH_LONG).show()
            }
        }
    }
}
