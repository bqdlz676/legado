package io.legado.app.ui.book.read.tts

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.audio.TtsBoundaryMessage
import io.legado.app.audio.focus.FocusScenario
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.frostGlass
import io.legado.app.ui.components.motion.InkMotion
import io.legado.app.ui.components.rememberSpringEnter
import io.legado.app.ui.components.springEnter
import io.legado.app.ui2.skin.compose.LocalSkin
import kotlin.math.roundToInt

/**
 * 朗读面板件（X74 桥件四）：播放 / 暂停 / 上一句 / 下一句 / 语速步进 + 当前句与剩余时长
 * 展示 + 边界提示横幅。
 *
 * 〔挂载口径〕本件只接收不可变快照 [TtsPanelUiState] 与动作回调 [TtsPanelActions]，不直接
 * 持有引擎桥 / 控制器，不硬挂阅读页；后续壳层在阅读页销毁时把控制器状态映射进本件即可。
 * 阅读页挂载另有单，本件留槽不接线。
 *
 * 〔视觉口径〕磨砂毛玻璃面板 + 暖金细线描边 + 墨色正文；色值只取 [ComponentTokens] 静态
 * token 与 `LocalSkin.current.palette` 皮肤槽，面板内不另写裸色值 / 内联十六进制色码。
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
    /** 听文字 → 转文字链路文案（朗读中 / 文字阅读 / 不可用兜底）；null 不展示。 */
    val listenLabel: String? = null,
    /** 多轨上限提示；未触上限为 null。 */
    val trackOverflowHint: String? = null,
    /** 驾驶态隐私遮罩文案；非驾驶态为 null。 */
    val driveMaskedTitle: String? = null,
    /** 专注态摘要文案；未进入专注为 null。 */
    val focusSummary: String? = null,
    /** 专注场景目录；选择面板展开时由壳层传入。 */
    val focusScenarios: List<FocusScenario> = emptyList(),
    /** 专注选择面板是否展开。 */
    val focusPickerOpen: Boolean = false,
    /** 专注计时进行中；节拍驱动按此状态收口。 */
    val focusRunning: Boolean = false,
    /** 驾驶退出确认卡片是否可见。 */
    val driveExitConfirm: Boolean = false,
    /** 试听入口是否可用；引擎不可用时为 false。 */
    val previewEnabled: Boolean = true,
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
    /** 试听一句：换语速 / 音色前试播当前句，不改阅读位置。 */
    val onPreview: () -> Unit = {},
    /** 驾驶模式进出切换。 */
    val onDriveToggle: () -> Unit = {},
    /** 专注结束确认；取消继续由壳层会话态收口。 */
    val onFocusEnd: () -> Unit = {},
    /** 选择专注场景；转发控制器 `choose`。 */
    val onFocusPick: (FocusScenario) -> Unit = {},
    /** 展开 / 收起专注场景选择面板。 */
    val onFocusPickerToggle: () -> Unit = {},
    /** 开始专注计时；转发控制器 `start`。 */
    val onFocusStart: () -> Unit = {},
    /** 驾驶退出确认：恢复进入前进度并解除遮罩。 */
    val onDriveExitConfirm: () -> Unit = {},
    /** 驾驶退出取消：留在驾驶态，进度与遮罩不变。 */
    val onDriveExitCancel: () -> Unit = {},
)

@Composable
fun TtsControlPanel(
    state: TtsPanelUiState,
    actions: TtsPanelActions,
    modifier: Modifier = Modifier,
) {
    // 颜色一律走当前皮肤色板：未提供 skin 时 LocalSkin 回落默认绢帛墨金，面板内不钉死浅色值。
    val palette = LocalSkin.current.palette
    // 面板进场：本件是常驻覆盖面板，入场进度恒为 1；起落大行程取 sheet 弹簧档
    // （[InkMotion.sheetSpring]），透明度 / 微缩放 / 上浮位移由 springEnter 层派生，不在屏内另写曲线。
    val enter = rememberSpringEnter(visible = true, spec = InkMotion.sheetSpring<Float>())

    Column(
        modifier = modifier
            .springEnter(enter)
            .clip(RoundedCornerShape(ComponentTokens.cardRadius))
            // X56 面板磨砂：真实层模糊（frostGlass 统一档）+ 表面色 0.72 保底 tint，与阅读底栏同口径；
            // 适用条件：常驻朗读面板背板，不承担弹窗遮罩（遮罩另走 bgOverlay/scrim 槽）。
            .frostGlass(shape = RoundedCornerShape(ComponentTokens.cardRadius))
            .background(ComponentTokens.bgSurface.copy(alpha = 0.72f))
            // 描边宽走组件库 borderWidth（1dp）；暖金细线取皮肤 strokeHairline 槽，与底栏描边同槽，
            // 不另立金 / 墨第二套描边值。
            .border(
                ComponentTokens.borderWidth,
                Color(palette.strokeHairline),
                RoundedCornerShape(ComponentTokens.cardRadius),
            )
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        state.issue?.let { IssueBanner(it) }
        TtsAuxHints(state)
        TransportRow(state, actions)
        MetaRow(state)
        SpeedRow(state, actions)
        TtsModeRow(state, actions)
        if (state.focusPickerOpen) {
            FocusScenarioPanel(
                scenarios = state.focusScenarios,
                onPick = actions.onFocusPick,
                onFocusStart = actions.onFocusStart,
            )
        }
    }
}

/** 边界横幅：标题 + 可操作指引；诊断细节不占主行。 */
@Composable
private fun IssueBanner(message: TtsBoundaryMessage) {
    val palette = LocalSkin.current.palette
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ComponentTokens.tagRadius))
            // 横幅浅衬：主字色 6% 淡墨底，与原 ink@6% 同透明度；适用条件：提示横幅内衬，不铺实心底块。
            .background(ComponentTokens.textPrimary.copy(alpha = 0.06f))
            .border(
                ComponentTokens.borderWidth,
                Color(palette.strokeHairline),
                RoundedCornerShape(ComponentTokens.tagRadius),
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        BasicText(
            text = message.title,
            style = TextStyle(
                // 横幅标题取主字档 textPrimary；适用条件：提示首行短标题，不加粗到强调色。
                color = ComponentTokens.textPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
            ),
        )
        BasicText(
            text = message.guidance,
            style = TextStyle(
                // 指引文案取次级字档 textSecondary；适用条件：标题之下的操作指引，比主标题弱一阶。
                color = ComponentTokens.textSecondary,
                fontSize = 12.sp,
                lineHeight = 17.sp,
            ),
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
                // 空态兜底：无句段时落「暂无朗读内容」，不渲染句序分母；适用条件：segmentCount == 0。
                "暂无朗读内容"
            } else {
                "句 ${state.currentIndex + 1} / ${state.segmentCount}"
            },
            style = TextStyle(
                // 句序 / 总数属辅助元信息，取三级字档 textTertiary；适用条件：信息行内计数文案。
                color = ComponentTokens.textTertiary,
                fontSize = 12.sp,
            ),
        )
        BasicText(
            text = formatRemaining(state.remainingMs),
            style = TextStyle(
                // 剩余时长同属辅助元信息，取三级字档 textTertiary；零值文案由 formatRemaining 兜底。
                color = ComponentTokens.textTertiary,
                fontSize = 12.sp,
            ),
        )
    }
    state.segmentPreview?.takeIf { it.isNotBlank() }?.let { preview ->
        BasicText(
            text = preview,
            style = TextStyle(
                // 当前句预览属次级正文，取二级字档 textSecondary；适用条件：横幅 / 信息行之下的句段预览。
                color = ComponentTokens.textSecondary,
                fontSize = 13.sp,
                lineHeight = 18.sp,
            ),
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
            style = TextStyle(
                // 行标题属辅助标注，取三级字档 textTertiary；适用条件：语速行左侧标签，不与倍速数值同级。
                color = ComponentTokens.textTertiary,
                fontSize = 12.sp,
            ),
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            GlyphButton(label = "−", enabled = state.actionsEnabled && state.speed > 0.5f, onClick = actions.onSpeedDecrease)
            Box(Modifier.size(8.dp))
            BasicText(
                text = speedLabel(state.speed),
                style = TextStyle(
                    // 倍速数值是本行主信息，取主字档 textPrimary；适用条件：− / + 之间的当前档位读数。
                    color = ComponentTokens.textPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                ),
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
    val palette = LocalSkin.current.palette
    // 墨触手势源：不挂 Material ripple（indication = null）；按压快照只驱动微缩与泛色两层反馈。
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    // 按下微缩：走 [InkMotion.pressSpring] 近临界阻尼，小行程回正不晃；适用条件：按钮形状反馈。
    // 泛色透明度不走本弹簧（弹簧过冲会让朱砂泛色一闪一闪），透明度另走 pressFadeTween。
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.97f else 1f,
        animationSpec = InkMotion.pressSpring(),
        label = "ttsGlyphPress",
    )
    // 按下泛色：朱砂 16% 覆盖层，透明度走 [InkMotion.pressFadeTween] 120ms 微过渡；
    // 适用条件：按压浸染；本件为常驻面板无指针 hover 场景，悬浮档不取值。
    val overlayAlpha by animateFloatAsState(
        targetValue = if (pressed && enabled) {
            ComponentTokens.accentOverlay(pressed = true, hovered = false)
        } else {
            0f
        },
        animationSpec = InkMotion.pressFadeTween(),
        label = "ttsGlyphOverlay",
    )

    val background = when {
        // 禁用衬底：主字色 8% 淡底，与原 ink@8% 禁用底同透明度；适用条件：动作总闸关闭或无句段时的按钮衬底。
        !enabled -> ComponentTokens.textPrimary.copy(alpha = 0.08f)
        // 强调播放钮：实心底取主字墨色 token；适用条件：唯一主操作「播放 / 暂停」。
        emphasized -> ComponentTokens.textPrimary
        // 次阶钮：表面色 token 衬底；适用条件：上一句 / 下一句 / 语速 −/+。
        else -> ComponentTokens.bgSurface
    }
    val contentColor = when {
        // 禁用文案取三级弱化档 textTertiary，与 InkButton 禁用态同口径；不再叠 50% 旧透明白。
        !enabled -> ComponentTokens.textTertiary
        // 墨底上的暖金前景取品牌金 token；适用条件：深墨底上的金字，浅底金字另取 brandGoldDeep。
        emphasized -> ComponentTokens.brandGold
        else -> ComponentTokens.textPrimary
    }
    Box(
        modifier = Modifier
            .graphicsLayer(scaleX = scale, scaleY = scale)
            .clip(RoundedCornerShape(ComponentTokens.tagRadius))
            .background(background)
            .border(
                ComponentTokens.borderWidth,
                Color(palette.strokeHairline),
                RoundedCornerShape(ComponentTokens.tagRadius),
            )
            .clickable(
                enabled = enabled,
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        // 朱砂泛色覆盖层：压在容器之上、文案之下；alpha 为 0 时不占层。
        if (overlayAlpha > 0f) {
            Box(
                Modifier
                    .matchParentSize()
                    .background(ComponentTokens.textAccent.copy(alpha = overlayAlpha)),
            )
        }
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
