package io.github.cfuuu.gpsdrifter

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.ViewModelProvider
import io.github.cfuuu.gpsdrifter.service.AppVisibility
import io.github.cfuuu.gpsdrifter.ui.AppRoot
import io.github.cfuuu.gpsdrifter.ui.state.DriftViewModel
import io.github.cfuuu.gpsdrifter.widget.FavoriteWidgetProvider

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val viewModel = ViewModelProvider(this)[DriftViewModel::class.java]
        setContent { AppRoot(viewModel) }
    }

    override fun onStart() {
        super.onStart()
        AppVisibility.foreground = true
    }

    override fun onStop() {
        super.onStop()
        AppVisibility.foreground = false
        // 離開 App 時更新桌面小工具，收藏改名或刪除才會立刻反映。
        FavoriteWidgetProvider.refreshAll(this)
    }
}
