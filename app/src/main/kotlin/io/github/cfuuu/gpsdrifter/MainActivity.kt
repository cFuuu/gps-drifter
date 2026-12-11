package io.github.cfuuu.gpsdrifter

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.ViewModelProvider
import io.github.cfuuu.gpsdrifter.ui.AppRoot
import io.github.cfuuu.gpsdrifter.ui.state.DriftViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val viewModel = ViewModelProvider(this)[DriftViewModel::class.java]
        setContent { AppRoot(viewModel) }
    }
}
