package io.github.cfuuu.gpsdrifter.widget

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.cfuuu.gpsdrifter.R
import io.github.cfuuu.gpsdrifter.data.library.FavoritePlace
import io.github.cfuuu.gpsdrifter.data.library.LibraryStore
import io.github.cfuuu.gpsdrifter.data.settings.SettingsStore
import io.github.cfuuu.gpsdrifter.ui.theme.GpsDrifterTheme
import io.github.cfuuu.gpsdrifter.ui.theme.isAppDark

/** 放置桌面小工具時，讓使用者從收藏地點中選一個。 */
class FavoriteWidgetConfigActivity : ComponentActivity() {
    private var widgetId = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 沒選就離開時，系統要放棄這個小工具
        setResult(RESULT_CANCELED)
        widgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }
        val places = LibraryStore(this).library.places
        val themeMode = SettingsStore(this).themeMode
        setContent {
            GpsDrifterTheme(dark = isAppDark(themeMode)) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    PlacePicker(places, onPick = ::choose, onClose = ::finish)
                }
            }
        }
    }

    private fun choose(place: FavoritePlace) {
        FavoriteWidgetPrefs(this).save(widgetId, place.id)
        FavoriteWidgetProvider.update(this, AppWidgetManager.getInstance(this), widgetId)
        setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
        finish()
    }
}

@Composable
private fun PlacePicker(places: List<FavoritePlace>, onPick: (FavoritePlace) -> Unit, onClose: () -> Unit) {
    Column(modifier = Modifier.safeDrawingPadding().padding(16.dp)) {
        Text(stringResource(R.string.widget_config_title), style = MaterialTheme.typography.titleLarge)
        if (places.isEmpty()) {
            Text(
                stringResource(R.string.widget_config_empty),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(vertical = 16.dp)
            )
            TextButton(onClick = onClose) { Text(stringResource(R.string.widget_config_close)) }
        } else {
            LazyColumn(modifier = Modifier.padding(top = 8.dp)) {
                items(places, key = { it.id }) { place ->
                    Text(
                        place.name,
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.fillMaxWidth().clickable { onPick(place) }.padding(vertical = 14.dp)
                    )
                    HorizontalDivider()
                }
            }
        }
    }
}
