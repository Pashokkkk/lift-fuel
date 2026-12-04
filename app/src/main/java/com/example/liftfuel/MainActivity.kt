package com.example.liftfuel

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.mutableStateOf
import com.example.liftfuel.data.reminder.ReminderNotifier
import com.example.liftfuel.ui.AppTab
import com.example.liftfuel.ui.LiftFuelAppUi
import com.example.liftfuel.ui.theme.LiftFuelTheme

class MainActivity : ComponentActivity() {

    /** Tab asked for by a tapped reminder notification; cleared once the tab is shown. */
    private val openTab = mutableStateOf<AppTab?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Only for a fresh start: after rotation the same intent must not switch the tab again.
        if (savedInstanceState == null) openTab.value = tabFrom(intent)
        // The app is always dark, so keep status-bar icons light even if the phone uses a light theme.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        setContent {
            LiftFuelTheme {
                LiftFuelAppUi(openTab = openTab.value, onTabOpened = { openTab.value = null })
            }
        }
    }

    /** The app is already open and a reminder notification was tapped. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        tabFrom(intent)?.let { openTab.value = it }
    }

    private fun tabFrom(intent: Intent?): AppTab? =
        intent?.getStringExtra(ReminderNotifier.EXTRA_OPEN_TAB)?.let { name -> AppTab.entries.firstOrNull { it.name == name } }
}
