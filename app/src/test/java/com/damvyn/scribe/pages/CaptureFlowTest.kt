package com.damvyn.scribe.pages

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CaptureFlowTest {
    @Test
    fun leavingCameraWithPagesShowsPages() {
        assertEquals(CameraExit.Editor, cameraExit(pageCount = 2))
    }

    @Test
    fun leavingCameraWithNoPagesGoesHome() {
        assertEquals(CameraExit.Home, cameraExit(pageCount = 0))
    }

    @Test
    fun orientationToRotation() {
        assertEquals(0, rotationForOrientation(0))
        assertEquals(0, rotationForOrientation(20))
        assertEquals(0, rotationForOrientation(340))
        assertEquals(3, rotationForOrientation(90))
        assertEquals(2, rotationForOrientation(180))
        assertEquals(1, rotationForOrientation(270))
    }

    @Test
    fun orientationBoundaries() {
        assertEquals(0, rotationForOrientation(44))
        assertEquals(3, rotationForOrientation(45))
        assertEquals(3, rotationForOrientation(134))
        assertEquals(2, rotationForOrientation(135))
        assertEquals(1, rotationForOrientation(225))
        assertEquals(0, rotationForOrientation(315))
        assertEquals(0, rotationForOrientation(360))
    }

    @Test
    fun unknownOrientationKeepsPrevious() {
        assertNull(rotationForOrientation(-1))
    }

    private val auth = "com.damvyn.scribe.files"

    @Test
    fun ownedPathFromOwnUri() {
        assertEquals("drafts/d1_x/photo_1.jpg", ownedPagePath("content://$auth/drafts/d1_x/photo_1.jpg", auth))
    }

    @Test
    fun otherUrisAreNotOwned() {
        assertNull(ownedPagePath("content://media/picker/0/com.android.providers.media.photopicker/media/42", auth))
        assertNull(ownedPagePath("content://$auth/other/photo.jpg", auth))
        assertNull(ownedPagePath("content://$auth/pages/photo.jpg", auth))
        assertNull(ownedPagePath("content://$auth/drafts/", auth))
        assertNull(ownedPagePath("content://$auth/drafts/d1/", auth))
        assertNull(ownedPagePath("content://$auth/drafts/d1/../secret", auth))
        assertNull(ownedPagePath("content://$auth/drafts/../photo.jpg", auth))
        assertNull(ownedPagePath("content://$auth/drafts/d1/..", auth))
        assertNull(ownedPagePath("content://$auth/drafts/d.1/photo.jpg", auth))
    }

    @Test
    fun oneDismissedPromptCanBeShownAgain() {
        assertFalse(cameraPermissionBlocked(showRationale = false, sawRationale = false, silentDenials = 1))
    }

    @Test
    fun deniedOnceOffersToAskAgain() {
        // After "Don't allow" the rationale flag is on: the prompt still works.
        assertFalse(cameraPermissionBlocked(showRationale = true, sawRationale = true, silentDenials = 0))
    }

    @Test
    fun deniedTwiceIsBlocked() {
        assertTrue(cameraPermissionBlocked(showRationale = false, sawRationale = true, silentDenials = 0))
    }

    @Test
    fun twoSilentDenialsAreBlocked() {
        // e.g. blocked in an earlier session: the prompt returns at once without a rationale.
        assertTrue(cameraPermissionBlocked(showRationale = false, sawRationale = false, silentDenials = 2))
    }
}
