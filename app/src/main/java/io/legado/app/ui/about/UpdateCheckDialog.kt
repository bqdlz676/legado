package io.legado.app.ui.about

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import io.legado.app.R
import io.legado.app.help.UpdateManifest
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkButton
import io.legado.app.ui.components.InkButtonVariant
import io.legado.app.utils.openUrl
import io.legado.app.utils.toastOnUi

/**
 * 手动检查更新的提示弹窗（Compose 宿主，不接旧 GitHub 镜像下载链路）。
 *
 * 展示新版本名与更新说明；「前往下载」仅在链接为 http/https 时交给浏览器打开，否则只提示链接无效。
 */
@Composable
fun UpdateCheckDialog(
    manifest: UpdateManifest,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            androidx.compose.foundation.text.BasicText(
                text = manifest.versionName.ifBlank { context.getString(R.string.update_new_version) },
                style = TextStyle(color = ComponentTokens.textPrimary, fontSize = 20.sp),
            )
            if (manifest.notes.isNotBlank()) {
                androidx.compose.foundation.text.BasicText(
                    text = manifest.notes,
                    style = TextStyle(color = ComponentTokens.textSecondary, fontSize = 13.sp),
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                InkButton(
                    text = context.getString(R.string.cancel),
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                    variant = InkButtonVariant.SECONDARY,
                )
                InkButton(
                    text = context.getString(R.string.update_download),
                    onClick = {
                        val url = manifest.url
                        if (url.startsWith("http://", ignoreCase = true) ||
                            url.startsWith("https://", ignoreCase = true)
                        ) {
                            context.openUrl(url)
                        } else {
                            context.toastOnUi(R.string.update_download_url_invalid)
                        }
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}
