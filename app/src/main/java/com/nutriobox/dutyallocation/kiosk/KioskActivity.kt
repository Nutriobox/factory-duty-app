package com.nutriobox.dutyallocation.kiosk

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nutriobox.dutyallocation.DutyApp
import com.nutriobox.dutyallocation.ui.theme.DutyTheme

/**
 * The Washroom Monitor screen app, for the iMin display by the washroom. Full
 * screen, always on, no login — it only shows who is on a break and their timers.
 */
class KioskActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Keep the screen awake and run edge-to-edge, immersive.
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }

        setContent {
            DutyTheme {
                val app = LocalContext.current.applicationContext as DutyApp
                val vm: KioskViewModel = viewModel(factory = KioskViewModel.factory(app))
                KioskScreen(vm)
            }
        }
    }
}
