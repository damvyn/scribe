package com.pdfmaker.app.pages

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class PageListTest {
    private fun PageList.uris() = pages.map { it.uri }

    @Test
    fun addKeepsOrderAndGivesUniqueIds() {
        val list = PageList.of(listOf("a", "b")).add(listOf("c"))
        assertEquals(listOf("a", "b", "c"), list.uris())
        assertEquals(3, list.pages.map { it.id }.toSet().size)
    }

    @Test
    fun addSkipsDuplicates() {
        val list = PageList.of(listOf("a", "b", "a")).add(listOf("b", "c"))
        assertEquals(listOf("a", "b", "c"), list.uris())
    }

    @Test
    fun addingNothingNewReturnsSameList() {
        val list = PageList.of(listOf("a"))
        assertSame(list, list.add(listOf("a")))
        assertSame(list, list.add(emptyList()))
    }

    @Test
    fun removeById() {
        val list = PageList.of(listOf("a", "b", "c"))
        val b = list.pages[1]
        assertEquals(listOf("a", "c"), list.remove(b.id).uris())
        assertSame(list, list.remove(999))
    }

    @Test
    fun restorePutsPageBackWhereItWas() {
        val list = PageList.of(listOf("a", "b", "c"))
        val b = list.pages[1]
        val restored = list.remove(b.id).restore(b, 1)
        assertEquals(listOf("a", "b", "c"), restored.uris())
        assertEquals(b, restored.pages[1])
    }

    @Test
    fun restoreClampsIndexAndIgnoresPagesAlreadyThere() {
        val list = PageList.of(listOf("a", "b"))
        val a = list.pages[0]
        assertEquals(listOf("b", "a"), list.remove(a.id).restore(a, 10).uris())
        assertSame(list, list.restore(a, 0))
    }

    @Test
    fun idsStayUniqueAfterRestoreThenAdd() {
        val list = PageList.of(listOf("a", "b"))
        val b = list.pages[1]
        val next = list.remove(b.id).restore(b, 1).add(listOf("c"))
        assertEquals(3, next.pages.map { it.id }.toSet().size)
    }

    @Test
    fun moveForwardAndBackward() {
        val list = PageList.of(listOf("a", "b", "c", "d"))
        assertEquals(listOf("b", "c", "a", "d"), list.move(0, 2).uris())
        assertEquals(listOf("d", "a", "b", "c"), list.move(3, 0).uris())
    }

    @Test
    fun moveOutOfRangeDoesNothing() {
        val list = PageList.of(listOf("a", "b"))
        assertSame(list, list.move(0, 5))
        assertSame(list, list.move(-1, 0))
        assertSame(list, list.move(1, 1))
    }

    @Test
    fun newListIsEmpty() {
        assertTrue(PageList().isEmpty())
        assertEquals(0, PageList().size)
    }
}
