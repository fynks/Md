package com.fynks.md

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.fynks.md.ui.MdApp
import com.fynks.md.ui.ReaderViewModel

/**
 * Single-activity app. The activity exists only to host the Compose UI:
 * file opening, parsing and reading state all live in [ReaderViewModel], so
 * rotation, dark-mode flips and HyperOS background kills don't lose the
 * document being read.
 */
class MainActivity : ComponentActivity() {

    private val viewModel: ReaderViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        // Backwards-compatible edge-to-edge (enforced by the platform on
        // Android 15 / targetSdk 35; this call covers older releases).
        enableEdgeToEdge()
        viewModel.onIntent(intent)
        setContent {
            MdApp(viewModel)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        viewModel.onIntent(intent)
    }
}
