package io.legado.app.ui.config.sound

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.help.audio.sound.InkSoundPool
import io.legado.app.help.audio.sound.SoundAssetStatus
import io.legado.app.help.audio.sound.SoundMode
import io.legado.app.help.audio.sound.SoundPanelRowView
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkButton
import io.legado.app.ui.components.InkButtonVariant
import io.legado.app.ui.components.InkEmptyState
import io.legado.app.ui.components.InkSwitch

/**
 * 音效面板宿主：设置页「音效反馈」注册行点击后挂起。
 *
 * 面板口径：
 *  - 三态镜像行：循环 🔊 全响 → 🔈 仅音效 → 🔇 全静，落盘后回写全局控制器（与阅读底栏同源）；
 *  - 逐条行：标题 / 规格描述 / 资产状态徽标（在位 · 缺失 · 无声）、逐条开关、试听按钮；
 *  - 试听经视图模型端口交全局 [InkSoundPool]，面板不直接持有 SoundPool；缺失 / 无声 / 关闭条目试听不发声；
 *  - 注册表为空落 [InkEmptyState] 空态兜底，不留白页。
 */
@Composable
fun SoundPanelHost(onBack: () -> Unit) {
    val model = rememberSoundPanelModel()
    // 开关 / 三态落盘后经 version 触发重组重读；状态源仍在持久化层，面板不持第二份布尔。
    var version by remember { mutableStateOf(0) }
    val rows = remember(version) { model.rows() }
    val mode = remember(version) { model.mode() }

    // 系统返回键：先关面板槽位（onBack 由设置页宿主清槽位），回到分组列表；
    // 分组列表层再返回交主壳 BackHandler 收口，面板不直接退壳。
    BackHandler { onBack() }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
    ) {
        BasicText(
            text = SoundPanelRoute.SOUND_SETTINGS.title,
            style = TextStyle(color = ComponentTokens.textPrimary, fontSize = 18.sp),
        )
        Spacer(Modifier.height(4.dp))
        BasicText(
            text = SoundPanelRoute.SOUND_SETTINGS.summary,
            style = TextStyle(color = ComponentTokens.textSecondary, fontSize = 13.sp),
        )
        Spacer(Modifier.height(12.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                BasicText(
                    text = "全局三态",
                    style = TextStyle(color = ComponentTokens.textPrimary, fontSize = 14.sp),
                )
                BasicText(
                    text = "🔊 全响 / 🔈 仅音效 / 🔇 全静；与阅读底栏双向同步",
                    style = TextStyle(color = ComponentTokens.textSecondary, fontSize = 12.sp),
                )
            }
            InkButton(
                text = mode.label,
                variant = InkButtonVariant.SECONDARY,
                onClick = {
                    val next = mode.next()
                    model.setMode(next)
                    InkSoundPool.syncMode(next)
                    version++
                },
            )
        }

        Spacer(Modifier.height(8.dp))
        BasicText(
            text = "缺失资产 ${model.missingCount()} 项",
            style = TextStyle(color = ComponentTokens.textTertiary, fontSize = 12.sp),
        )
        Spacer(Modifier.height(12.dp))

        if (model.isEmpty()) {
            InkEmptyState(message = "暂无音效条目", compact = true)
        } else {
            rows.forEach { row ->
                SoundPanelRow(
                    row = row,
                    onToggle = { enabled ->
                        model.toggle(row.key, enabled)
                        version++
                    },
                    onPreview = { model.preview(row.key) },
                )
                Spacer(Modifier.height(8.dp))
            }
        }

        Spacer(Modifier.height(16.dp))
        InkButton(
            text = "返回",
            onClick = onBack,
            modifier = Modifier.fillMaxWidth(),
            variant = InkButtonVariant.GHOST,
        )
    }
}

/** 逐条音效行：左侧标题 / 描述 / 状态徽标，右侧试听按钮 + 开关。 */
@Composable
private fun SoundPanelRow(
    row: SoundPanelRowView,
    onToggle: (Boolean) -> Unit,
    onPreview: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.weight(1f)) {
            BasicText(
                text = row.title,
                style = TextStyle(color = ComponentTokens.textPrimary, fontSize = 14.sp),
            )
            BasicText(
                text = row.summary,
                style = TextStyle(color = ComponentTokens.textSecondary, fontSize = 12.sp),
            )
            BasicText(
                text = statusLabel(row.status),
                style = TextStyle(color = ComponentTokens.textTertiary, fontSize = 12.sp),
            )
        }
        InkButton(
            text = "试听",
            variant = InkButtonVariant.GHOST,
            enabled = row.previewable,
            onClick = onPreview,
        )
        Spacer(Modifier.width(8.dp))
        InkSwitch(
            checked = row.enabled,
            onToggle = onToggle,
            enabled = row.status != SoundAssetStatus.SILENT,
        )
    }
}

/** 资产状态徽标文案；缺失 / 无声项不进试听。 */
private fun statusLabel(status: SoundAssetStatus): String = when (status) {
    SoundAssetStatus.PRESENT -> "在位"
    SoundAssetStatus.MISSING -> "缺失"
    SoundAssetStatus.SILENT -> "无声"
}

/** 三态循环：全响 → 仅音效 → 全静 → 全响（切片-23:36）。 */
private fun SoundMode.next(): SoundMode = when (this) {
    SoundMode.ALL_ON -> SoundMode.SOUND_ONLY
    SoundMode.SOUND_ONLY -> SoundMode.MUTED
    SoundMode.MUTED -> SoundMode.ALL_ON
}
