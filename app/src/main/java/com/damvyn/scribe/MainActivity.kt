package com.damvyn.scribe

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.core.content.IntentCompat
import com.damvyn.scribe.pages.splitShared
import com.damvyn.scribe.ui.AppViewModel
import com.damvyn.scribe.ui.ScribeApp

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // "auto" follows the app's night mode (set from Settings → Appearance), so the bar icons
        // are right from the first frame; ScribeApp then keeps them in step (e.g. black camera).
        val bars = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
        setContent { ScribeApp(vm) }
        // Not again after a rotation or Android restoring the app: that share was handled.
        if (savedInstanceState == null) handleShare(intent)
    }

    // singleTask: a share while Scribe is open comes here instead of starting a second Scribe.
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleShare(intent)
    }

    /** "Share with Scribe" from a gallery or file manager: images become a new PDF in progress. */
    private fun handleShare(intent: Intent) {
        val uris = when (intent.action) {
            Intent.ACTION_SEND -> listOfNotNull(IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java))
            Intent.ACTION_SEND_MULTIPLE -> IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
            else -> return
        }
        val items = uris.map { it to runCatching { contentResolver.getType(it) }.getOrNull() }
        vm.addShared(splitShared(items, intent.type))
    }
}
