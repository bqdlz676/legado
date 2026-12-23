package io.legado.app.ui.book.read.config

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.contract.ComponentSystemParams
import io.legado.app.ui.components.dialog.DialogCheckRow
import io.legado.app.ui.components.dialog.DialogHeader
import io.legado.app.ui.components.dialog.DialogPanel
import io.legado.app.ui.components.dialog.DialogSliderRow

/**
 * 朗读控制面板 Compose 行组件（对应旧 `dialog_read_aloud.xml` / `ReadAloudDialog.kt`）。
 *
 * 旧链路口径逐条保留：
 * - 引擎行：当前引擎名 + 下拉箭头，点选切换朗读引擎（旧 ll_engine → SpeakEngineDialog）；
 * - 传输行：上一章 / 上一句 / 播放暂停 / 停止 / 下一句 / 下一章；
 * - 定时行：0..180 分钟滑杆 + 定时标签（标签点开定时章节/分钟选择）；
 * - 语速行：跟随系统开关 + 0..45 档位滑杆 + 减 / 增按钮，现值实时回显；
 * - 底部入口：目录 / 主菜单 / 后台 / 设置。
 *
 * 〔职责边界〕本组件只收纯展示状态 [ReadAloudState]、文案 [ReadAloudLabels] 与动作回调
 * [ReadAloudActions]，不持 Context / VM / SP / DAO；参数落库与即时生效由宿主 Fragment 调
 * 既有 `ReadAloud` 模型接口 / `AppConfig` setter 完成。
 *
 * 〔视觉口径〕磨砂毛玻璃背板复用 [DialogPanel] 既有 FrostPanel 原语；色值只取
 * [ComponentTokens] 静态 token，行内不写裸 hex；触达区 ≥ [ComponentSystemParams.MIN_TOUCH_TARGET_DP]。
 */

/** 面板展示快照：全部字段由宿主从既有服务真值 / 偏好映射，面板内不自持配置状态。 */
data class ReadAloudState(
    /** 朗读中（旧 BaseReadAloudService.pause 取反；true=正在朗读）。 */
    val playing: Boolean,
    /** 当前引擎展示名（旧 tv_engine_name）。 */
    val engineName: String,
    /** 定时分钟数滑杆现值（旧 seek_timer，0..180）。 */
    val timerMinutes: Int,
    /** 定时标签现值（旧 tv_timer：章节停 / 分钟 / 未设置）。 */
    val timerLabel: String,
    /** 语速档位 0..45（旧 seek_tts_speechRate）。 */
    val speechRate: Int,
    /** 语速回显文案（旧 tv_tts_speed_value，(rate+5)/10f）。 */
    val speechRateLabel: String,
    /** 是否跟随系统语速（旧 cb_tts_follow_sys → AppConfig.ttsFlowSys）。 */
    val followSystem: Boolean,
)

/** 面板文案槽：宿主从字符串资源填入，行组件不直接取 Context。 */
data class ReadAloudLabels(
    val playingTitle: String,
    val pausedTitle: String,
    val engineTitle: String,
    val timerTitle: String,
    val timerOpenLabel: String,
    val speedTitle: String,
    val followSystem: String,
    val reduceLabel: String,
    val addLabel: String,
    val prevChapter: String,
    val prevSentence: String,
    val playLabel: String,
    val pauseLabel: String,
    val stopLabel: String,
    val nextSentence: String,
    val nextChapter: String,
    val catalog: String,
    val mainMenu: String,
    val backstage: String,
    val setting: String,
)

/** 面板动作槽；宿主把每个动作接到既有模型接口 / 回调归宿。 */
data class ReadAloudActions(
    /** 切换朗读引擎（旧 ll_engine → SpeakEngineDialog）。 */
    val onPickEngine: () -> Unit,
    val onPrevChapter: () -> Unit,
    val onPrevSentence: () -> Unit,
    val onPlayPause: () -> Unit,
    val onStop: () -> Unit,
    val onNextSentence: () -> Unit,
    val onNextChapter: () -> Unit,
    /** 定时分钟数变化（滑杆松手落点），宿主落 AppConfig.ttsTimer 并调 ReadAloud.setTimer。 */
    val onTimerChange: (Int) -> Unit,
    /** 定时标签点开章节 / 分钟定时选择（旧 tv_timer → SleepTimerDialog）。 */
    val onTimerLabelClick: () -> Unit,
    /** 跟随系统语速开关变化（旧 cb_tts_follow_sys → AppConfig.ttsFlowSys）。 */
    val onFollowSystemChange: (Boolean) -> Unit,
    /** 语速档位变化（滑杆落点），宿主落 AppConfig.ttsSpeechRate 并即时刷新引擎语速。 */
    val onSpeechRateChange: (Int) -> Unit,
    val onSpeechReduce: () -> Unit,
    val onSpeechAdd: () -> Unit,
    val onOpenCatalog: () -> Unit,
    val onOpenMainMenu: () -> Unit,
    val onOpenBackstage: () -> Unit,
    val onOpenSetting: () -> Unit,
    val onDismiss: () -> Unit,
)

@Composable
fun ReadAloudPanel(
    state: ReadAloudState,
    labels: ReadAloudLabels,
    actions: ReadAloudActions,
    modifier: Modifier = Modifier,
) {
    DialogPanel(modifier = modifier) {
        DialogHeader(
            title = if (state.playing) labels.playingTitle else labels.pausedTitle,
            subtitle = state.engineName,
            onClose = actions.onDismiss,
        )

        TransportRow(state, labels, actions)

        // 定时关闭：0..180 分钟滑杆，标签点开定时选择对话框。
        DialogSliderRow(
            title = labels.timerTitle,
            value = state.timerMinutes.coerceIn(0, 180),
            max = 180,
            valueLabel = state.timerLabel,
            onValueChange = actions.onTimerChange,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PanelTextButton(
                text = labels.timerOpenLabel,
                onClick = actions.onTimerLabelClick,
            )
        }

        // 语速：跟随系统开关；非跟随系统时滑杆与减 / 增可用。
        DialogCheckRow(
            label = labels.followSystem,
            checked = state.followSystem,
            onCheckedChange = actions.onFollowSystemChange,
        )
        SpeedRow(state, labels, actions)

        EngineRow(
            engineName = state.engineName,
            title = labels.engineTitle,
            onClick = actions.onPickEngine,
        )

        EntryRow(labels, actions)
    }
}

/** 传输行：上一章 / 上一句 / 播放暂停 / 停止 / 下一句 / 下一章。 */
@Composable
private fun TransportRow(
    state: ReadAloudState,
    labels: ReadAloudLabels,
    actions: ReadAloudActions,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TransportButton(
            glyph = "‹‹",
            label = labels.prevChapter,
            emphasized = false,
            enabled = true,
            onClick = actions.onPrevChapter,
        )
        TransportButton(
            glyph = "‹",
            label = labels.prevSentence,
            emphasized = false,
            enabled = true,
            onClick = actions.onPrevSentence,
        )
        TransportButton(
            glyph = if (state.playing) "❚❚" else "▶",
            label = if (state.playing) labels.pauseLabel else labels.playLabel,
            emphasized = true,
            enabled = true,
            onClick = actions.onPlayPause,
        )
        TransportButton(
            glyph = "■",
            label = labels.stopLabel,
            emphasized = false,
            enabled = true,
            onClick = actions.onStop,
        )
        TransportButton(
            glyph = "›",
            label = labels.nextSentence,
            emphasized = false,
            enabled = true,
            onClick = actions.onNextSentence,
        )
        TransportButton(
            glyph = "››",
            label = labels.nextChapter,
            emphasized = false,
            enabled = true,
            onClick = actions.onNextChapter,
        )
    }
}

/** 语速行：减一档 / 滑杆 / 加一档；跟随系统时滑杆与按钮收口禁用。 */
@Composable
private fun SpeedRow(
    state: ReadAloudState,
    labels: ReadAloudLabels,
    actions: ReadAloudActions,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        TransportButton(
            glyph = "−",
            label = labels.reduceLabel,
            emphasized = false,
            enabled = !state.followSystem,
            onClick = actions.onSpeechReduce,
        )
        Box(Modifier.weight(1f)) {
            DialogSliderRow(
                title = labels.speedTitle,
                value = state.speechRate.coerceIn(0, 45),
                max = 45,
                valueLabel = state.speechRateLabel,
                enabled = !state.followSystem,
                onValueChange = actions.onSpeechRateChange,
            )
        }
        TransportButton(
            glyph = "+",
            label = labels.addLabel,
            emphasized = false,
            enabled = !state.followSystem,
            onClick = actions.onSpeechAdd,
        )
    }
}

/** 引擎行：自绘音符 glyph + 引擎名 + 下拉箭头；整行可点切换引擎。 */
@Composable
private fun EngineRow(
    engineName: String,
    title: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = ComponentSystemParams.MIN_TOUCH_TARGET_DP.dp)
            .clip(RoundedCornerShape(ComponentTokens.bubbleRadius))
            .clickable(onClick = onClick)
            .semantics { role = Role.Button }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        BasicText(
            text = "♪",
            style = TextStyle(
                color = ComponentTokens.textSecondary,
                fontSize = 16.sp,
                fontFamily = InkFonts.composeFamily,
            ),
        )
        BasicText(
            text = engineName,
            modifier = Modifier.weight(1f),
            style = TextStyle(
                color = ComponentTokens.textPrimary,
                fontSize = 14.sp,
                fontFamily = InkFonts.composeFamily,
            ),
        )
        BasicText(
            text = title,
            style = TextStyle(
                color = ComponentTokens.textTertiary,
                fontSize = 12.sp,
                fontFamily = InkFonts.composeSansFamily,
            ),
        )
        BasicText(
            text = "▼",
            style = TextStyle(
                color = ComponentTokens.textSecondary,
                fontSize = 12.sp,
                fontFamily = InkFonts.composeSansFamily,
            ),
        )
    }
}

/** 底部入口行：目录 / 主菜单 / 后台 / 设置。 */
@Composable
private fun EntryRow(
    labels: ReadAloudLabels,
    actions: ReadAloudActions,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        EntryButton("≡", labels.catalog, actions.onOpenCatalog)
        EntryButton("☰", labels.mainMenu, actions.onOpenMainMenu)
        EntryButton("◐", labels.backstage, actions.onOpenBackstage)
        EntryButton("⚙", labels.setting, actions.onOpenSetting)
    }
}

/** 主控 / 步进按钮：墨触无涟漪，按压不挂 Material ripple；强调钮墨底暖金前景。 */
@Composable
private fun TransportButton(
    glyph: String,
    label: String,
    emphasized: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val background = when {
        !enabled -> ComponentTokens.textPrimary.copy(alpha = 0.08f)
        emphasized -> ComponentTokens.textPrimary
        else -> ComponentTokens.bgSurface
    }
    val contentColor = when {
        !enabled -> ComponentTokens.textTertiary
        emphasized -> ComponentTokens.brandGold
        else -> ComponentTokens.textPrimary
    }
    Column(
        modifier = Modifier
            .heightIn(min = ComponentSystemParams.MIN_TOUCH_TARGET_DP.dp)
            .clip(RoundedCornerShape(ComponentTokens.bubbleRadius))
            .background(background)
            .clickable(
                enabled = enabled,
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            )
            .semantics { role = Role.Button }
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        BasicText(
            text = glyph,
            style = TextStyle(
                color = contentColor,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
            ),
        )
        BasicText(
            text = label,
            style = TextStyle(
                color = contentColor,
                fontSize = 11.sp,
                fontFamily = InkFonts.composeSansFamily,
            ),
        )
    }
}

/** 底部入口钮：glyph + 短文案，整行 ≥48dp 触达区。 */
@Composable
private fun EntryButton(
    glyph: String,
    label: String,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .heightIn(min = ComponentSystemParams.MIN_TOUCH_TARGET_DP.dp)
            .clip(RoundedCornerShape(ComponentTokens.bubbleRadius))
            .clickable(onClick = onClick)
            .semantics { role = Role.Button }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        BasicText(
            text = glyph,
            style = TextStyle(
                color = ComponentTokens.textPrimary,
                fontSize = 16.sp,
                fontFamily = InkFonts.composeFamily,
            ),
        )
        BasicText(
            text = label,
            style = TextStyle(
                color = ComponentTokens.textSecondary,
                fontSize = 12.sp,
                fontFamily = InkFonts.composeSansFamily,
            ),
        )
    }
}

/** 纯文本小钮：定时标签等次级入口，无衬底。 */
@Composable
private fun PanelTextButton(
    text: String,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .heightIn(min = ComponentSystemParams.MIN_TOUCH_TARGET_DP.dp)
            .clip(RoundedCornerShape(ComponentTokens.bubbleRadius))
            .clickable(onClick = onClick)
            .semantics { role = Role.Button }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = text,
            style = TextStyle(
                color = ComponentTokens.textSecondary,
                fontSize = 12.sp,
                fontFamily = InkFonts.composeSansFamily,
            ),
        )
    }
}
