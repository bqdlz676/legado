package io.legado.app.ui.book.read.tts

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.audio.TtsBoundaryMessage
import io.legado.app.ui.components.EasternTokens
import kotlin.math.roundToInt

/**
 * 朗读面板件（X74 桥件四）：播放 / 暂停 / 上一句 / 下一句 / 语速步进 + 当前句与剩余时长
 * 展示 + 边界提示横幅。
 *
 * 〔挂载口径〕本件只接收不可变快照 [TtsPanelUiState] 与动作回调 [TtsPanelActions]，不直接
 * 持有引擎桥 / 控制器，不硬挂阅读页；后续壳层在阅读页销毁时把控制器状态映射进本件即可。
 * 阅读页挂载另有单，本件留槽不接线。
 *
 * 〔视觉口径〕绢帛底 + 磨砂毛玻璃面板，暖金描边，墨色正文；色值取 `EasternTokens` 契约四色
 * 及其派生档，面板内不另写裸色值。
 */

/** 面板快照：全部字段由控制器回调映射，面板内不自持状态。 */
data class TtsPanelUiState(
    val playing: Boolean = false,
    /** 当前句序号（从 0 起）；无句段为 -1。 */
    val currentIndex: Int = -1,
    /** 句段总数。 */
    val segmentCount: Int = 0,
    /** 语速倍速，0.5–2.0。 */
    val speed: Float = 1.0f,
    /** 剩余时长估算（毫秒，估算值）。 */
    val remainingMs: Long = 0L,
    /** 边界提示；null 表示无待提示事项。 */
    val issue: TtsBoundaryMessage? = null,
    /** 当前句文本预览（可截断由壳层处理）。 */
    val segmentPreview: String? = null,
    /**
     * 动作总闸：引擎未就绪 / 已失败（无引擎、缺包、超时、初始化失败）时为 false，
     * 播放与语速按钮一并禁用；面板仍展示边界横幅指引。
     */
    val actionsEnabled: Boolean = true,
)

/** 面板动作槽；壳层把动作接到控制器对应方法。 */
data class TtsPanelActions(
    val onPlayPause: () -> Unit,
    val onPrev: () -> Unit,
    val onNext: () -> Unit,
    val onSpeedIncrease: () -> Unit,
    val onSpeedDecrease: () -> Unit,
    /** 句序号跳转；默认空实现，壳层需要句列表点跳时再接。 */
    val onJumpTo: (Int) -> Unit = {},
)

/** 契约四色及其派生档一律转发 [EasternTokens]，面板内不再抄裸色值（与卡片 / 详情 / 设置屏同一色源）。 */
private val Paper = EasternTokens.paper
private val Ink = EasternTokens.ink
private val Gold = EasternTokens.gold
private val Muted = EasternTokens.muted
private val GoldStroke = EasternTokens.goldStroke
private val PaperFrost = EasternTokens.paperFrost
private val InkSoft = EasternTokens.inkSoft

@Composable
fun TtsControlPanel(
    state: TtsPanelUiState,
    actions: TtsPanelActions,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(PaperFrost)
            .border(1.dp, GoldStroke, RoundedCornerShape(16.dp))
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        state.issue?.let { IssueBanner(it) }
        TransportRow(state, actions)
        MetaRow(state)
        SpeedRow(state, actions)
    }
}

/** 边界横幅：标题 + 可操作指引；诊断细节不占主行。 */
@Composable
private fun IssueBanner(message: TtsBoundaryMessage) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Ink.copy(alpha = 0.06f))
            .border(1.dp, GoldStroke, RoundedCornerShape(10.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        BasicText(
            text = message.title,
            style = TextStyle(
                color = Ink,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
            ),
        )
        BasicText(
            text = message.guidance,
            style = TextStyle(color = InkSoft, fontSize = 12.sp, lineHeight = 17.sp),
        )
    }
}

/** 主控行：上一句 / 播放暂停 / 下一句；无句段或引擎未就绪时播放与跳转禁用。 */
@Composable
private fun TransportRow(state: TtsPanelUiState, actions: TtsPanelActions) {
    val hasSegments = state.segmentCount > 0
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GlyphButton(
            label = "上一句",
            enabled = state.actionsEnabled && hasSegments && state.currentIndex > 0,
            onClick = actions.onPrev,
        )
        Box(Modifier.size(12.dp))
        GlyphButton(
            label = if (state.playing) "暂停" else "播放",
            emphasized = true,
            enabled = state.actionsEnabled && hasSegments,
            onClick = actions.onPlayPause,
        )
        Box(Modifier.size(12.dp))
        GlyphButton(
            label = "下一句",
            enabled = state.actionsEnabled && hasSegments && state.currentIndex < state.segmentCount - 1,
            onClick = actions.onNext,
        )
    }
}

/** 信息行：句序 / 总数、剩余估算、当前句预览。 */
@Composable
private fun MetaRow(state: TtsPanelUiState) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(
            text = if (state.segmentCount == 0) {
                "暂无朗读内容"
            } else {
                "句 ${state.currentIndex + 1} / ${state.segmentCount}"
            },
            style = TextStyle(color = Muted, fontSize = 12.sp),
        )
        BasicText(
            text = formatRemaining(state.remainingMs),
            style = TextStyle(color = Muted, fontSize = 12.sp),
        )
    }
    state.segmentPreview?.takeIf { it.isNotBlank() }?.let { preview ->
        BasicText(
            text = preview,
            style = TextStyle(color = InkSoft, fontSize = 13.sp, lineHeight = 18.sp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** 语速行：− / 倍速标签 / +，档位 0.5×–2.0×，步进由壳层控制器收口。 */
@Composable
private fun SpeedRow(state: TtsPanelUiState, actions: TtsPanelActions) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(
            text = "语速",
            style = TextStyle(color = Muted, fontSize = 12.sp),
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            GlyphButton(label = "−", enabled = state.actionsEnabled && state.speed > 0.5f, onClick = actions.onSpeedDecrease)
            Box(Modifier.size(8.dp))
            BasicText(
                text = speedLabel(state.speed),
                style = TextStyle(color = Ink, fontSize = 13.sp, fontWeight = FontWeight.Medium),
            )
            Box(Modifier.size(8.dp))
            GlyphButton(label = "+", enabled = state.actionsEnabled && state.speed < 2.0f, onClick = actions.onSpeedIncrease)
        }
    }
}

/** 自绘圆角按钮；[emphasized] 播放态用墨底金字。 */
@Composable
private fun GlyphButton(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    emphasized: Boolean = false,
) {
    val background = when {
        !enabled -> Ink.copy(alpha = 0.08f)
        emphasized -> Ink
        else -> Paper
    }
    val contentColor = when {
        !enabled -> Muted.copy(alpha = 0.5f)
        emphasized -> Gold
        else -> Ink
    }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(background)
            .border(1.dp, GoldStroke, RoundedCornerShape(10.dp))
            .pointerInput(label) {
                if (enabled) detectTapGestures(onTap = { onClick() })
            }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = label,
            style = TextStyle(color = contentColor, fontSize = 13.sp, fontWeight = FontWeight.Medium),
        )
    }
}

/** 剩余时长估算展示：不足一分钟报秒，否则 M:SS；零值显示「即将读完」。 */
private fun formatRemaining(ms: Long): String {
    if (ms <= 0) return "即将读完"
    val totalSeconds = (ms / 1_000).toInt()
    if (totalSeconds < 60) return "约 ${totalSeconds} 秒"
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "约 $minutes:${seconds.toString().padStart(2, '0')}"
}

/** 语速标签：保留一位小数。 */
private fun speedLabel(speed: Float): String {
    val tenths = (speed * 10).roundToInt()
    return "${tenths / 10}.${tenths % 10}×"
}
