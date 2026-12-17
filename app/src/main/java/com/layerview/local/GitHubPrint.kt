// Copyright 2026 YiJin (易劲)
// SPDX-License-Identifier: Apache-2.0
package com.layerview.local

import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.URI
import java.net.SocketTimeoutException
import java.security.MessageDigest
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asExecutor

/** Accept a public file path only. Never forward a query, credentials or a redirect. */
internal class GitHubPrint private constructor(val path:String) {
    val name=path.substringAfterLast('/')
    val project=path.split('/').take(2).joinToString("/")
    val endpoint=URI("https","raw.githubusercontent.com","/$path",null).toASCIIString()
    val source=URI("https","github.com","/$project/blob/"+path.removePrefix("$project/"),null).toASCIIString()

    companion object {
        fun parse(text:String):GitHubPrint? {
            if(text.length !in 1..2048) return null
            val uri=runCatching { URI(text.trim()) }.getOrNull() ?: return null
            if(!uri.scheme.equals("https",true) || uri.rawFragment!=null ||
                uri.rawQuery !in listOf(null,"raw=true","raw=1")) return null
            val raw=uri.rawPath ?: return null
            if(raw.contains("%2f",true)) return null
            val parts=uri.path.removePrefix("/").split('/').toMutableList()
            when(uri.rawAuthority?.lowercase()) {
                "github.com" -> if(parts.size<5 || parts.removeAt(2) !in listOf("blob","raw")) return null
                "raw.githubusercontent.com" -> if(parts.size<4) return null
                else -> return null
            }
            if(parts.any { it.isBlank() || it=="." || it==".." || '\\' in it ||
                    it.any { c -> c.isISOControl() || c in '\u202a'..'\u202e' || c in '\u2066'..'\u2069' } }) return null
            if(parts.take(2).any { !it.matches(Regex("[a-zA-Z0-9_.-]+")) }) return null
            val name=parts.last()
            if(name.length>255 || !Import.Any.accepts(name) || name.substringBeforeLast('.').isBlank()) return null
            return GitHubPrint(parts.joinToString("/"))
        }
    }
}

internal fun copyDownload(input:InputStream,output:OutputStream,length:Long,limit:Int,progress:SliceReadProgress):SavedFile {
    val tooLarge=if(Import.Code.accepts(progress.name)) R.string.err_code else R.string.err_file
    validate(length<=limit,tooLarge)
    validate(length!=0L,R.string.web_incomplete)
    progress.unknownSize=length<0
    val digest=MessageDigest.getInstance("SHA-256")
    val buffer=ByteArray(65536)
    var count=0L
    while(true) {
        progress.checkActive()
        val n=input.read(buffer)
        progress.checkActive()
        if(n<0) break
        count+=n
        validate(count<=limit,tooLarge)
        validate(length<0 || count<=length,R.string.web_incomplete)
        try { output.write(buffer,0,n) } catch(_:IOException) { fail(R.string.err_storage) }
        digest.update(buffer,0,n)
        if(length>0) progress.update((100*count/length).toInt().coerceAtMost(99))
    }
    validate(count>0 && (length<0 || length==count),R.string.web_incomplete)
    progress.checkActive()
    return SavedFile(digest.finishId(),progress.name,count)
}

internal fun GitHubPrint.fetch(file:File,progress:SliceReadProgress,featured:FeaturedModel?,useApi:Boolean):SavedFile {
    val limit=if(Import.Code.accepts(name)) MAX_CODE else MAX_FILE
    // Only the pinned catalog has Git blob IDs. User input never constructs an API path.
    val api=featured?.api?.takeIf { useApi }
    val connection=URI(api ?: endpoint).toURL().openConnection() as HttpsURLConnection
    progress.attachRequest {
        // Disconnecting a blocked read may itself block on some Android versions.
        Dispatchers.IO.asExecutor().execute { runCatching { connection.disconnect() } }
    }
    try {
        connection.apply {
            instanceFollowRedirects=false
            useCaches=false
            connectTimeout=15000
            readTimeout=25000
            setRequestProperty("Accept-Encoding","identity")
            setRequestProperty("User-Agent","LayerTrace-Android")
            if(api!=null) setRequestProperty("Accept","application/vnd.github.raw+json")
        }
        progress.checkActive()
        val status=connection.responseCode
        progress.checkActive()
        validate(status==200,if(status==404 && featured==null) R.string.web_missing else R.string.web_failed)
        val length=connection.contentLengthLong
        validate(featured==null || length<0 || featured.bytes==length,R.string.web_incomplete)
        val expected=featured?.bytes ?: length
        val item=connection.inputStream.use { input ->
            progress.checkActive()
            val stream=try { file.outputStream() } catch(_:IOException) { fail(R.string.err_storage) }
            stream.use { output -> copyDownload(input,output,expected,limit,progress) }
        }
        validate(file.length()==item.size,R.string.err_storage)
        validate(featured==null || (featured.bytes==item.size && featured.hash==item.id),R.string.web_incomplete)
        progress.update(100)
        return item
    } catch(e:IOException) {
        progress.checkActive()
        fail(if(e is SocketTimeoutException) R.string.web_timeout else R.string.web_failed)
    } finally {
        if(progress.detachRequest()) connection.disconnect()
    }
}
