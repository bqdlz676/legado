package io.legado.app.ui.book.read

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.dialog.DialogCheckRow
import io.legado.app.ui.components.dialog.DialogPanel
import io.legado.app.ui.components.dialog.DialogSectionLabel

/**
 * 高亮样式面板（对应旧 `dialog_highlight_style.xml`，阅读域样式族）。
 *
 * 旧链路口径（HighlightStyleDialog.kt）：
 * - 预设色横向排列，点选整组套用；
 * - 通道列：底色 / 字色 / 粗体 / 斜体 / 下划线 / 删除线 / 框线 / 着重号 / 阴影，
 *   每行勾选启停、色板取色、附加标签（形状 / 线型 / 阴影值）循环切换、调校入口；
 * - 底部：字体选择行、字号行、左右内边距行、保留字距勾选、字距行。
 *
 * 样式实体、颜色选择器、阴影 / 下划线子弹窗、字体选择弹窗全部归宿主；本组件只收纯展示状态与
 * 回调 lambda，不持 Context / VM / SP / DAO / 位图。视觉：磨砂毛玻璃底 + 暖金描边复用
 * [DialogPanel]，行内触感走墨触无涟漪；弹簧档位取组件库对话弹簧。
 */

/** 通道行快照。 */
data class HighlightChannelUi(
    val id: Int,
    val label: String,
    val enabled: Boolean,
    /** 色板 ARGB；null 表示该通道无颜色（粗体 / 斜体），不渲染色板。 */
    val swatchColor: Long?,
    /** 附加标签（形状 / 线型 / 阴影值）；null 不渲染。 */
    val extra: String?,
    /** 调校标签（下划线线型 / 药丸内边距）；null 不渲染。 */
    val tuneLabel: String?,
)

/** 面板快照。 */
data class HighlightStyleState(
    val presets: List<Long>,
    val channels: List<HighlightChannelUi>,
    val fontLabel: String,
    val fontSizeLabel: String,
    val letterSpacingLabel: String,
    val paddingLabel: String,
    val reserveSpace: Boolean,
    val reserveSpaceEnabled: Boolean,
)

/**
 * @param state 面板快照。
 * @param onPreset 点选预设色（回传预设序号）。
 * @param onToggleChannel 通道勾选启停。
 * @param onPickChannelColor 点色板取色。
 * @param onCycleExtra 点附加标签循环切换下一档。
 * @param onTuneChannel 点调校入口。
 * @param onSelectFont 打开字体选择。
 * @param onFontSize 打开字号调校。
 * @param onLetterSpacing 打开字距调校。
 * @param onPadding 打开内边距调校。
 * @param onReserveSpace 「保留字距」勾选变化。
 */
@Composable
fun HighlightStylePanel(
    state: HighlightStyleState,
    onPreset: (Int) -> Unit,
    onToggleChannel: (Int, Boolean) -> Unit,
    onPickChannelColor: (Int) -> Unit,
    onCycleExtra: (Int) -> Unit,
    onTuneChannel: (Int) -> Unit,
    onSelectFont: () -> Unit,
    onFontSize: () -> Unit,
    onLetterSpacing: () -> Unit,
    onPadding: () -> Unit,
    onReserveSpace: (Boolean) -> Unit,
) {
    DialogPanel {
        DialogSectionLabel("Presets")

        // 预设色板
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            state.presets.forEachIndexed { index, color ->
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(color))
                        .clickable { onPreset(index) },
                    contentAlignment = Alignment.Center,
                ) {
                    androidx.compose.foundation.text.BasicText(
                        "●",
                        style = TextStyle(
                            color = ComponentTokens.bgPage,
                            fontSize = 16.sp,
                        ),
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        // 通道列
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            state.channels.forEach { channel ->
                ChannelRow(
                    channel = channel,
                    onToggle = { onToggleChannel(channel.id, it) },
                    onPickColor = { onPickChannelColor(channel.id) },
                    onCycleExtra = { onCycleExtra(channel.id) },
                    onTune = { onTuneChannel(channel.id) },
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        // 字体 / 字号 / 内边距 / 保留字距 / 字距
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            SettingEntryRow(label = "Font", value = state.fontLabel, onClick = onSelectFont)
            SettingEntryRow(label = "Text size", value = state.fontSizeLabel, onClick = onFontSize)
            SettingEntryRow(label = "Padding", value = state.paddingLabel, onClick = onPadding)
            DialogCheckRow(
                label = "Reserve text space",
                checked = state.reserveSpace,
                enabled = state.reserveSpaceEnabled,
                onCheckedChange = onReserveSpace,
            )
            SettingEntryRow(
                label = "Letter spacing",
                value = state.letterSpacingLabel,
                onClick = onLetterSpacing,
            )
        }
    }
}

@Composable
private fun ChannelRow(
    channel: HighlightChannelUi,
    onToggle: (Boolean) -> Unit,
    onPickColor: () -> Unit,
    onCycleExtra: () -> Unit,
    onTune: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ComponentTokens.bubbleRadius))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        DialogCheckRow(
            label = channel.label,
            checked = channel.enabled,
            onCheckedChange = onToggle,
            modifier = Modifier.weight(1f),
        )
        if (!channel.extra.isNullOrBlank()) {
            EntryTag(text = channel.extra, onClick = onCycleExtra)
        }
        if (!channel.tuneLabel.isNullOrBlank()) {
            EntryTag(text = channel.tuneLabel, onClick = onTune)
        }
        if (channel.swatchColor != null) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(channel.swatchColor))
                    .clickable(onClick = onPickColor),
            )
        }
    }
}

@Composable
private fun EntryTag(text: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(ComponentTokens.bubbleRadius))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
    ) {
        androidx.compose.foundation.text.BasicText(
            text,
            style = TextStyle(
                color = ComponentTokens.textAccent,
                fontSize = 13.sp,
                fontFamily = InkFonts.composeSansFamily,
            ),
        )
    }
}

@Composable
private fun SettingEntryRow(label: String, value: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ComponentTokens.bubbleRadius))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        androidx.compose.foundation.text.BasicText(
            label,
            modifier = Modifier.weight(1f),
            style = TextStyle(
                color = ComponentTokens.textPrimary,
                fontSize = 15.sp,
                fontFamily = InkFonts.composeFamily,
            ),
        )
        androidx.compose.foundation.text.BasicText(
            value,
            style = TextStyle(
                color = ComponentTokens.textSecondary,
                fontSize = 14.sp,
                fontFamily = InkFonts.composeSansFamily,
            ),
        )
    }
}
