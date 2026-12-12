package io.github.cfuuu.gpsdrifter.ui.map

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import io.github.cfuuu.gpsdrifter.R
import io.github.cfuuu.gpsdrifter.data.net.PlaceResult
import io.github.cfuuu.gpsdrifter.data.search.SearchHistoryStore
import io.github.cfuuu.gpsdrifter.data.settings.SettingsStore
import io.github.cfuuu.gpsdrifter.simulation.GeoMath
import io.github.cfuuu.gpsdrifter.simulation.GeoPoint
import io.github.cfuuu.gpsdrifter.ui.state.DriftViewModel

@Composable
internal fun SearchField(vm: DriftViewModel, modifier: Modifier) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { vm.history.bind(SearchHistoryStore(context.applicationContext)) }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shadowElevation = 4.dp
    ) {
        TextField(
            modifier = Modifier.onFocusChanged { vm.searchFocused = it.isFocused },
            value = vm.query,
            onValueChange = { vm.query = it },
            placeholder = { Text(stringResource(R.string.map_search_hint), maxLines = 1) },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            trailingIcon = {
                if (vm.query.isNotEmpty()) {
                    IconButton(onClick = vm::clearSearch) {
                        Icon(Icons.Filled.Clear, contentDescription = stringResource(R.string.clear))
                    }
                }
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { vm.search() }),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = Color.Transparent,
                unfocusedContainerColor = Color.Transparent,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent
            )
        )
    }
}

/** 搜尋結果（每列顯示與地圖中心的距離）；沒有結果、輸入框空白且有焦點時改顯示搜尋紀錄。 */
@Composable
internal fun SearchResults(vm: DriftViewModel) {
    val found = vm.results
    if (found == null) {
        if (vm.searchFocused && vm.query.isEmpty() && vm.history.entries.isNotEmpty()) SearchHistoryList(vm)
        return
    }
    val context = LocalContext.current
    val mapCenter = remember(found) { SettingsStore(context).savedCamera()?.first }
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shadowElevation = 4.dp
    ) {
        if (found.isEmpty()) {
            Text(
                stringResource(R.string.map_no_results),
                modifier = Modifier.padding(16.dp),
                color = MaterialTheme.colorScheme.error
            )
        } else {
            Column(modifier = Modifier.heightIn(max = 260.dp).verticalScroll(rememberScrollState())) {
                found.forEach { result -> ResultRow(result, mapCenter) { vm.pickSearchResult(result) } }
            }
        }
    }
}

@Composable
private fun ResultRow(result: PlaceResult, mapCenter: GeoPoint?, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(result.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1)
            if (result.subtitle.isNotEmpty()) {
                Text(
                    result.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2
                )
            }
        }
        if (mapCenter != null) {
            Text(
                Formatting.distance(GeoMath.distanceMeters(mapCenter, result.point)),
                modifier = Modifier.padding(start = 12.dp),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

/** 最近搜尋的文字：點一下填入並搜尋，✕ 刪除單筆，底部可清除全部。 */
@Composable
private fun SearchHistoryList(vm: DriftViewModel) {
    val focusManager = LocalFocusManager.current
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shadowElevation = 4.dp
    ) {
        Column(modifier = Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
            vm.history.entries.forEach { entry ->
                HistoryRow(
                    text = entry,
                    onPick = {
                        vm.query = entry
                        focusManager.clearFocus()
                        vm.search()
                    },
                    onRemove = { vm.history.remove(entry) }
                )
            }
            TextButton(onClick = vm.history::clear, modifier = Modifier.align(Alignment.End)) {
                Text(stringResource(R.string.search_history_clear_all))
            }
        }
    }
}

@Composable
private fun HistoryRow(text: String, onPick: () -> Unit, onRemove: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onPick).padding(start = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Filled.History, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            text,
            modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
            style = MaterialTheme.typography.bodyLarge,
            maxLines = 1
        )
        IconButton(onClick = onRemove) {
            Icon(Icons.Filled.Clear, contentDescription = stringResource(R.string.search_history_remove))
        }
    }
}
