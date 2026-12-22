package io.github.cfuuu.gpsdrifter.ui.map

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.cfuuu.gpsdrifter.R
import io.github.cfuuu.gpsdrifter.service.MockLocationStatus

/** 圈數在這個範圍內時進度條一圈一段，更多就改成一條只顯示這一圈。 */
@Suppress("MagicNumber")
private val SEGMENTED_LAPS = 2..10
private val PROGRESS_HEIGHT = 8.dp

/** 第幾圈、這一圈還有多遠，以及進度條；跑完後只剩填滿的進度條，文字由 [runningNote] 顯示。 */
@Composable
internal fun LapProgress(progress: MockLocationStatus.Progress) {
    val lap = lapText(progress) ?: return
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (!progress.finished) {
            Row(modifier = Modifier.fillMaxWidth()) {
                Text(
                    lap,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    stringResource(R.string.lap_left, Formatting.distance(progress.lapMetersLeft)),
                    style = MaterialTheme.typography.labelMedium
                )
            }
        }
        // 進度條的內容上面的文字已經說過，不讓螢幕閱讀器重複。
        Row(
            modifier = Modifier.fillMaxWidth().clearAndSetSemantics {},
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            lapSegments(progress).forEach { ProgressSegment(it, Modifier.weight(1f)) }
        }
    }
}

/** 進度條各段的填滿比例：圈數不多時一圈一段，否則只有一段、代表目前這一圈。 */
internal fun lapSegments(progress: MockLocationStatus.Progress): List<Float> {
    val current = if (progress.finished) 1f else progress.lapFraction.coerceIn(0f, 1f)
    if (progress.maxLaps !in SEGMENTED_LAPS) return listOf(current)
    return List(progress.maxLaps) { index ->
        when {
            index + 1 < progress.lap -> 1f
            index + 1 == progress.lap -> current
            else -> 0f
        }
    }
}

@Composable
private fun ProgressSegment(fraction: Float, modifier: Modifier) {
    Box(
        modifier = modifier
            .height(PROGRESS_HEIGHT)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.outlineVariant)
    ) {
        Box(Modifier.fillMaxWidth(fraction).fillMaxHeight().background(MaterialTheme.colorScheme.primary))
    }
}
