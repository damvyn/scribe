package com.damvyn.scribe.pages

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SharedTest {
    @Test
    fun imagesOnly() {
        val shared = splitShared(listOf("a" to "image/jpeg", "b" to "image/png"), "image/*")
        assertEquals(listOf("a", "b"), shared.images)
        assertEquals(0, shared.skipped)
    }

    @Test
    fun mixedSkipsOthers() {
        val shared = splitShared(listOf("a" to "image/jpeg", "b" to "application/pdf", "c" to "text/plain", "d" to "image/heic"), "*/*")
        assertEquals(listOf("a", "d"), shared.images)
        assertEquals(2, shared.skipped)
    }

    @Test
    fun nothingUsable() {
        val shared = splitShared(listOf("a" to "application/pdf"), "*/*")
        assertEquals(emptyList<String>(), shared.images)
        assertEquals(1, shared.skipped)
    }

    @Test
    fun unknownTypeFollowsTheShare() {
        assertEquals(listOf("a"), splitShared(listOf("a" to null), "image/jpeg").images)
        assertEquals(1, splitShared(listOf("a" to null), "*/*").skipped)
        assertEquals(1, splitShared(listOf("a" to null), null).skipped)
    }

    @Test
    fun duplicatesCountOnce() {
        val shared = splitShared(listOf("a" to "image/jpeg", "a" to "image/jpeg", "b" to "video/mp4", "b" to "video/mp4"), "*/*")
        assertEquals(listOf("a"), shared.images)
        assertEquals(1, shared.skipped)
    }

    @Test
    fun imageTypes() {
        assertTrue(isPageImageType("image/jpeg"))
        assertTrue(isPageImageType("IMAGE/PNG"))
        assertTrue(isPageImageType("image/webp; charset=binary"))
        assertFalse(isPageImageType("image/svg+xml"))
        assertFalse(isPageImageType("video/mp4"))
        assertFalse(isPageImageType(null))
        assertFalse(isPageImageType(""))
    }
}
