package io.github.cfuuu.gpsdrifter.ui.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.cfuuu.gpsdrifter.R
import io.github.cfuuu.gpsdrifter.simulation.GeoPoint
import io.github.cfuuu.gpsdrifter.ui.hidingKeyboard
import java.util.Locale

private fun coordinateText(value: Double?): String = if (value == null) "" else String.format(Locale.US, "%.5f", value)

/** Adds a place by typing its coordinates; 座標預設帶入 [defaultPoint]（地圖中心），[title] 可改成新增蘑菇點。 */
@Composable
internal fun AddPlaceDialog(
    defaultPoint: GeoPoint?,
    onConfirm: (String, GeoPoint) -> Unit,
    onDismiss: () -> Unit,
    title: Int = R.string.add_place
) {
    var name by rememberSaveable { mutableStateOf("") }
    var lat by rememberSaveable { mutableStateOf(coordinateText(defaultPoint?.latitude)) }
    var lon by rememberSaveable { mutableStateOf(coordinateText(defaultPoint?.longitude)) }
    val point = GeoPoint.parseOrNull(lat, lon)
    val close = hidingKeyboard(onDismiss)
    AlertDialog(
        onDismissRequest = close,
        title = { Text(stringResource(title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    name,
                    { name = it.take(NAME_MAX_LENGTH) },
                    label = { Text(stringResource(R.string.name_prompt)) },
                    singleLine = true
                )
                OutlinedTextField(
                    lat,
                    { lat = it },
                    label = { Text(stringResource(R.string.latitude)) },
                    singleLine = true
                )
                OutlinedTextField(
                    lon,
                    { lon = it },
                    label = { Text(stringResource(R.string.longitude)) },
                    singleLine = true
                )
                if ((lat.isNotBlank() || lon.isNotBlank()) && point == null) {
                    Text(stringResource(R.string.error_invalid_coordinates), color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank() && point != null,
                onClick = hidingKeyboard { point?.let { onConfirm(name.trim(), it) } }
            ) { Text(stringResource(R.string.ok)) }
        },
        dismissButton = { TextButton(onClick = close) { Text(stringResource(R.string.cancel)) } }
    )
}

private const val NAME_MAX_LENGTH = 60
