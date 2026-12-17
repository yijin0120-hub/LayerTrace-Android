// Copyright 2026 YiJin (易劲)
// SPDX-License-Identifier: Apache-2.0
package com.layerview.local

import java.io.*
import java.util.zip.ZipFile
import java.util.zip.CRC32

import androidx.annotation.StringRes

// Resolve on screen so an error survives a language change without stale text.
class PreviewException(@param:StringRes @get:StringRes val reason: Int) : IllegalArgumentException()

internal fun fail(@StringRes reason: Int): Nothing = throw PreviewException(reason)
internal fun validate(valid: Boolean, @StringRes reason: Int) {
    if (!valid) fail(reason)
}

const val MAX_FILE = 32 * 1024 * 1024
const val MAX_CODE = MAX_FILE
internal const val MAX_MODEL_XML = 100 * 1024 * 1024
internal const val MAX_MODELS = 100
internal const val MAX_FACES = 1_250_000
internal const val MAX_LAYERS = 6_000

fun InputStream.copyBounded(out: OutputStream, max: Int, @StringRes error: Int = R.string.err_file) {
    val buf = ByteArray(65536)
    var total = 0
    while (true) {
        val n = read(buf)
        if (n < 0) return
        total += n
        validate(total <= max, error)
        out.write(buf,0,n)
    }
}

data class Document(val name: String, val preview: Preview,
                    val plates: List<String> = emptyList(), val selected: Int = 0, val builtIn: Boolean = false,
                    val project:PrintSettings?=null, val sampleBytes:Int?=null)

// Progress counts uncompressed G-code bytes. EOF starts a separate timeline-building phase.
private fun readSlice(source:InputStream,size:Int,progress:((Int)->Unit)?,settings:ArchiveSettings=ArchiveSettings()):Trace {
    if(progress==null || size<512*1024) return readTrace(source,settings)
    val measured=object:FilterInputStream(source) {
        private var bytes=0L
        private var last=-1
        override fun read(buffer:ByteArray,offset:Int,length:Int):Int {
            val n=super.read(buffer,offset,length)
            if(n>0) bytes+=n
            val percent=if(n<0) 100 else (bytes*100/size).toInt().coerceAtMost(99)
            if(percent>last) {
                progress(percent)
                last=percent
            }
            return n
        }
    }
    return readTrace(measured,settings)
}

fun readDocument(file: File, name: String, selected: Int = 0, sliceOnly: Boolean = false,
                 progress:((Int)->Unit)?=null): Document {
    validate(file.length() in 1..MAX_FILE.toLong(), R.string.err_file)
    return when (name.substringAfterLast('.').lowercase()) {
        "gcode","gco" -> {
            validate(file.length() <= MAX_CODE, R.string.err_code)
            Document(name, file.inputStream().use { readSlice(it,file.length().toInt(),progress) })
        }
        "stl" -> if(sliceOnly) fail(R.string.compare_format) else Document(name, readStl(file))
        "3mf" -> ZipFile(file).use { zip ->
            validate(zip.size() <= 4096, R.string.err_entries)
            val entries = zip.entries().asSequence().toList()
            validate(entries.distinctBy { it.name }.size == entries.size, R.string.err_duplicate)
            val plates = entries.map { it.name }.filter { it.endsWith(".gcode",true) || it.endsWith(".gco",true) }
                .sortedBy { it.substringAfterLast('_').substringBefore('.').toIntOrNull() ?: Int.MAX_VALUE }
            if (plates.isNotEmpty()) {
                validate(selected in plates.indices,R.string.err_changed)
                val bytes = zip.checked(plates[selected], MAX_CODE)
                val settings=zip.readSettings(plates[selected])
                Document(name,readSlice(bytes.inputStream(),bytes.size,progress,settings),plates,selected)
            } else if(sliceOnly) fail(R.string.compare_format) else {
                val project=zip.readSettings(null).resolve(emptyMap())
                Document(name,readAssembly(zip,project.previewPlate),project=project.takeIf { it.values.isNotEmpty() || it.conflict })
            }
        }
        else -> fail(R.string.err_format)
    }
}

fun ZipFile.checked(name: String, limit: Int): ByteArray {
    val entry = getEntry(name) ?: fail(R.string.err_missing)
    validate(entry.size in 1..limit.toLong(), R.string.err_size)
    val out = ByteArrayOutputStream(entry.size.toInt())
    getInputStream(entry).use { it.copyBounded(out,entry.size.toInt(),R.string.err_size) }
    val bytes = out.toByteArray()
    validate(bytes.size.toLong() == entry.size && CRC32().apply { update(bytes) }.value == entry.crc, R.string.err_corrupt)
    return bytes
}
