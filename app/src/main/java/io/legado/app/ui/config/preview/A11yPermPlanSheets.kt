package io.legado.app.ui.config.preview

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.core.a11y.deepen.touch.TouchTarget
import io.legado.app.core.a11y.deepen.touch.TouchVerdict
import io.legado.app.core.host.permplan.ask.AskDecision
import io.legado.app.core.host.permplan.ask.AskTiming
import io.legado.app.core.host.permplan.ask.PermKind
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkBottomSheet
import io.legado.app.ui.components.InkButton
import io.legado.app.ui.components.InkButtonVariant
import io.legado.app.ui.config.settings.BasicText

/**
 * 无障碍与权限计划域两个查看型面板（适配检查 / 申请计划）。
 *
 * 面板内状态全部由对应桥接委托 core Host 产出；本文件只做参数收集与结果上屏，
 * 不就地复制可读性、触达、时机裁决与降级规则。面板不接既有朗读 / 大字 / 权限链路。
 */

// ────────────────────────────────────────────────────────────────────────────
// 入口 1：无障碍适配检查面板（core `a11y`：ReadabilityGuard + TouchTargetValidator）
// ────────────────────────────────────────────────────────────────────────────

@Composable
fun A11yCheckPreviewSheet(visible: Boolean, onDismiss: () -> Unit) {
    val bridge = remember { A11yCheckPreviewBridge() }

    var readAloud by remember { mutableStateOf(false) }
    var largeText by remember { mutableStateOf(false) }
    var highContrast by remember { mutableStateOf(false) }
    var reduceMotion by remember { mutableStateOf(false) }

    var sizeIndex by remember { mutableStateOf(1) }
    var spacingIndex by remember { mutableStateOf(1) }
    var pairIndex by remember { mutableStateOf(0) }
    var densityIndex by remember { mutableStateOf(1) }

    var readabilityView by remember { mutableStateOf(bridge.snapshot().readability) }
    var touchView by remember { mutableStateOf(bridge.snapshot().touch) }

    InkBottomSheet(visible = visible, onDismiss = onDismiss, title = "无障碍适配检查") {
        Column(
            Modifier
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PrefToggle("朗读", readAloud, Modifier.weight(1f)) {
                    readAloud = !readAloud
                    pushPrefs(bridge, readAloud, largeText, highContrast, reduceMotion)
                }
                PrefToggle("大字", largeText, Modifier.weight(1f)) {
                    largeText = !largeText
                    pushPrefs(bridge, readAloud, largeText, highContrast, reduceMotion)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PrefToggle("高对比", highContrast, Modifier.weight(1f)) {
                    highContrast = !highContrast
                    pushPrefs(bridge, readAloud, largeText, highContrast, reduceMotion)
                }
                PrefToggle("减少动效", reduceMotion, Modifier.weight(1f)) {
                    reduceMotion = !reduceMotion
                    pushPrefs(bridge, readAloud, largeText, highContrast, reduceMotion)
                }
            }

            val prefs = bridge.snapshot().prefs
            PreviewRow(
                "偏好快照",
                "朗读：${boolText(prefs.readAloud)} · 大字：${boolText(prefs.largeText)} · " +
                    "高对比：${boolText(prefs.highContrast)} · 减少动效：${boolText(prefs.reduceMotion)}",
            )
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                InkButton(
                    "字号 ${TEXT_SIZES[sizeIndex]}sp",
                    variant = InkButtonVariant.SECONDARY,
                    modifier = Modifier.weight(1f),
                ) {
                    sizeIndex = (sizeIndex + 1) % TEXT_SIZES.size
                }
                InkButton(
                    "行距 ${LINE_SPACING[spacingIndex]}",
                    variant = InkButtonVariant.SECONDARY,
                    modifier = Modifier.weight(1f),
                ) {
                    spacingIndex = (spacingIndex + 1) % LINE_SPACING.size
                }
                InkButton(
                    COLOR_PAIRS[pairIndex].label,
                    variant = InkButtonVariant.SECONDARY,
                    modifier = Modifier.weight(1f),
                ) {
                    pairIndex = (pairIndex + 1) % COLOR_PAIRS.size
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                InkButton("评估字号 / 对比度", modifier = Modifier.weight(1f)) {
                    val pair = COLOR_PAIRS[pairIndex]
                    readabilityView = bridge.evaluateReadability(
                        textSizeSp = TEXT_SIZES[sizeIndex],
                        lineSpacing = LINE_SPACING[spacingIndex],
                        foreground = pair.foreground,
                        background = pair.background,
                    ).readability
                }
                InkButton(
                    "复位",
                    variant = InkButtonVariant.SECONDARY,
                    modifier = Modifier.weight(1f),
                ) {
                    bridge.reset()
                    readAloud = false
                    largeText = false
                    highContrast = false
                    reduceMotion = false
                    readabilityView = null
                    touchView = null
                }
            }
            Spacer(Modifier.height(16.dp))

            val readability = readabilityView
            if (readability == null) {
                PreviewRow("可读性", "空：尚未评估字号 / 行距 / 对比度", accent = true)
            } else if (!readability.ready) {
                PreviewRow("可读性", readability.invalidReason ?: "入参非法", accent = true)
            } else {
                PreviewRow(
                    "可读性裁决",
                    if (readability.passed) "达标" else "不达标",
                    accent = !readability.passed,
                )
                PreviewRow(
                    "对比度",
                    "比值 ${"%.2f".format(readability.ratio)} · 阈值 ${"%.1f".format(readability.threshold)}" +
                        "（${if (readability.large) "大字档" else "正文档"}）",
                )
                PreviewRow(
                    "字号 / 行距",
                    "字号达标：${boolText(readability.fontSizeOk)} · 行距达标：${boolText(readability.lineSpacingOk)}",
                )
                val suggestion = readability.suggestionFg
                if (suggestion == null) {
                    PreviewRow("建议色", "达标，无需替代前景色")
                } else {
                    PreviewRow(
                        "建议色",
                        "#${suggestion.toString(16).padStart(8, '0')} · 复算 ${"%.2f".format(readability.suggestionRatio ?: 0.0)}" +
                            if (readability.reachedEndpoint) "（已抵端点，须换色相）" else "",
                        accent = true,
                    )
                }
            }

            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                InkButton(
                    "密度 ${DENSITIES[densityIndex]}px/dp",
                    variant = InkButtonVariant.SECONDARY,
                    modifier = Modifier.weight(1f),
                ) {
                    densityIndex = (densityIndex + 1) % DENSITIES.size
                }
                InkButton("校验样例控件", modifier = Modifier.weight(1f)) {
                    touchView = bridge.checkTargets(
                        targets = sampleTargets(),
                        density = DENSITIES[densityIndex],
                        nowMs = NOW_MS,
                    ).touch
                }
            }
            Spacer(Modifier.height(16.dp))

            val touch = touchView
            if (touch == null) {
                PreviewRow("控件触达", "空：尚未校验控件尺寸", accent = true)
            } else if (!touch.validated) {
                PreviewRow("控件触达", touch.noTargetsReason ?: "无待校验目标", accent = true)
            } else {
                PreviewRow(
                    "密度",
                    "${touch.densityUsed}px/dp" + if (touch.densityFallback) "（非法密度已兜底）" else "",
                )
                touch.items.forEach { item ->
                    val verdict = when (item.verdict) {
                        is TouchVerdict.Pass -> "达标"
                        is TouchVerdict.TooSmall -> "过小，需扩大"
                        is TouchVerdict.Invalid -> "尺寸非法"
                    }
                    PreviewRow("${item.label}", "$verdict · 宽 ${item.originalWidthPx}px · 高 ${item.originalHeightPx}px")
                }
            }

            Spacer(Modifier.height(12.dp))
            BasicText(
                "口径：字号 ≥ 8sp、行距 1.0..2.0、对比度正文档 ≥4.5:1 / 大字档 ≥3.0:1；" +
                    "控件触达最小 48dp。判定与建议色均由 core a11y 规则件产出，本面板只读查看。",
                TextStyle(color = ComponentTokens.textTertiary, fontSize = 13.sp, fontFamily = InkFonts.composeFamily),
            )
        }
    }
}

// ────────────────────────────────────────────────────────────────────────────
// 入口 2：权限申请计划面板（core `permplan`：AskTiming + AskPolicy + DenyPick）
// ────────────────────────────────────────────────────────────────────────────

@Composable
fun PermPlanPreviewSheet(visible: Boolean, onDismiss: () -> Unit) {
    val bridge = remember { PermPlanPreviewBridge() }

    var scenarioIndex by remember { mutableStateOf(0) }
    var triggeredByUser by remember { mutableStateOf(false) }
    var planView by remember { mutableStateOf(bridge.snapshot()) }

    InkBottomSheet(visible = visible, onDismiss = onDismiss, title = "权限申请计划") {
        Column(
            Modifier
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                InkButton(
                    "场景：${SCENARIOS[scenarioIndex].label}",
                    variant = InkButtonVariant.SECONDARY,
                    modifier = Modifier.weight(1f),
                ) {
                    scenarioIndex = (scenarioIndex + 1) % SCENARIOS.size
                }
                InkButton(
                    if (triggeredByUser) "手势：主动触发" else "手势：非主动",
                    variant = InkButtonVariant.SECONDARY,
                    modifier = Modifier.weight(1f),
                ) {
                    triggeredByUser = !triggeredByUser
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                InkButton("推导申请计划", modifier = Modifier.weight(1f)) {
                    planView = bridge.plan(
                        scenario = SCENARIOS[scenarioIndex].value,
                        triggeredByUser = triggeredByUser,
                        nowMs = NOW_MS,
                    )
                }
                InkButton(
                    "复位",
                    variant = InkButtonVariant.SECONDARY,
                    modifier = Modifier.weight(1f),
                ) {
                    bridge.reset()
                    planView = bridge.snapshot()
                }
            }
            Spacer(Modifier.height(16.dp))

            if (planView.empty) {
                PreviewRow("计划", "空：尚未选择场景并推导申请计划", accent = true)
            } else {
                planView.rows.forEachIndexed { index, row ->
                    PreviewRow(
                        "#${index + 1} ${row.kind.label()} · ${row.timing.label()} · ${row.decision.label()}",
                        row.reason,
                    )
                    row.denyNote?.let { PreviewRow("降级说明", it, accent = true) }
                }
            }

            Spacer(Modifier.height(12.dp))
            BasicText(
                "口径：存储 / 网络首次用到再问，通知 / 定位 / 麦克风等主动触发才问；" +
                    "被拒一次非主动触发不重复弹，多次被拒转设置页引导。本面板只展示计划，不实际申请权限。",
                TextStyle(color = ComponentTokens.textTertiary, fontSize = 13.sp, fontFamily = InkFonts.composeFamily),
            )
        }
    }
}

// ────────────────────────────────────────────────────────────────────────────
// 样例数据与展示辅助（纯数据 / 纯函数，无容器依赖）
// ────────────────────────────────────────────────────────────────────────────

private const val NOW_MS: Long = 1_700_000_000_000L

private val TEXT_SIZES: List<Double> = listOf(12.0, 16.0, 18.0, 22.0)
private val LINE_SPACING: List<Double> = listOf(1.0, 1.5, 2.0, 2.4)
private val DENSITIES: List<Float> = listOf(1.5f, 2.0f)

private data class ColorPair(val label: String, val foreground: Long, val background: Long)

private val COLOR_PAIRS: List<ColorPair> = listOf(
    ColorPair("白底黑字", 0xFF111111L, 0xFFF5F5F5L),
    ColorPair("黑底白字", 0xFFF5F5F5L, 0xFF111111L),
    ColorPair("低对比灰", 0xFF9E9E9EL, 0xFFBDBDBDL),
)

private data class ScenarioEntry(
    val label: String,
    val value: PermPlanPreviewBridge.PlanScenario,
)

private val SCENARIOS: List<ScenarioEntry> = listOf(
    ScenarioEntry("首装未问", PermPlanPreviewBridge.PlanScenario.FRESH_INSTALL),
    ScenarioEntry("主动触发", PermPlanPreviewBridge.PlanScenario.FIRST_USE),
    ScenarioEntry("拒绝一次", PermPlanPreviewBridge.PlanScenario.DENIED_ONCE),
    ScenarioEntry("多次拒绝", PermPlanPreviewBridge.PlanScenario.DENIED_MULTIPLE),
)

private fun sampleTargets(): List<TouchTarget> = listOf(
    TouchTarget("btn-main", "主操作按钮", 96f, 96f),
    TouchTarget("icon-share", "分享图标", 36f, 36f),
    TouchTarget("nav-back", "返回导航", -4f, 48f),
)

@Composable
private fun PrefToggle(label: String, on: Boolean, modifier: Modifier, onToggle: () -> Unit) {
    InkButton(
        "$label：${if (on) "开" else "关"}",
        onClick = onToggle,
        modifier = modifier,
        variant = InkButtonVariant.SECONDARY,
    )
}

private fun pushPrefs(
    bridge: A11yCheckPreviewBridge,
    readAloud: Boolean,
    largeText: Boolean,
    highContrast: Boolean,
    reduceMotion: Boolean,
) {
    bridge.applyPreferences(readAloud, largeText, highContrast, reduceMotion)
}

private fun boolText(ok: Boolean): String = if (ok) "是" else "否"

private fun PermKind.label(): String = when (this) {
    PermKind.STORAGE -> "存储"
    PermKind.NETWORK -> "网络"
    PermKind.NOTIFICATION -> "通知"
    PermKind.LOCATION -> "定位"
    PermKind.MICROPHONE -> "麦克风"
}

private fun AskTiming.label(): String = when (this) {
    AskTiming.ON_PAGE_ENTER -> "进页面即问"
    AskTiming.FIRST_USE -> "首次用到"
    AskTiming.ON_USER_ACTION -> "主动操作"
}

private fun AskDecision.label(): String = when (this) {
    AskDecision.PROMPT -> "本轮可申请"
    AskDecision.SKIPPED_DENIED -> "拒绝一次暂缓"
    AskDecision.SKIPPED_GRANTED -> "已授权"
    AskDecision.SKIPPED_NOT_REACHED -> "时机未到"
    AskDecision.SETTINGS_SUGGEST -> "转设置页"
}

/** 面板内一行「标签 + 值」；[accent] 用于空态 / 失败原因。 */
@Composable
private fun PreviewRow(label: String, value: String, accent: Boolean = false) {
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        BasicText(label, TextStyle(color = ComponentTokens.textTertiary, fontSize = 13.sp, fontFamily = InkFonts.composeFamily))
        BasicText(
            value,
            TextStyle(
                color = if (accent) ComponentTokens.brandCopper else ComponentTokens.textPrimary,
                fontSize = 15.sp,
                fontFamily = InkFonts.composeFamily,
            ),
        )
    }
}
