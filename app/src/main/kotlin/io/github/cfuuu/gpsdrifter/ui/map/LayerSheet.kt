package io.github.cfuuu.gpsdrifter.ui.map

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.cfuuu.gpsdrifter.R
import io.github.cfuuu.gpsdrifter.data.map.MapLayer
import io.github.cfuuu.gpsdrifter.ui.AppSheet

private val LAYERS = listOf(
    MapLayer.GOOGLE_ROAD to R.string.layer_google_road,
    MapLayer.GOOGLE_HYBRID to R.string.layer_google_hybrid,
    MapLayer.GOOGLE_SATELLITE to R.string.layer_google_satellite,
    MapLayer.OPEN_STREET_MAP to R.string.layer_osm_full
)
private val THUMB_SHAPE = RoundedCornerShape(12.dp)

/** 圖層面板：四種圖層排成一列縮圖，目前使用的加框並以主色標示；點一下立即套用並關閉。 */
@Composable
internal fun LayerSheet(current: MapLayer, onPick: (MapLayer) -> Unit, onDismiss: () -> Unit) {
    AppSheet(stringResource(R.string.layer_title), onDismiss) { close ->
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp).selectableGroup()
        ) {
            for ((layer, label) in LAYERS) {
                LayerOption(layer, stringResource(label), selected = layer == current, Modifier.weight(1f)) {
                    onPick(layer)
                    close()
                }
            }
        }
    }
}

@Composable
private fun LayerOption(layer: MapLayer, label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier
            .clip(THUMB_SHAPE)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(THUMB_SHAPE)
                .border(
                    width = if (selected) 3.dp else 1.dp,
                    color = if (selected) scheme.primary else scheme.outlineVariant,
                    shape = THUMB_SHAPE
                )
        ) { LayerThumbnails.draw(this, layer) }
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) scheme.primary else scheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 2
        )
    }
}

/** 各圖層的示意縮圖：不連網，用色塊與線條畫出街道圖、衛星、混合與 OSM 的樣子。座標是寬高的比例。 */
@Suppress("MagicNumber")
private object LayerThumbnails {
    private val roadBg = Color(0xFFF1F3F4)
    private val roadPark = Color(0xFFC8E6C9)
    private val roadWater = Color(0xFFAECBFA)
    private val roadMajor = Color(0xFFFDE293)
    private val satBg = Color(0xFF3E5B3A)
    private val satField = Color(0xFF7A8C54)
    private val satSoil = Color(0xFF7A6A4F)
    private val satWater = Color(0xFF2F4A6B)
    private val osmBg = Color(0xFFF2EFE9)
    private val osmPark = Color(0xFFCDEBB0)
    private val osmWater = Color(0xFFAAD3DF)
    private val osmMajor = Color(0xFFF7FABF)
    private val osmBuilding = Color(0xFFD9D0C9)

    fun draw(scope: DrawScope, layer: MapLayer) = with(scope) {
        when (layer) {
            MapLayer.GOOGLE_ROAD -> {
                drawRect(roadBg)
                blocks(roadPark, roadWater, null)
                roads(Color.White, roadMajor)
            }
            MapLayer.GOOGLE_SATELLITE -> satellite()
            MapLayer.GOOGLE_HYBRID -> {
                satellite()
                roads(Color.White.copy(alpha = 0.8f), roadMajor)
            }
            MapLayer.OPEN_STREET_MAP -> {
                drawRect(osmBg)
                blocks(osmPark, osmWater, osmBuilding)
                roads(Color.White, osmMajor)
            }
        }
    }

    private fun DrawScope.satellite() {
        drawRect(satBg)
        blocks(satField, satWater, satSoil)
    }

    /** 公園、水域與一塊建物（或裸土）。 */
    private fun DrawScope.blocks(park: Color, water: Color, building: Color?) {
        drawRect(park, topLeft = at(0.08f, 0.08f), size = sized(0.34f, 0.3f))
        drawRect(water, topLeft = at(0.62f, 0.6f), size = sized(0.4f, 0.4f))
        if (building != null) drawRect(building, topLeft = at(0.6f, 0.1f), size = sized(0.28f, 0.22f))
    }

    /** 一條斜的主要道路加兩條一般道路。 */
    private fun DrawScope.roads(minor: Color, major: Color) {
        val thin = size.minDimension * 0.06f
        drawLine(minor, at(0f, 0.5f), at(1f, 0.46f), strokeWidth = thin)
        drawLine(minor, at(0.5f, 0f), at(0.52f, 1f), strokeWidth = thin)
        drawLine(major, at(0f, 0.95f), at(1f, 0.15f), strokeWidth = thin * 1.8f, cap = StrokeCap.Round)
    }

    private fun DrawScope.at(x: Float, y: Float) = Offset(size.width * x, size.height * y)

    private fun DrawScope.sized(w: Float, h: Float) = Size(size.width * w, size.height * h)
}
