package com.amiral.monajat

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.amiral.monajat.data.Repo
import com.amiral.monajat.scheduler.Scheduler
import com.amiral.monajat.ui.MonajatTheme
import com.amiral.monajat.ui.RootScreen
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Repo.init(applicationContext)
        setContent {
            val settings by Repo.settings.collectAsState()
            MonajatTheme(darkOverride = settings.darkTheme) {
                RootScreen()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Re-arm alarms and make sure the current year is cached whenever the app is opened.
        Repo.scope.launch {
            Scheduler.rescheduleAll(applicationContext)
            Repo.ensureData(force = false)
        }
    }
}
