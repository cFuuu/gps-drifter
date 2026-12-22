package io.github.cfuuu.gpsdrifter.ui.map

import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout

/**
 * 為 true 時不顯示控制面板與浮動按鈕；喜好點或設定面板蓋在地圖上時由 AppRoot 提供。
 * 比照 Google Maps：地圖上的元件一直留在原位，面板拿掉就直接露出來，不滑入也不重建；
 * 隱藏時仍保留組合、只是不擺放（看不到也點不到），自動開始等效果也照常運作。
 */
internal val LocalControlsHidden = staticCompositionLocalOf<State<Boolean>> { mutableStateOf(false) }

/** [hidden] 為 true 時量測但不擺放：不畫也不接收觸控；狀態只在擺放階段讀取，切換時不重組。 */
internal fun Modifier.placedUnless(hidden: State<Boolean>) = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    layout(placeable.width, placeable.height) { if (!hidden.value) placeable.place(0, 0) }
}
