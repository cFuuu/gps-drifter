package io.github.cfuuu.gpsdrifter.ui.map

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import io.github.cfuuu.gpsdrifter.R
import io.github.cfuuu.gpsdrifter.service.MockLocationStatus
import io.github.cfuuu.gpsdrifter.simulation.GeoPoint
import java.util.Locale
import kotlinx.coroutines.delay

private const val TICK_MS = 1_000L
private const val MS_PER_SECOND = 1_000L
private const val KMH_PER_MPS = 3.6

/** 模擬中的狀態：座標（長按可複製）、經過時間、距離、速度與路線圈數。 */
@Composable
internal fun RunningInfo(running: MockLocationStatus.Running) {
    val context = LocalContext.current
    val now by produceState(System.currentTimeMillis()) {
        while (true) {
            delay(TICK_MS)
            value = System.currentTimeMillis()
        }
    }
    val point = running.point
    val progress = running.progress
    Column {
        Text(
            stringResource(
                if (running.paused) R.string.status_paused else R.string.status_running,
                point.latitude,
                point.longitude
            ),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.combinedClickable(onClick = {}, onLongClick = { copyCoordinates(context, point) })
        )
        Text(
            stringResource(
                R.string.run_summary,
                Formatting.duration((now - progress.startedAtMs) / MS_PER_SECOND),
                Formatting.distance(progress.distanceMeters),
                progress.speedMetersPerSecond * KMH_PER_MPS
            ),
            style = MaterialTheme.typography.bodySmall
        )
        lapText(progress)?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        if (running.returning) {
            Text(
                stringResource(R.string.status_returning),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
        if (running.waiting) {
            Text(
                stringResource(R.string.status_waiting),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
        if (running.stepsWritten > 0) {
            Text(
                stringResource(R.string.steps_written, running.stepsWritten.toInt()),
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}

@Composable
private fun lapText(progress: MockLocationStatus.Progress): String? = when {
    progress.lap == 0 -> null
    progress.finished -> stringResource(R.string.run_finished, progress.maxLaps)
    progress.maxLaps > 0 -> stringResource(R.string.run_lap_of, progress.lap, progress.maxLaps)
    else -> stringResource(R.string.run_lap, progress.lap)
}

private fun copyCoordinates(context: Context, point: GeoPoint) {
    val text = String.format(Locale.ROOT, "%.6f, %.6f", point.latitude, point.longitude)
    context.getSystemService(ClipboardManager::class.java)
        .setPrimaryClip(ClipData.newPlainText("coordinates", text))
    // Android 13 以上系統自己會顯示已複製的提示。
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
        Toast.makeText(context, R.string.copied, Toast.LENGTH_SHORT).show()
    }
}
