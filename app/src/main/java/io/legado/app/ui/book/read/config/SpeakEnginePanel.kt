package io.legado.app.ui.book.read.config

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.legado.app.data.entities.HttpTTS
import io.legado.app.ui.components.dialog.DialogGhostButton
import io.legado.app.ui.components.dialog.DialogHeader
import io.legado.app.ui.components.dialog.DialogPanel
import io.legado.app.ui.components.dialog.DialogRadioOption
import io.legado.app.ui.components.dialog.DialogPrimaryButton

/**
 * 朗读引擎选择面板（Compose 承接件，对应旧 `SpeakEngineDialog.kt`）。
 *
 * 旧链路口径：系统默认 + 系统 TTS 引擎 + 本地库 HttpTTS 条目单选；选中结果对「本书」落
 * `ReadBook.book.ttsEngine`、对「通用」落 `AppConfig.ttsEngine`；HttpTTS 条目可新增 /
 * 编辑 / 删除 / 本地导入 / 网络导入 / 导出单条 / 导出全部 / 清缓存；有登录能力的条目选中
 * 或长按跳转 `SourceLoginActivity`。
 *
 * 本面板只收纯展示状态与回调 lambda，不持 Context / ViewModel / SP / DAO / 位图；
 * 系统引擎枚举、HttpTTS 列表采集、落盘与登录跳转全部归壳层 `SpeakEngineDialog`。
 */

/** 引擎条目快照。[httpTts] 为 null 时表示系统默认 / 系统引擎条目。 */
data class SpeakEngineEntry(
    val key: String,
    val label: String,
    val httpTts: HttpTTS? = null,
)

@Composable
fun SpeakEnginePanel(
    title: String,
    entries: List<SpeakEngineEntry>,
    selectedKey: String,
    onSelect: (SpeakEngineEntry) -> Unit,
    onAdd: () -> Unit,
    onEdit: (HttpTTS) -> Unit,
    onDelete: (HttpTTS) -> Unit,
    onImportLocal: () -> Unit,
    onImportOnline: () -> Unit,
    onExportAll: () -> Unit,
    onExportOne: (HttpTTS) -> Unit,
    onClearCache: () -> Unit,
    onPickBook: () -> Unit,
    onPickGeneral: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // 发音人列表自带纵向滚动：关闭面板外壳滚动，避免同轴嵌套滚动在测量期抛无限高约束异常。
    DialogPanel(modifier = modifier, scrollable = false) {
        DialogHeader(title = title, onClose = onDismiss)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            DialogGhostButton(text = "新增", onClick = onAdd)
            DialogGhostButton(text = "本地导入", onClick = onImportLocal)
            DialogGhostButton(text = "网络导入", onClick = onImportOnline)
            DialogGhostButton(text = "导出全部", onClick = onExportAll)
            DialogGhostButton(text = "清缓存", onClick = onClearCache)
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            entries.forEach { entry ->
                val httpTts = entry.httpTts
                if (httpTts == null) {
                    DialogRadioOption(
                        label = entry.label,
                        selected = entry.key == selectedKey,
                        onClick = { onSelect(entry) },
                    )
                } else {
                    DialogRadioOption(
                        label = entry.label,
                        selected = entry.key == selectedKey,
                        onClick = { onSelect(entry) },
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(start = 32.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        DialogGhostButton(text = "编辑", onClick = { onEdit(httpTts) })
                        DialogGhostButton(text = "导出", onClick = { onExportOne(httpTts) })
                        DialogGhostButton(
                            text = "删除",
                            onClick = { onDelete(httpTts) },
                            danger = true,
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        ) {
            DialogGhostButton(text = "取消", onClick = onDismiss)
            DialogGhostButton(text = "本书", onClick = onPickBook)
            DialogPrimaryButton(text = "通用", onClick = onPickGeneral)
        }
    }
}
