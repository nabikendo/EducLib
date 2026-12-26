package com.example.tools

import com.example.data.BackupFormat
import com.example.data.BackupMerge
import com.example.data.BackupSnapshot
import com.example.data.BookEntity
import com.example.data.summaryLines
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InventoryMergeTest {
    private fun state(vararg counts: Pair<String, Int>, at: Long = 5, finishedAt: Long? = null, here: String? = null, elsewhere: Set<String> = emptySet()) =
        InventoryState(null, at, finishedAt, here, counts.associate { (k, n) -> k to BookCount(n, 3) }, elsewhere)
    private fun book(id: Int, uid: String, title: String = "Livro $uid") = BookEntity(
        id = id, title = title, author = "Autor", genre = "", year = 2000, location = "", photoPath = null, totalQuantity = 3, availableQuantity = 3, uid = uid, updatedAt = 10
    )
    private fun library(books: List<BookEntity>, inventory: InventoryState?) =
        BackupSnapshot(books, emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), inventory)

    @Test fun withoutKnowingWhatTheyHad_nothingCountedIsLost() {
        assertEquals(JoinedInventory(state("a" to 1), InventoryChange.UPDATED), InventoryMerge.join(null, state("a" to 1)))
        assertEquals(JoinedInventory(state("a" to 1), InventoryChange.NONE), InventoryMerge.join(state("a" to 1), null))
        val both = InventoryMerge.join(state("a" to 1, "b" to 2, here = "n1"), state("b" to 1, "c" to 3, elsewhere = setOf("c"), here = "n2"))
        assertEquals(state("a" to 1, "b" to 2, "c" to 3, here = "n1", elsewhere = setOf("c")), both.state)
        // O lugar da pessoa não conta como diferença.
        assertEquals(InventoryChange.NONE, InventoryMerge.join(state("a" to 1, here = "n1"), state("a" to 1, here = "n2")).change)
    }

    @Test fun aLateResultFindsWhatTheFinishedOneWasMissing() {
        val done = state("a" to 1, "b" to 0, finishedAt = 9)
        val joined = InventoryMerge.join(state("a" to 1, "b" to 1, here = "n1"), done).state!!
        assertEquals(state("a" to 1, "b" to 1, finishedAt = 9), joined)
    }

    @Test fun differentInventories_olderFinishedOneGivesWay_othersStayApart() {
        val lastYear = state("a" to 1, at = 1, finishedAt = 4)
        assertEquals(state(at = 5), InventoryMerge.join(lastYear, state(at = 5)).state)
        assertEquals(state(at = 5), InventoryMerge.join(state(at = 5), lastYear).state)
        assertEquals(state(at = 3, finishedAt = 8), InventoryMerge.join(state(at = 2, finishedAt = 7), state(at = 3, finishedAt = 8)).state)
        val mine = state("a" to 1, at = 5, here = "n1")
        assertEquals(JoinedInventory(mine, InventoryChange.DIFFERENT), InventoryMerge.join(mine, state("b" to 1, at = 6)))
        // Concluído depois de o outro começar: os dois podem ser deste ano, ninguém decide sozinho.
        assertEquals(InventoryChange.DIFFERENT, InventoryMerge.join(state(at = 5), state(at = 1, finishedAt = 9)).change)
    }

    @Test fun anEditOnScreenKeepsWhatASyncBroughtMeanwhile() {
        val shown = state("a" to 1, "b" to 1, here = "n1")
        assertEquals(state("a" to 2, here = "n1"), InventoryMerge.edit(shown, state("a" to 2, here = "n1"), shown))
        assertEquals(state("a" to 2, "c" to 3, here = "n1"), InventoryMerge.edit(shown, state("a" to 2, here = "n1"), state("a" to 1, "b" to 1, "c" to 3, here = "n1")))
        assertNull(InventoryMerge.edit(shown, null, state("a" to 1, "b" to 1, "c" to 3)))
        assertEquals(state(at = 9), InventoryMerge.edit(null, state(at = 9), state("a" to 1)))
    }

    @Test fun textFromOutside_onlyBringsKeysTheAppWrites() {
        val good = state("u1" to 1, "#7" to 2).copy(shelf = "n1", elsewhere = setOf("#12"))
        assertEquals(good, InventoryState.decode(good.encode()))
        listOf("1|n\"1|5||||", "1||5||;b||", "1||5|||a\"b:1:1|", "1||5||||x;y", "1||5|||#a:1:1|").forEach { assertNull(it, InventoryState.decode(it)) }
    }

    @Test fun theCopyTakesTheInventory_andOldOrDamagedCopiesStillOpen() {
        val data = library(listOf(book(1, "a")), state("a" to 2, here = "n1"))
        val json = BackupFormat.toJson(data, 1)
        assertEquals(state("a" to 2), BackupFormat.fromJson(json)!!.inventoryState())
        for (text in listOf(json.replace(Regex(",\"inventory\":\"[^\"]*\""), ""), json.replace(Regex("\"inventory\":\"[^\"]*\""), "\"inventory\":\"lixo\""))) {
            val copy = BackupFormat.fromJson(text)!!
            assertNull(BackupFormat.validate(copy))
            assertNull(copy.inventoryState())
            assertEquals(1, copy.books!!.size)
        }
    }

    @Test fun joiningACopy_bringsTheCountsToTheBooksHere() {
        val copy = BackupFormat.fromJson(BackupFormat.toJson(library(listOf(book(8, "aa", "Iracema"), book(9, "bb", "Senhora")), state("aa" to 1, "bb" to 2)), 1))!!
        // Aqui os livros têm outros números, e o Iracema, outro identificador; a junção escolhe o menor dos dois.
        val here = library(listOf(book(1, "zz", "Iracema"), book(2, "bb", "Senhora")), state("zz" to 3))
        val joined = BackupMerge.merge(here, copy, preferIncoming = false, now = 99)
        assertEquals("aa", joined.snapshot.books.first { it.id == 1 }.uid)
        assertEquals(mapOf("aa" to 3, "bb" to 2), joined.snapshot.inventory!!.counts.mapValues { it.value.found })
        assertTrue(joined.report.summaryLines().any { it.startsWith("Inventário:") })
        // Só o inventário é novo: ainda há o que juntar.
        val same = BackupMerge.merge(joined.snapshot.copy(inventory = null), copy, preferIncoming = false, now = 99)
        assertFalse(same.report.changesNothing)
        assertTrue(BackupMerge.merge(joined.snapshot, copy, preferIncoming = false, now = 99).report.changesNothing)
        val apart = BackupMerge.merge(joined.snapshot.copy(inventory = state(at = 7)), copy, preferIncoming = false, now = 99)
        assertTrue(apart.report.changesNothing)
        assertTrue(apart.report.summaryLines().last().contains("há outro em andamento"))
        assertEquals(7L, apart.snapshot.inventory!!.startedAt)
    }
}
