// Copyright 2026 YiJin (易劲)
// SPDX-License-Identifier: Apache-2.0
package com.layerview.local

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

class LocalShelfTest {
    @get:Rule val temp = TemporaryFolder()
    private val model = File("src/test/resources/twisted-vase.stl")
    private val item = identify(model, model.name)

    @Test fun resumeMatchesContentAndFileNameAcrossShelfLists() {
        val favorite=item.copy(recordedAt=1234L,modelOnly=true)
        assertTrue(favorite.matchesPreview(item))
        assertFalse(favorite.matchesPreview(item.copy(name="another.stl")))
        assertFalse(favorite.matchesPreview(item.copy(id="0".repeat(64))))
    }

    @Test fun retentionStartsOffAndDoesNotSaveTheSource() {
        val dir=temp.newFolder("shelf")
        val shelf=LocalShelf(dir)
        shelf.remember(model,item)
        assertTrue(dir.list()!!.isEmpty())
        assertFalse(LocalShelf(dir).state.retain)
    }

    @Test fun copiesAreIndependentOfTheOriginalAndSharedBetweenLists() {
        val dir=temp.newFolder()
        val file=temp.newFile("original.stl")
        model.copyTo(file,overwrite=true)
        val shelf=LocalShelf(dir)
        shelf.setRetention(true)
        shelf.remember(file,item)
        shelf.favorite(file,item) { it.write(42) }
        file.writeText("updated externally")
        val after=LocalShelf(dir)
        assertEquals(listOf(item),after.state.recent)
        assertEquals(listOf(item),after.state.favorites)
        assertEquals(item,identify(after.data(item.id),model.name))
        after.clearRecent()
        assertTrue(after.state.retain)
        assertTrue(after.data(item.id).exists())
        assertEquals(42,after.image(item.id).readBytes()[0].toInt())
        after.removeFavorite(item.id)
        assertFalse(after.data(item.id).exists())
        assertFalse(after.image(item.id).exists())
        assertEquals("updated externally",file.readText())
    }

    @Test fun duplicateContentProducesOneFavoriteAndOneThumbnail() {
        val shelf=LocalShelf(temp.newFolder())
        shelf.favorite(model,item) { it.write(1) }
        shelf.favorite(model,identify(model,"rename.stl")) { fail("unexpected duplicate") }
        assertEquals(listOf(item),shelf.state.favorites)
        shelf.setRetention(true)
        shelf.remember(model,item)
        shelf.removeFavorite(item.id)
        assertTrue(shelf.data(item.id).isFile)
        assertFalse(shelf.image(item.id).exists())
        shelf.setRetention(false)
        assertFalse(shelf.data(item.id).exists())
    }

    @Test fun replacingAStalePreviewDoesNotChangeTheFavoriteOrItsOriginal() {
        val shelf=LocalShelf(temp.newFolder())
        val saved=item.copy(recordedAt=1234)
        shelf.favorite(model,saved) { it.write(1) }
        shelf.refreshThumbnail(saved.id) { it.write(2) }
        assertEquals(listOf(saved),shelf.state.favorites)
        assertEquals(2,shelf.image(saved.id).readBytes().single().toInt())
        assertEquals(item,identify(shelf.data(saved.id),model.name))
        shelf.removeFavorite(saved.id)
        shelf.refreshThumbnail(saved.id) { fail("removed favorite") }
        assertFalse(shelf.image(saved.id).exists())
    }

    @Test fun newestFirstWithEvictionAndNoDuplicateSlots() {
        val dir=temp.newFolder()
        val shelf=LocalShelf(dir)
        shelf.setRetention(true)
        val files=(0..30).map { i ->
            val file=temp.newFile("$i.gcode")
            file.writeText("G1 X$i")
            val entry=identify(file,"same.gcode")
            shelf.remember(file,entry)
            entry
        }
        assertEquals(files.drop(1).reversed(),shelf.state.recent)
        assertFalse(shelf.data(files.first().id).exists())
        shelf.remember(shelf.data(files[5].id),files[5])
        assertEquals(files[5],LocalShelf(dir).state.recent.first())
        assertEquals(30,shelf.state.recent.size)
        shelf.removeRecent(files[5].id)
        assertFalse(shelf.data(files[5].id).exists())
        shelf.setRetention(false)
        assertEquals(ShelfIndex(),LocalShelf(dir).state)
        assertEquals(1,dir.list()!!.size)
    }

    @Test fun failedThumbnailLeavesNoOrphanOrBrokenIndex() {
        val dir=temp.newFolder()
        val shelf=LocalShelf(dir)
        assertThrows(IOException::class.java) {
            shelf.favorite(model,item) { it.write(1); throw IOException("interrupted") }
        }
        assertEquals(ShelfIndex(),LocalShelf(dir).state)
        assertTrue(dir.list()!!.isEmpty())
    }

    @Test fun pathsCannotEscapeTheShelfAndUnknownFilesArePreserved() {
        val dir=temp.newFolder()
        val other=File(dir,"other.bin").apply { writeText("keep") }
        val shelf=LocalShelf(dir)
        assertThrows(IllegalArgumentException::class.java) { shelf.data("../source") }
        val odd=item.copy(name="../模型.stl")
        shelf.favorite(model,odd) { it.write(1) }
        assertEquals(odd,LocalShelf(dir).state.favorites.single())
        shelf.removeFavorite(odd.id)
        assertEquals("keep",other.readText())
    }

    @Test fun saveBothListsAtomicallyAndDisableHistory() {
        val dir=temp.newFolder()
        val shelf=LocalShelf(dir)
        shelf.setRetention(true)
        assertThrows(IOException::class.java) {
            shelf.favorite(model,item,true) { throw IOException("failed image") }
        }
        assertEquals(ShelfIndex(retain=true),LocalShelf(dir).state)
        shelf.favorite(model,item,true) { it.write(1) }
        assertEquals(ShelfIndex(true,listOf(item),listOf(item)),LocalShelf(dir).state)
        shelf.setRetention(false)
        assertEquals(ShelfIndex(favorites=listOf(item)),LocalShelf(dir).state)
        assertTrue(shelf.data(item.id).isFile)
    }

    @Test fun failedIndexWriteDiscardsUnreferencedData() {
        val dir=temp.newFolder()
        val shelf=LocalShelf(dir)
        shelf.setRetention(true)
        assertThrows(IOException::class.java) { shelf.remember(model,item.copy(name="x".repeat(70000))) }
        assertFalse(shelf.data(item.id).exists())
        assertEquals(ShelfIndex(retain=true),LocalShelf(dir).state)
    }

    @Test fun oldIndexCanBeReadAndExtendedWithoutInventingDates() {
        val dir=temp.newFolder()
        val shelf=LocalShelf(dir)
        model.copyTo(shelf.data(item.id))
        java.io.DataOutputStream(File(dir,"index-v1").outputStream()).use { out ->
            out.writeBoolean(true)
            repeat(2) {
                out.writeInt(1)
                out.writeUTF(item.id)
                out.writeUTF(item.name)
                out.writeLong(item.size)
            }
        }
        val restored=LocalShelf(dir)
        assertEquals(item,restored.state.recent.single())
        assertEquals(0L,restored.state.favorites.single().recordedAt)
        val updated=item.copy(recordedAt=1234,modelOnly=true)
        restored.remember(model,updated)
        val after=LocalShelf(dir)
        assertEquals(updated,after.state.recent.single())
        assertEquals(item,after.state.favorites.single())
        assertTrue(after.data(item.id).isFile)
    }

    @Test fun reopeningAndSavingAgainKeepTheOriginalFavoriteDate() {
        val dir=temp.newFolder()
        val shelf=LocalShelf(dir)
        val saved=item.copy(recordedAt=1000,modelOnly=true)
        shelf.setRetention(true)
        shelf.favorite(model,saved,true) { it.write(1) }
        shelf.remember(model,saved.copy(recordedAt=2000))
        shelf.favorite(model,saved.copy(recordedAt=3000)) { fail("duplicate favorite") }
        val restored=LocalShelf(dir)
        assertEquals(2000L,restored.state.recent.single().recordedAt)
        assertEquals(saved,restored.state.favorites.single())
        restored.clearRecent()
        assertEquals(saved,LocalShelf(dir).state.favorites.single())
    }

    @Test fun comparisonChoicesUseParsedTypeAndKeepTheNewestName() {
        val sliced=item.copy(name="part.3mf",modelOnly=false)
        val unknown=item.copy(name="unknown.3mf")
        val file=item.copy(name="paths.GCO",modelOnly=false)
        val choices=listOf(sliced,item.copy(name="PART.3MF"),item,
            item.copy(name="object.3mf",modelOnly=true),file,unknown)
        assertFalse(sliced.model)
        assertEquals(listOf(sliced,file,unknown),sliceChoices(choices) { it })
    }

    @Test fun thumbnailUsesRealGeometryAndDoesNotConsumeGlb() {
        for(file in listOf(model, File("src/test/resources/colored-instances.3mf"))) {
            val mesh=readDocument(file,file.name).preview as Mesh
            val pixels=mesh.thumbnailPixels()
            assertEquals(0,mesh.glb.position())
            assertEquals(THUMB_WIDTH*THUMB_HEIGHT,pixels.size)
            assertTrue(pixels.count { it!=0 } in 1000 until pixels.size)
            assertTrue(pixels.distinct().size>2)
        }
    }
}
