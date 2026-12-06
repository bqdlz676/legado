package io.legado.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import io.legado.app.help.SourceSharePassphrase
import io.legado.app.utils.isAbsUrl

/**
 * 落文 · 导出结果弹窗（Compose 自绘，四域工具页共用）。
 *
 * 对齐旧链 `alert(export_success)` 结果框：展示落盘 / 直链地址，「复制链接」回写剪贴板；
 * 远程直链（绝对 HTTP/HTTPS 地址）且口令可编码时，追加「口令」入口，按规则类型签发分享口令。
 * 旧 `SourceSharePassphraseDialog` 旧栈扩展开本组件不回流，口令编解码仍走 [SourceSharePassphrase]。
 *
 * @param uriText 导出回调回传的地址（本地路径或远程直链）
 * @param passphraseType 口令类型；null 表示本域不提供口令入口（本地文件导出）
 * @param summary 远程直链规则注释；本地导出传 null
 */
@Composable
fun ExportResultDialog(
    uriText: String,
    passphraseType: SourceSharePassphrase.Type?,
    summary: String?,
    onCopy: (String) -> Unit,
    onPassphrase: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val remote = uriText.isAbsUrl()
    val canPassphrase = passphraseType != null && remote && SourceSharePassphrase.canEncode(uriText)
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            BasicText(
                "导出成功",
                style = TextStyle(
                    color = ComponentTokens.textPrimary,
                    fontSize = 16.sp,
                    fontFamily = FontFamily.Serif,
                ),
            )
            if (!summary.isNullOrBlank()) {
                BasicText(
                    summary,
                    style = TextStyle(
                        color = ComponentTokens.textTertiary,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.SansSerif,
                    ),
                )
            }
            BasicText(
                uriText,
                style = TextStyle(
                    color = ComponentTokens.textSecondary,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Serif,
                    lineHeight = 18.sp,
                ),
            )
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                InkButton("复制链接", { onCopy(uriText) }, variant = InkButtonVariant.SECONDARY)
                if (canPassphrase) {
                    Spacer(Modifier.width(8.dp))
                    InkButton("口令", { onPassphrase(uriText) }, variant = InkButtonVariant.SECONDARY)
                }
            }
        }
    }
}
