package io.github.cfuuu.gpsdrifter.ui.library

import android.content.ContentResolver
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.cfuuu.gpsdrifter.R
import io.github.cfuuu.gpsdrifter.data.library.FavoritePlace
import io.github.cfuuu.gpsdrifter.data.library.LibraryStore
import io.github.cfuuu.gpsdrifter.data.library.SavedRoute
import io.github.cfuuu.gpsdrifter.data.library.importGpx
import io.github.cfuuu.gpsdrifter.simulation.Gpx
import io.github.cfuuu.gpsdrifter.simulation.GpxFile
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 匯入／匯出 GPX 的進入點，由 [rememberGpxTransfer] 建立。 */
class GpxTransfer internal constructor(
    val importGpx: () -> Unit,
    val exportRoute: (SavedRoute) -> Unit,
    val exportPlace: (FavoritePlace) -> Unit
)

private val IMPORT_MIME_TYPES =
    arrayOf("application/gpx+xml", "application/xml", "text/xml", "application/octet-stream")
private const val EXPORT_MIME_TYPE = "application/gpx+xml"
private const val FALLBACK_FILE_NAME = "route"
private val ILLEGAL_FILE_CHARS = Regex("[\\\\/:*?\"<>|\\p{Cntrl}]")

/** 把名稱轉成安全的檔名（附 .gpx）；全空白時退回預設名稱。 */
internal fun gpxFileName(name: String): String {
    val base = name.replace(ILLEGAL_FILE_CHARS, "_").trim().trim('.').take(Gpx.MAX_NAME_LENGTH)
    return base.ifEmpty { FALLBACK_FILE_NAME } + ".gpx"
}

private suspend fun readGpx(resolver: ContentResolver, uri: Uri): GpxFile = withContext(Dispatchers.IO) {
    try {
        resolver.openInputStream(uri)?.use { Gpx.read(it) } ?: GpxFile()
    } catch (_: IOException) {
        GpxFile()
    } catch (_: SecurityException) {
        GpxFile()
    }
}

private suspend fun writeText(resolver: ContentResolver, uri: Uri, text: String): Boolean =
    withContext(Dispatchers.IO) {
        try {
            resolver.openOutputStream(uri)?.use { it.write(text.toByteArray(Charsets.UTF_8)) } != null
        } catch (_: IOException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }

@Composable
fun rememberGpxTransfer(store: LibraryStore, snackbar: SnackbarHostState): GpxTransfer {
    val resolver = LocalContext.current.contentResolver
    val res = LocalResources.current
    val scope = rememberCoroutineScope()
    var pendingExport by remember { mutableStateOf<String?>(null) }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val file = readGpx(resolver, uri)
                val text = if (file.isEmpty) {
                    res.getString(R.string.gpx_import_empty)
                } else {
                    store.importGpx(
                        file,
                        res.getString(R.string.gpx_default_route_name),
                        res.getString(R.string.gpx_default_place_name)
                    )
                    res.getString(R.string.gpx_imported, file.routes.size, file.waypoints.size)
                }
                snackbar.showSnackbar(text)
            }
        }
    }
    val exportContract = ActivityResultContracts.CreateDocument(EXPORT_MIME_TYPE)
    val exportLauncher = rememberLauncherForActivityResult(exportContract) { uri ->
        val text = pendingExport
        pendingExport = null
        if (uri != null && text != null) {
            scope.launch {
                val ok = writeText(resolver, uri, text)
                snackbar.showSnackbar(res.getString(if (ok) R.string.gpx_exported else R.string.gpx_export_failed))
            }
        }
    }
    return remember(store, importLauncher, exportLauncher) {
        GpxTransfer(
            importGpx = { importLauncher.launch(IMPORT_MIME_TYPES) },
            exportRoute = {
                pendingExport = Gpx.write(it.name, it.waypoints)
                exportLauncher.launch(gpxFileName(it.name))
            },
            exportPlace = {
                pendingExport = Gpx.writeWaypoint(it.name, it.point)
                exportLauncher.launch(gpxFileName(it.name))
            }
        )
    }
}

/** 路線分頁頂端的匯入列。 */
@Composable
internal fun GpxImportBar(onImport: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.End
    ) {
        TextButton(onClick = onImport) { Text(stringResource(R.string.gpx_import)) }
    }
}
