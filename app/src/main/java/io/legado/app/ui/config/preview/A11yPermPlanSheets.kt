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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.R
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
    val emptyReadability = stringResource(R.string.a11y_empty_readability)
    val emptyTouch = stringResource(R.string.a11y_empty_touch)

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

    InkBottomSheet(visible = visible, onDismiss = onDismiss, title = stringResource(R.string.a11y_check_sheet_title)) {
        Column(
            Modifier
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PrefToggle(stringResource(R.string.a11y_check_pref_readaloud), readAloud, Modifier.weight(1f)) {
                    readAloud = !readAloud
                    pushPrefs(bridge, readAloud, largeText, highContrast, reduceMotion)
                }
                PrefToggle(stringResource(R.string.a11y_check_pref_large), largeText, Modifier.weight(1f)) {
                    largeText = !largeText
                    pushPrefs(bridge, readAloud, largeText, highContrast, reduceMotion)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PrefToggle(stringResource(R.string.a11y_check_pref_contrast), highContrast, Modifier.weight(1f)) {
                    highContrast = !highContrast
                    pushPrefs(bridge, readAloud, largeText, highContrast, reduceMotion)
                }
                PrefToggle(stringResource(R.string.a11y_check_pref_motion), reduceMotion, Modifier.weight(1f)) {
                    reduceMotion = !reduceMotion
                    pushPrefs(bridge, readAloud, largeText, highContrast, reduceMotion)
                }
            }

            val prefs = bridge.snapshot().prefs
            PreviewRow(
                stringResource(R.string.a11y_check_snapshot_label),
                "朗读：${boolText(prefs.readAloud)} · 大字：${boolText(prefs.largeText)} · " +
                    "高对比：${boolText(prefs.highContrast)} · 减少动效：${boolText(prefs.reduceMotion)}",
            )
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                InkButton(
                    stringResource(R.string.a11y_check_fontsize_prefix, TEXT_SIZES[sizeIndex]),
                    variant = InkButtonVariant.SECONDARY,
                    modifier = Modifier.weight(1f),
                ) {
                    sizeIndex = (sizeIndex + 1) % TEXT_SIZES.size
                }
                InkButton(
                    stringResource(R.string.a11y_check_line_prefix, LINE_SPACING[spacingIndex]),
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
                InkButton(stringResource(R.string.a11y_check_evaluate), modifier = Modifier.weight(1f)) {
                    val pair = COLOR_PAIRS[pairIndex]
                    readabilityView = bridge.evaluateReadability(
                        textSizeSp = TEXT_SIZES[sizeIndex],
                        lineSpacing = LINE_SPACING[spacingIndex],
                        foreground = pair.foreground,
                        background = pair.background,
                    ).readability
                }
                InkButton(
                    stringResource(R.string.a11y_check_reset),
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
                PreviewRow(stringResource(R.string.a11y_check_readability_label), emptyReadability, accent = true)
            } else if (!readability.ready) {
                PreviewRow(stringResource(R.string.a11y_check_readability_label), readability.invalidReason ?: stringResource(R.string.a11y_check_invalid_input), accent = true)
            } else {
                PreviewRow(
                    stringResource(R.string.a11y_check_readability_verdict),
                    if (readability.passed) stringResource(R.string.a11y_check_passed) else stringResource(R.string.a11y_check_failed),
                    accent = !readability.passed,
                )
                PreviewRow(
                    stringResource(R.string.a11y_check_contrast_label),
                    "比值 ${"%.2f".format(readability.ratio)} · 阈值 ${"%.1f".format(readability.threshold)}" +
                        "（${if (readability.large) "大字档" else "正文档"}）",
                )
                PreviewRow(
                    stringResource(R.string.a11y_check_fontline_label),
                    "字号达标：${boolText(readability.fontSizeOk)} · 行距达标：${boolText(readability.lineSpacingOk)}",
                )
                val suggestion = readability.suggestionFg
                if (suggestion == null) {
                    PreviewRow(stringResource(R.string.a11y_check_suggestion_label), stringResource(R.string.a11y_check_suggestion_ok))
                } else {
                    PreviewRow(
                        stringResource(R.string.a11y_check_suggestion_label),
                        "#${suggestion.toString(16).padStart(8, '0')} · 复算 ${"%.2f".format(readability.suggestionRatio ?: 0.0)}" +
                            if (readability.reachedEndpoint) "（已抵端点，须换色相）" else "",
                        accent = true,
                    )
                }
            }

            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                InkButton(
                    stringResource(R.string.a11y_check_density_prefix, DENSITIES[densityIndex]),
                    variant = InkButtonVariant.SECONDARY,
                    modifier = Modifier.weight(1f),
                ) {
                    densityIndex = (densityIndex + 1) % DENSITIES.size
                }
                InkButton(stringResource(R.string.a11y_check_validate_sample), modifier = Modifier.weight(1f)) {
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
                PreviewRow(stringResource(R.string.a11y_check_touch_label), emptyTouch, accent = true)
            } else if (!touch.validated) {
                PreviewRow(stringResource(R.string.a11y_check_touch_label), touch.noTargetsReason ?: stringResource(R.string.a11y_check_no_target), accent = true)
            } else {
                PreviewRow(
                    stringResource(R.string.a11y_check_density_label),
                    "${touch.densityUsed}px/dp" + if (touch.densityFallback) "（非法密度已兜底）" else "",
                )
                touch.items.forEach { item ->
                    val verdict = when (item.verdict) {
                        is TouchVerdict.Pass -> stringResource(R.string.a11y_check_verdict_pass)
                        is TouchVerdict.TooSmall -> stringResource(R.string.a11y_check_verdict_too_small)
                        is TouchVerdict.Invalid -> stringResource(R.string.a11y_check_verdict_invalid)
                    }
                    PreviewRow("${item.label}", "$verdict · 宽 ${item.originalWidthPx}px · 高 ${item.originalHeightPx}px")
                }
            }

            Spacer(Modifier.height(12.dp))
            BasicText(
                stringResource(R.string.a11y_check_rule_note),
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
    val emptyPlan = stringResource(R.string.permplan_empty_plan)

    var scenarioIndex by remember { mutableStateOf(0) }
    var triggeredByUser by remember { mutableStateOf(false) }
    var planView by remember { mutableStateOf(bridge.snapshot()) }

    InkBottomSheet(visible = visible, onDismiss = onDismiss, title = stringResource(R.string.permplan_sheet_title)) {
        Column(
            Modifier
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                InkButton(
                    stringResource(R.string.permplan_scenario_prefix, SCENARIOS[scenarioIndex].label),
                    variant = InkButtonVariant.SECONDARY,
                    modifier = Modifier.weight(1f),
                ) {
                    scenarioIndex = (scenarioIndex + 1) % SCENARIOS.size
                }
                InkButton(
                    if (triggeredByUser) stringResource(R.string.permplan_gesture_active) else stringResource(R.string.permplan_gesture_idle),
                    variant = InkButtonVariant.SECONDARY,
                    modifier = Modifier.weight(1f),
                ) {
                    triggeredByUser = !triggeredByUser
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                InkButton(stringResource(R.string.permplan_derive_plan), modifier = Modifier.weight(1f)) {
                    planView = bridge.plan(
                        scenario = SCENARIOS[scenarioIndex].value,
                        triggeredByUser = triggeredByUser,
                        nowMs = NOW_MS,
                    )
                }
                InkButton(
                    stringResource(R.string.a11y_check_reset),
                    variant = InkButtonVariant.SECONDARY,
                    modifier = Modifier.weight(1f),
                ) {
                    bridge.reset()
                    planView = bridge.snapshot()
                }
            }
            Spacer(Modifier.height(16.dp))

            if (planView.empty) {
                PreviewRow(stringResource(R.string.permplan_plan_label), emptyPlan, accent = true)
            } else {
                planView.rows.forEachIndexed { index, row ->
                    PreviewRow(
                        "#${index + 1} ${row.kind.label()} · ${row.timing.label()} · ${row.decision.label()}",
                        row.reason,
                    )
                    row.denyNote?.let { PreviewRow(stringResource(R.string.permplan_deny_note_label), it, accent = true) }
                }
            }

            Spacer(Modifier.height(12.dp))
            BasicText(
                stringResource(R.string.permplan_rule_note),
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
        "$label：${if (on) stringResource(R.string.toggle_on) else stringResource(R.string.toggle_off)}",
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
