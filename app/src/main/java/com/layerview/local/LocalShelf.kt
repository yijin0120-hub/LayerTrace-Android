// Copyright 2026 YiJin (易劲)
// SPDX-License-Identifier: Apache-2.0
package com.layerview.local

import java.io.*
import java.nio.file.Files
import java.nio.file.StandardCopyOption.*
import java.security.MessageDigest

internal const val RECENT_LIMIT = 30

// Each list owns its timestamp. The shared content hash identifies only the bytes.
internal data class SavedFile(val id:String, val name:String, val size:Long,
                              val recordedAt:Long=0, val modelOnly:Boolean?=null) {
    // Favorite and recent timestamps are independent. A renamed document still
    // needs its own title and may have a different format selected by extension.
    fun matchesPreview(other:SavedFile) = id==other.id && name==other.name
    val model get() = modelOnly ?: (name.endsWith(".stl",true) ||
        (name.endsWith(".3mf",true) && !name.endsWith(".gcode.3mf",true)))
    val format get() = when {
        name.endsWith(".stl",true) -> "STL"
        name.endsWith(".3mf",true) -> "3MF"
        else -> "G-code"
    }
}

// Old 3MF entries have no parse result. Keep them eligible until checked.
internal fun <T> sliceChoices(items:List<T>,file:(T)->SavedFile):List<T> =
    items.filter { file(it).modelOnly!=true && isSliceName(file(it).name) }
        .distinctBy { file(it).name.lowercase() }

private const val EVENT_FIELDS=1
internal data class ShelfIndex(
    val retain: Boolean = false,
    val recent: List<SavedFile> = emptyList(),
    val favorites: List<SavedFile> = emptyList()
)

/** Only this directory holds managed copies. Display names are never used as paths. */
internal class LocalShelf(private val root: File) {
    private val index = File(root, "index-v1")
    private val validId = Regex("[a-f0-9]{64}")
    private val managed = Regex("[a-f0-9]{64}\\.(data|png)|stage-.*\\.tmp")
    var state = ShelfIndex()
        private set

    init {
        if (!root.isDirectory && !root.mkdirs()) throw IOException("Cannot create shelf")
        if (index.exists()) {
            state = DataInputStream(index.inputStream().buffered()).use { input ->
                fun entries(): List<SavedFile> = List(input.readInt().also {
                    require(it >= 0 && it <= index.length() / 74)
                }) {
                    SavedFile(input.readUTF().also { require(validId.matches(it)) },
                        input.readUTF(),input.readLong())
                }
                val base=ShelfIndex(input.readBoolean(),entries(),entries())
                // An optional trailer keeps the original v1 lists readable in older builds.
                val version=input.read()
                if(version!=EVENT_FIELDS) return@use base
                fun restore(list:List<SavedFile>)=list.map { item ->
                    item.copy(recordedAt=input.readLong(),modelOnly=when(input.readByte().toInt()) {
                        1 -> true
                        0 -> false
                        else -> null
                    })
                }
                ShelfIndex(base.retain,restore(base.recent),restore(base.favorites))
            }
        }
        prune()
    }

    fun data(id: String): File {
        require(validId.matches(id))
        return File(root,"$id.data")
    }

    fun image(id: String): File {
        require(validId.matches(id))
        return File(root,"$id.png")
    }

    private fun write(target: File, output: (OutputStream)->Unit) {
        val tmp = File.createTempFile("stage-", ".tmp", root)
        try {
            FileOutputStream(tmp).use { file ->
                val out = file.buffered()
                output(out)
                out.flush()
                file.fd.sync()
            }
            Files.move(tmp.toPath(),target.toPath(),ATOMIC_MOVE,REPLACE_EXISTING)
        } finally { tmp.delete() }
    }

    private fun commit(next: ShelfIndex) {
        write(index) { stream ->
            val out = DataOutputStream(stream)
            out.writeBoolean(next.retain)
            for (list in listOf(next.recent,next.favorites)) {
                out.writeInt(list.size)
                for (item in list) {
                    out.writeUTF(item.id)
                    out.writeUTF(item.name)
                    out.writeLong(item.size)
                }
            }
            out.writeByte(EVENT_FIELDS)
            for(list in listOf(next.recent,next.favorites)) for(item in list) {
                out.writeLong(item.recordedAt)
                out.writeByte(when(item.modelOnly) { true -> 1; false -> 0; null -> -1 })
            }
        }
        state = next
        prune()
    }

    // Shared blobs live until both lists have released them. Never scan external storage.
    private fun prune() {
        val keep = state.recent.mapTo(mutableSetOf()) { data(it.id).name }
        for (it in state.favorites) {
            keep += data(it.id).name
            keep += image(it.id).name
        }
        val files = root.listFiles() ?: throw IOException("Cannot read shelf")
        for (file in files) {
            if (file.isFile && file.name !in keep && managed.matches(file.name)) {
                Files.deleteIfExists(file.toPath())
            }
        }
    }

    fun setRetention(enabled: Boolean) =
        commit(state.copy(retain=enabled, recent=if(enabled) state.recent else emptyList()))

    fun clearRecent() = commit(state.copy(recent=emptyList()))
    fun removeRecent(id: String) = commit(state.copy(recent=state.recent.filterNot { it.id==id }))
    fun removeFavorite(id: String) = commit(state.copy(favorites=state.favorites.filterNot { it.id==id }))

    fun remember(file: File, item: SavedFile) = save(file,item,true,null)

    fun favorite(file: File, item: SavedFile, addRecent: Boolean = false, thumbnail: (OutputStream)->Unit) =
        save(file,item,addRecent,thumbnail)

    // Repair old previews only after a successful open, without changing the
    // saved file, list order or timestamp. Never reparse a shelf on startup.
    fun refreshThumbnail(id:String, thumbnail:(OutputStream)->Unit) {
        if(state.favorites.any { it.id==id }) write(image(id),thumbnail)
    }

    private fun save(file: File, item: SavedFile, addRecent: Boolean, thumbnail: ((OutputStream)->Unit)?) {
        val record = addRecent && state.retain
        if (!record && thumbnail==null) return
        val newStar = thumbnail!=null && state.favorites.none { it.id==item.id }
        val next = state.copy(
            recent = if (record) (listOf(item)+state.recent.filterNot { it.id==item.id }).take(RECENT_LIMIT) else state.recent,
            favorites = if (newStar) listOf(item)+state.favorites else state.favorites
        )
        try {
            store(file,item)
            if (thumbnail!=null && (newStar || !image(item.id).isFile)) write(image(item.id),thumbnail)
            if (state!=next) commit(next)
        } catch (e: Exception) {
            // Roll back unreferenced blobs if writing the index or a thumbnail failed.
            prune()
            throw e
        }
    }

    private fun store(file: File, item: SavedFile) {
        val target = data(item.id)
        if (target.isFile && target.length()==item.size) return
        if (file.length()!=item.size || item.size !in 1..MAX_FILE.toLong()) throw IOException("Missing data")
        write(target) { output -> file.inputStream().use { it.copyBounded(output,MAX_FILE) } }
    }
}

internal fun MessageDigest.finishId()=digest().joinToString("") { (it.toInt() and 255).toString(16).padStart(2,'0') }

internal fun identify(file: File, name: String): SavedFile {
    val hash = MessageDigest.getInstance("SHA-256")
    file.inputStream().use { input ->
        val bytes = ByteArray(65536)
        while(true) {
            val n = input.read(bytes)
            if(n<0) break
            hash.update(bytes,0,n)
        }
    }
    return SavedFile(hash.finishId(),name,file.length())
}
