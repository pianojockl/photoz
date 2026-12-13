package org.pianojockl.photoz

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import org.pianojockl.photoz.ui.PhotozNavHost
import org.pianojockl.photoz.ui.theme.PhotozTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val container = (application as PhotozApp).container

        setContent {
            PhotozTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    PhotozNavHost(container = container)
                }
            }
        }
    }
}
