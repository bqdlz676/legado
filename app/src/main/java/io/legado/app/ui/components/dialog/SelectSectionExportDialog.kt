package io.legado.app.ui.components.dialog

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.components.ComponentTokens

/**
 * 导出章节范围弹窗（旧 `dialog_select_section_export` / `CacheActivity.configExportSection` 重写）。
 *
 * 旧宿主行为对照：
 * - 两档单选：导出全部 / 自定义导出；选自定义后文件名、分册大小、章节范围才可编辑，选全部置灰；
 * - 文件名字段尾随「执行脚本」入口（旧 endIcon play），解析结果回显在辅助文案位；
 * - 章节范围格式 `1-5,8,10-18`；分册大小为数字；范围合法性校验由宿主导出服务负责。
 *
 * 形参纪律：只收表单快照与回调；不接 DAO / Context / SP。
 */

/** 导出档位。 */
enum class ExportMode { ALL, CUSTOM }

/** 导出范围状态快照。 */
data class SelectSectionExportState(
    val mode: ExportMode,
    val filename: String,
    val episodeSize: String,
    val scope: String,
    val filenameHint: String,
)

/**
 * @param onModeChange 导出档位变更
 * @param onFilenameChange 文件名变更
 * @param onSizeChange 分册大小变更
 * @param onScopeChange 章节范围变更
 * @param onRunFilenameScript 执行文件名脚本（旧尾随播放图标）
 * @param onConfirm 确认导出
 * @param onDismiss 关闭弹窗
 */
@Composable
fun SelectSectionExportDialog(
    state: SelectSectionExportState,
    onModeChange: (ExportMode) -> Unit,
    onFilenameChange: (String) -> Unit,
    onSizeChange: (String) -> Unit,
    onScopeChange: (String) -> Unit,
    onRunFilenameScript: () -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val custom = state.mode == ExportMode.CUSTOM
    DialogPanel {
        DialogHeader(title = "导出章节", onClose = onDismiss)

        Column(
            modifier = Modifier
                // H-14：表单较长时纵向滚动并设高度上限，短屏 / 大字档下字段与底部按钮不被裁切挤出屏。
                .heightIn(max = 360.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            DialogRadioOption(
                label = "导出全部",
                selected = !custom,
                onClick = { onModeChange(ExportMode.ALL) },
            )
            DialogRadioOption(
                label = "自定义导出",
                selected = custom,
                onClick = { onModeChange(ExportMode.CUSTOM) },
            )

            DialogTextField(
                hint = "文件名",
                value = state.filename,
                onValueChange = onFilenameChange,
                label = "书名（变量：name, author, epubIndex）",
                enabled = custom,
                singleLine = true,
                trailing = {
                    DialogGhostButton("执行", onClick = onRunFilenameScript)
                },
                modifier = Modifier.fillMaxWidth(),
            )
            if (state.filenameHint.isNotBlank()) {
                BasicText(
                    state.filenameHint,
                    style = TextStyle(
                        color = ComponentTokens.textSecondary,
                        fontSize = 12.sp,
                    ),
                )
            }
            DialogTextField(
                hint = "1",
                value = state.episodeSize,
                onValueChange = onSizeChange,
                label = "分册大小",
                enabled = custom,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(),
            )
            DialogTextField(
                hint = "1-5,8,10-18",
                value = state.scope,
                onValueChange = onScopeChange,
                label = "章节范围",
                enabled = custom,
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        DialogFooter(
            primaryLabel = "导出",
            onPrimary = onConfirm,
            secondaryLabel = "取消",
            onSecondary = onDismiss,
        )
    }
}
