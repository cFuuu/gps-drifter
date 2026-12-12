package io.github.cfuuu.gpsdrifter.ui.map

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AssistChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
internal fun ValueRow(label: Int, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(stringResource(label), style = MaterialTheme.typography.titleSmall)
        Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
    }
}

@Suppress("DEPRECATION") // The replacement overload needs SliderState plumbing that adds nothing here.
@Composable
internal fun LabeledSlider(
    value: Double,
    range: ClosedFloatingPointRange<Double>,
    enabled: Boolean,
    onChange: (Double) -> Unit
) {
    Slider(
        value = value.toFloat().coerceIn(range.start.toFloat(), range.endInclusive.toFloat()),
        onValueChange = { onChange(it.toDouble()) },
        valueRange = range.start.toFloat()..range.endInclusive.toFloat(),
        enabled = enabled
    )
}

/** Quick-pick chips. A null label means "show the number itself". */
@Composable
internal fun Presets(options: List<Pair<Int?, Double>>, enabled: Boolean, onPick: (Double) -> Unit) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.horizontalScroll(rememberScrollState())
    ) {
        options.forEach { (label, value) ->
            AssistChip(
                enabled = enabled,
                onClick = { onPick(value) },
                label = { Text(if (label != null) stringResource(label) else "${value.toInt()}m") }
            )
        }
    }
}
