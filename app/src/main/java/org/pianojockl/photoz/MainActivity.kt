package org.pianojockl.photoz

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
import org.pianojockl.photoz.data.settings.AppAccent
import org.pianojockl.photoz.data.settings.AppThemeMode
import org.pianojockl.photoz.ui.PhotozNavHost
import org.pianojockl.photoz.ui.theme.SiftTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val container = (application as PhotozApp).container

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
                    PhotozNavHost(container = container)
                }
            }
        }
    }
}
