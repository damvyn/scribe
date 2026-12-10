package com.damvyn.scribe.pages

/** Where to go when the user leaves the built-in camera. */
enum class CameraExit { Editor, Home }

fun cameraExit(pageCount: Int): CameraExit = if (pageCount > 0) CameraExit.Editor else CameraExit.Home

/**
 * Maps the phone's physical orientation (degrees from OrientationEventListener, or -1 when
 * flat/unknown) to a display rotation (same values as android.view.Surface.ROTATION_*),
 * so photos taken with the phone held sideways come out the right way up.
 * Returns null when the orientation is unknown (keep the previous rotation).
 */
fun rotationForOrientation(degrees: Int): Int? = when {
    degrees < 0 -> null
    degrees % 360 >= 315 || degrees % 360 < 45 -> 0  // ROTATION_0: upright
    degrees % 360 < 135 -> 3                         // ROTATION_270: top of phone to the right
    degrees % 360 < 225 -> 2                         // ROTATION_180: upside down
    else -> 1                                        // ROTATION_90: top of phone to the left
}

/**
 * Where a photo the app stored itself lives, relative to the app's files folder
 * ("drafts/<draft id>/<name>"), from its content URI ("content://<authority>/drafts/<id>/<name>");
 * null for any other URI (e.g. a gallery photo) or anything that could point outside a draft.
 */
fun ownedPagePath(uri: String, authority: String): String? {
    val prefix = "content://$authority/drafts/"
    if (!uri.startsWith(prefix)) return null
    val parts = uri.removePrefix(prefix).split('/')
    if (parts.size != 2 || !Draft.isValidId(parts[0])) return null
    val name = parts[1]
    if (name.isEmpty() || name == "." || name == ".." || '\\' in name) return null
    return "drafts/${parts[0]}/$name"
}

/**
 * Whether Android has stopped showing the camera permission prompt, so only Settings can turn
 * it on. Android doesn't say so directly:
 * - After the user taps "Don't allow" once, [showRationale] becomes true; once it is false again
 *   after that, the prompt is blocked ([sawRationale]).
 * - Dismissing the prompt (Back, tapping outside) is a denial with no rationale, but the prompt
 *   can still be shown, so one such denial isn't enough; two in a row mean it is blocked
 *   (also covers "blocked in an earlier session", where the prompt returns at once).
 */
fun cameraPermissionBlocked(showRationale: Boolean, sawRationale: Boolean, silentDenials: Int): Boolean =
    !showRationale && (sawRationale || silentDenials >= 2)
