package io.github.cfuuu.gpsdrifter.ui.map

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.cfuuu.gpsdrifter.R
import io.github.cfuuu.gpsdrifter.service.MockLocationStatus
import java.util.Locale
import kotlinx.coroutines.delay

private const val TICK_MS = 1_000L
private const val MS_PER_SECOND = 1_000L
private const val KMH_PER_MPS = 3.6

/** 模擬開始到現在的秒數，每秒更新。 */
@Composable
private fun elapsedSeconds(startedAtMs: Long): Long {
    val now by produceState(System.currentTimeMillis()) {
        while (true) {
            delay(TICK_MS)
            value = System.currentTimeMillis()
        }
    }
    return (now - startedAtMs) / MS_PER_SECOND
}

/** 儀表的三個主要數據：時間、距離，以及預估剩餘；沒辦法估計時改顯示圈數，不是路線就顯示目前速度。 */
@Composable
internal fun RunningStats(progress: MockLocationStatus.Progress) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val each = Modifier.weight(1f)
        Stat(Formatting.duration(elapsedSeconds(progress.startedAtMs)), R.string.stat_elapsed, each)
        Stat(Formatting.distance(progress.distanceMeters), R.string.stat_distance, each)
        val left = progress.secondsLeft
        when {
            left != null -> Stat(Formatting.duration(left), R.string.stat_left, each)
            progress.lap > 0 -> Stat(lapCount(progress), R.string.stat_laps, each)
            else -> Stat(speedNumber(progress), R.string.stat_speed, each)
        }
    }
}

@Composable
private fun Stat(value: String, label: Int, modifier: Modifier) {
    Column(
        modifier = modifier.semantics(mergeDescendants = true) {},
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            value,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(stringResource(label), style = MaterialTheme.typography.labelMedium)
    }
}

private fun lapCount(progress: MockLocationStatus.Progress) =
    if (progress.maxLaps > 0) "${progress.lap} / ${progress.maxLaps}" else "${progress.lap}"

/** 三格並排放不下單位，單位寫在標籤裡。 */
private fun speedNumber(progress: MockLocationStatus.Progress) =
    String.format(Locale.ROOT, "%.1f", progress.speedMetersPerSecond * KMH_PER_MPS)

/** 收合時的數據：時間與目前時速並排（放不下時時速換到下一行），下面是距離與圈數。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CompactStats(progress: MockLocationStatus.Progress, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                Formatting.duration(elapsedSeconds(progress.startedAtMs)),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                modifier = Modifier.alignByBaseline()
            )
            Text(
                stringResource(R.string.speed_value, progress.speedMetersPerSecond * KMH_PER_MPS),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                modifier = Modifier.alignByBaseline()
            )
        }
        Text(
            listOfNotNull(Formatting.distance(progress.distanceMeters), lapText(progress)).joinToString(" · "),
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** 「第 2 / 5 圈」；不是路線時為 null。 */
@Composable
internal fun lapText(progress: MockLocationStatus.Progress): String? = when {
    progress.lap == 0 -> null
    progress.maxLaps > 0 -> stringResource(R.string.run_lap_of, progress.lap, progress.maxLaps)
    else -> stringResource(R.string.run_lap, progress.lap)
}
