package io.github.cfuuu.gpsdrifter.ui.library

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.cfuuu.gpsdrifter.R

// 收藏頁各分頁共用的名稱搜尋。

/** 項目達到這個數量才顯示搜尋按鈕，少量時不多一顆按鈕。 */
internal const val SEARCH_MIN_ITEMS = 5

/** 名稱搜尋：[query] 為 null 代表搜尋列收起；[total] 為過濾前的項目數。 */
internal class SearchBox(val query: String?, val total: Int, val onChange: (String?) -> Unit)

/** 每頁自己的搜尋字（離開分頁就清空）。 */
@Composable
internal fun rememberQuery() = remember { mutableStateOf<String?>(null) }

/** 依名稱過濾（不分大小寫）；沒有搜尋字時原樣回傳。 */
internal fun <T> List<T>.matching(query: String?, name: (T) -> String): List<T> =
    if (query.isNullOrBlank()) this else filter { name(it).contains(query.trim(), ignoreCase = true) }

/** 名稱搜尋輸入框：開啟時自動取得焦點，按 ✕ 收起並清空。 */
@Composable
internal fun SearchField(search: SearchBox) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    OutlinedTextField(
        value = search.query.orEmpty(),
        onValueChange = { search.onChange(it) },
        placeholder = { Text(stringResource(R.string.search_names)) },
        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
        trailingIcon = {
            IconButton(onClick = { search.onChange(null) }) {
                Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.search_close))
            }
        },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).focusRequester(focus)
    )
}

/** 搜尋有字但沒有符合的項目時顯示「找不到」，否則顯示 [list]。 */
@Composable
internal fun FilteredList(empty: Boolean, query: String?, list: @Composable () -> Unit) {
    if (empty && !query.isNullOrBlank()) {
        Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Text(
                stringResource(R.string.search_no_match),
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodyLarge
            )
        }
    } else {
        list()
    }
}
