package org.pianojockl.sift

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.pianojockl.sift.data.settings.AppAccent
import org.pianojockl.sift.data.settings.AppThemeMode
import org.pianojockl.sift.ui.SiftNavHost
import org.pianojockl.sift.ui.theme.SiftTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val container = (application as SiftApp).container

        setContent {
            val themeMode by container.settings.themeMode.collectAsStateWithLifecycle(
                initialValue = AppThemeMode.SYSTEM,
            )
            val accent by container.settings.accent.collectAsStateWithLifecycle(
                initialValue = AppAccent.MAUVE,
            )
            SiftTheme(
                mode = themeMode,
                accent = accent,
                systemDark = isSystemInDarkTheme(),
            ) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    SiftNavHost(container = container)
                }
            }
        }
    }
}
