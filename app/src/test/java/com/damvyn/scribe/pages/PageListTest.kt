package com.damvyn.scribe.pages

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class PageListTest {

    @Test
    fun replaceKeepsPlaceAndAdjustButDropsCropAndRotation() {
        val adjust = com.damvyn.scribe.pdf.Adjust(brightness = 0.3f)
        val list = PageList().add(listOf("a", "b", "c"))
        val id = list.pages[1].id
        val edited = list.update(id) { it.copy(uri = "b-crop", corners = Quad.FULL, rotation = 90) }.adjust(id, adjust)
        val retaken = edited.replace(id, "new")
        val page = retaken.pages[1]
        assertEquals(listOf("a", "new", "c"), retaken.pages.map { it.uri })
        assertEquals(id, page.id)
        assertEquals("new", page.source)
        assertEquals(null, page.corners)
        assertEquals(0, page.rotation)
        assertEquals(adjust, page.adjust)
    }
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

    @Test
    fun updateChangesOnePageAndKeepsItsId() {
        val list = PageList.of(listOf("a", "b"))
        val b = list.pages[1]
        val q = Quad.FULL.withCorner(0, Pt(0.1f, 0.1f))
        val next = list.update(b.id) { it.copy(id = 999, uri = "b-crop", corners = q) }
        assertEquals(listOf("a", "b-crop"), next.uris())
        assertEquals(b.id, next.pages[1].id)
        assertEquals("b", next.pages[1].source)
        assertEquals(q, next.pages[1].corners)
    }

    @Test
    fun updateOfRemovedPageDoesNothing() {
        val list = PageList.of(listOf("a"))
        assertSame(list, list.update(42) { it.copy(uri = "x") })
    }

    @Test
    fun addSkipsPhotosAlreadyUsedAsSource() {
        val list = PageList.of(listOf("photo")).let { l -> l.update(l.pages[0].id) { it.copy(uri = "crop") } }
        assertSame(list, list.add(listOf("photo")))
        assertSame(list, list.add(listOf("crop")))
    }

    @Test
    fun encodeDecodeKeepsUrisSourcesAndCorners() {
        val q = Quad(Pt(0.1f, 0.2f), Pt(0.9f, 0.2f), Pt(0.9f, 0.8f), Pt(0.1f, 0.8f))
        val list = PageList.of(listOf("content://x/1", "content://x/2"))
            .let { l -> l.update(l.pages[0].id) { it.copy(uri = "content://x/crop1", corners = q) } }
        val back = PageList.decode(list.encode())
        assertEquals(list.pages.map { Triple(it.uri, it.source, it.corners) }, back.pages.map { Triple(it.uri, it.source, it.corners) })
        // New pages after decoding still get unique ids.
        val more = back.add(listOf("content://x/3"))
        assertEquals(3, more.pages.map { it.id }.toSet().size)
    }

    @Test
    fun rotateTurnsQuarterStepsAndWrapsAround() {
        val list = PageList.of(listOf("a", "b"))
        val id = list.pages[0].id
        var turned = list
        val seen = (1..4).map { turned = turned.rotate(id); turned.pages[0].rotation }
        assertEquals(listOf(90, 180, 270, 0), seen)
        assertEquals(0, turned.pages[1].rotation)
    }

    @Test
    fun encodeDecodeKeepsRotation() {
        val list = PageList.of(listOf("a", "b")).let { it.rotate(it.pages[1].id) }
        assertEquals(listOf(0, 90), PageList.decode(list.encode()).pages.map { it.rotation })
    }

    @Test
    fun decodeReadsListsSavedBeforeRotationExisted() {
        val back = PageList.decode(listOf(listOf("content://x/1", "content://x/1", "").joinToString("\n")))
        assertEquals(1, back.size)
        assertEquals(0, back.pages[0].rotation)
    }

    @Test
    fun decodeSkipsBrokenEntries() {
        assertEquals(0, PageList.decode(listOf("", "only-one-part")).size)
    }
}
