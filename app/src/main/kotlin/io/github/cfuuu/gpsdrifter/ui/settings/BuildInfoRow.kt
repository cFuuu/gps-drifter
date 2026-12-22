package io.github.cfuuu.gpsdrifter.ui.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import io.github.cfuuu.gpsdrifter.BuildConfig
import io.github.cfuuu.gpsdrifter.R

/** 版本資訊：「0.1.0（短 hash，建置時間）」；debug 版在括號內加上分支名稱。 */
internal fun buildInfoText(version: String, hash: String, time: String, branch: String?): String =
    listOfNotNull(hash, time, branch).joinToString(separator = "，", prefix = "$version（", postfix = "）")

/** 設定頁最下方的版本資訊，長按複製，方便回報問題時附上是哪一次建置。 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun BuildInfoRow() {
    val context = LocalContext.current
    val info = buildInfoText(
        version = BuildConfig.VERSION_NAME,
        hash = BuildConfig.GIT_HASH,
        time = BuildConfig.BUILD_TIME,
        branch = BuildConfig.GIT_BRANCH.takeIf { BuildConfig.DEBUG }
    )
    val copiedText = stringResource(R.string.build_info_copied)
    Text(
        text = stringResource(R.string.build_info, info),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.combinedClickable(
            onClick = {},
            onLongClick = {
                context.getSystemService(ClipboardManager::class.java)
                    .setPrimaryClip(ClipData.newPlainText("build", info))
                // Android 13 起系統會自己顯示已複製的提示。
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                    Toast.makeText(context, copiedText, Toast.LENGTH_SHORT).show()
                }
            }
        )
    )
}
