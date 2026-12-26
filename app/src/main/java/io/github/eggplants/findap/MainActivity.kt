package io.github.eggplants.findap

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import io.github.eggplants.findap.ui.FindapRoot
import io.github.eggplants.findap.ui.theme.FindapTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { FindapTheme { FindapRoot(container) } }
    }
}
