package io.legado.app.ui.config.preview

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.core.host.errorretry.RetryKind
import io.legado.app.core.source.rulecheck.field.FieldRule
import io.legado.app.core.source.rulecheck.field.FieldType
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkBottomSheet
import io.legado.app.ui.components.InkButton
import io.legado.app.ui.components.InkButtonVariant
import io.legado.app.ui.config.settings.BasicText

/**
 * 书架与书源域两个查看型面板（健康与校验规则明细 / 抓取规则诊断）。
 *
 * 面板内状态全部由对应桥接委托 core Host 产出；本文件只做参数收集与结果上屏，
 * 不就地复制校验、打分、正则、选择器、重试规则。面板不接既有书源检查 / 抓取链路。
 */

// ────────────────────────────────────────────────────────────────────────────
// 入口 1：书源健康与校验规则面板（core `sourcehealth` + `rulecheck.field`）
// ────────────────────────────────────────────────────────────────────────────

@Composable
fun SourceCheckRuleSheet(visible: Boolean, onDismiss: () -> Unit) {
    val bridge = remember { SourceCheckRuleBridge() }
    var view by remember { mutableStateOf(bridge.snapshot()) }

    InkBottomSheet(visible = visible, onDismiss = onDismiss, title = "书源健康与校验规则") {
        Column(
            Modifier
                .padding(horizontal = 20.dp, vertical = ComponentTokens.spaceMd)
                .verticalScroll(rememberScrollState()),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(ComponentTokens.spaceMd)) {
                InkButton("载入样例校验", modifier = Modifier.weight(1f)) {
                    view = bridge.evaluateField(SAMPLE_RULES, SAMPLE_VALUES)
                    view = bridge.scoreRecord(
                        success = 80,
                        failure = 20,
                        lastFailAt = NOW_MS - 2 * 3_600_000L,
                        nowMs = NOW_MS,
                    )
                }
                InkButton(
                    "复位",
                    variant = InkButtonVariant.SECONDARY,
                    modifier = Modifier.weight(1f),
                ) {
                    view = bridge.reset()
                }
            }
            Spacer(Modifier.height(ComponentTokens.spaceXl))

            PreviewRow("校验项开关", "共 ${view.checkItems.size} 项；开关口径对照如下")
            view.checkItems.forEach { item ->
                PreviewRow(
                    item.label,
                    "${switchText(item.defaultOn)} · ${item.note}",
                )
            }

            Spacer(Modifier.height(ComponentTokens.spaceLg))
            val fieldIssues = view.fieldIssues
            if (fieldIssues == null) {
                PreviewRow("字段校验", "空：尚未载入样例规则并校验", accent = true)
            } else if (view.fieldValid == true) {
                PreviewRow("字段校验", "通过：必填 / 类型 / 互斥均无明细")
            } else {
                PreviewRow("字段校验", "未通过：${fieldIssues.size} 条明细", accent = true)
                fieldIssues.forEach { issue ->
                    PreviewRow("${issue.reason} · ${issue.key}", issue.detail)
                }
            }

            Spacer(Modifier.height(ComponentTokens.spaceLg))
            val health = view.health
            if (health == null) {
                PreviewRow("健康度拆解", "空：尚未录入成功 / 失败记录", accent = true)
            } else {
                PreviewRow("状态", health.state)
                PreviewRow(
                    "拆解",
                    "成功率基数 ${health.successShare} · 扣减 ${health.penalty} · " +
                        "得分 ${health.score}（${health.grade}）· 非法 ${health.invalid}",
                )
                health.reason?.let { PreviewRow("原因", it, accent = true) }
            }
            view.failedReason?.let { PreviewRow("数据缺失", it, accent = true) }

            Spacer(Modifier.height(ComponentTokens.spaceLg))
            PreviewRow("五级阈值", view.thresholds.joinToString("；") { "${it.grade} ${it.range}" })
            Spacer(Modifier.height(ComponentTokens.spaceMd))
            view.deductions.forEach { note ->
                BasicText(
                    note,
                    TextStyle(color = ComponentTokens.textTertiary, fontSize = 13.sp, fontFamily = FontFamily.Serif),
                    Modifier.padding(vertical = 3.dp),
                )
            }
        }
    }
}

// ────────────────────────────────────────────────────────────────────────────
// 入口 2：抓取规则诊断面板（core `regextest` + `rulecheck.selector` + `errorretry`）
// ────────────────────────────────────────────────────────────────────────────

@Composable
fun FetchRuleDiagSheet(visible: Boolean, onDismiss: () -> Unit) {
    val bridge = remember { FetchRuleDiagBridge() }
    var view by remember { mutableStateOf(bridge.snapshot()) }

    var pattern by remember { mutableStateOf(REGEX_PATTERNS.first()) }
    var sample by remember { mutableStateOf(REGEX_SAMPLE) }
    var selectorIndex by remember { mutableStateOf(0) }
    var retryIndex by remember { mutableStateOf(0) }

    InkBottomSheet(visible = visible, onDismiss = onDismiss, title = "抓取规则诊断") {
        Column(
            Modifier
                .padding(horizontal = 20.dp, vertical = ComponentTokens.spaceMd)
                .verticalScroll(rememberScrollState()),
        ) {
            PreviewRow("正则规则", "在样本文本上试跑；空规则 / 语法错误 / 零命中由 core 收口")
            RuleTextField(pattern, "规则正则，如 \\d+", Modifier.fillMaxWidth()) { pattern = it }
            RuleTextField(sample, "样本文本", Modifier.fillMaxWidth()) { sample = it }
            Spacer(Modifier.height(ComponentTokens.spaceMd))
            Row(horizontalArrangement = Arrangement.spacedBy(ComponentTokens.spaceMd)) {
                InkButton("试跑正则", modifier = Modifier.weight(1f)) {
                    view = bridge.runRegex(pattern, sample, NOW_MS)
                }
                InkButton(
                    "换一条规则",
                    variant = InkButtonVariant.SECONDARY,
                    modifier = Modifier.weight(1f),
                ) {
                    val next = (REGEX_PATTERNS.indexOf(pattern) + 1) % REGEX_PATTERNS.size
                    pattern = REGEX_PATTERNS[next]
                }
            }
            Spacer(Modifier.height(ComponentTokens.spaceLg))
            val regex = view.regex
            if (regex == null) {
                PreviewRow("正则结果", "空：尚未试跑规则", accent = true)
            } else {
                PreviewRow("判定", "${regex.stage} · ${regex.mark}")
                PreviewRow(
                    "命中",
                    "命中 ${regex.hitCount} 次 · 首命中区间 [${regex.spanStart}, ${regex.spanEnd})" +
                        if (regex.wholeMatch) " · 整段匹配（规则过宽）" else "",
                    accent = regex.wholeMatch || regex.mark == "FAILED" || regex.mark == "NO_HIT",
                )
            }

            Spacer(Modifier.height(ComponentTokens.spaceLg))
            Row(horizontalArrangement = Arrangement.spacedBy(ComponentTokens.spaceMd)) {
                InkButton(
                    "选择器：${SELECTOR_SAMPLES[selectorIndex]}",
                    variant = InkButtonVariant.SECONDARY,
                    modifier = Modifier.weight(1f),
                ) {
                    selectorIndex = (selectorIndex + 1) % SELECTOR_SAMPLES.size
                    view = bridge.reduceSelector(SELECTOR_SAMPLES[selectorIndex])
                }
                InkButton("归约选择器", modifier = Modifier.weight(1f)) {
                    view = bridge.reduceSelector(SELECTOR_SAMPLES[selectorIndex])
                }
            }
            Spacer(Modifier.height(ComponentTokens.spaceLg))
            val selector = view.selector
            if (selector == null) {
                PreviewRow("选择器结果", "空：尚未归约选择器串", accent = true)
            } else {
                PreviewRow("口径", "${selector.kind}（${selector.cause}）")
                PreviewRow("主体", selector.body.ifEmpty { "—" }, accent = selector.literal)
                selector.traces.forEach { PreviewRow("留痕", it, accent = true) }
            }

            Spacer(Modifier.height(ComponentTokens.spaceLg))
            Row(horizontalArrangement = Arrangement.spacedBy(ComponentTokens.spaceMd)) {
                InkButton(
                    "错误类别：${RETRY_KINDS[retryIndex].label()}",
                    variant = InkButtonVariant.SECONDARY,
                    modifier = Modifier.weight(1f),
                ) {
                    retryIndex = (retryIndex + 1) % RETRY_KINDS.size
                    view = bridge.planRetry(RETRY_KINDS[retryIndex], NOW_MS)
                }
                InkButton("规划重试", modifier = Modifier.weight(1f)) {
                    view = bridge.planRetry(RETRY_KINDS[retryIndex], NOW_MS)
                }
            }
            Spacer(Modifier.height(ComponentTokens.spaceLg))
            val retry = view.retry
            if (retry == null) {
                PreviewRow("重试策略", "空：尚未按类别规划策略", accent = true)
            } else {
                PreviewRow("类别", retry.kind)
                PreviewRow(
                    "策略",
                    if (retry.retryable) {
                        "可重试 · 退避 ${retry.backoffMs.joinToString("/")}ms · 上限 ${retry.maxAttempts} 次"
                    } else {
                        "不可重试 · 替代动作 ${retry.fallbackAction}"
                    },
                    accent = !retry.retryable,
                )
                PreviewRow("宿主状态", retry.hostState)
            }

            Spacer(Modifier.height(ComponentTokens.spaceLg))
            view.timeoutNotes.forEach { note ->
                BasicText(
                    note,
                    TextStyle(color = ComponentTokens.textTertiary, fontSize = 13.sp, fontFamily = FontFamily.Serif),
                    Modifier.padding(vertical = 3.dp),
                )
            }
            Spacer(Modifier.height(ComponentTokens.spaceMd))
            InkButton(
                "复位",
                variant = InkButtonVariant.SECONDARY,
                modifier = Modifier.fillMaxWidth(),
            ) {
                bridge.reset()
                view = bridge.snapshot()
            }
        }
    }
}

// ────────────────────────────────────────────────────────────────────────────
// 样例数据与展示辅助（纯数据 / 纯函数，无容器依赖）
// ────────────────────────────────────────────────────────────────────────────

private const val NOW_MS: Long = 1_700_000_000_000L

private val SAMPLE_RULES: List<FieldRule> = listOf(
    FieldRule("searchUrl", FieldType.STRING, required = true, description = "搜索地址"),
    FieldRule("bookUrl", FieldType.STRING, required = true, description = "书籍地址"),
    FieldRule("regex", FieldType.REGEX, required = false, description = "列表正则"),
    FieldRule("searchKind", FieldType.STRING, required = false, mutexGroup = "kind", description = "搜索分类"),
    FieldRule("exploreKind", FieldType.STRING, required = false, mutexGroup = "kind", description = "发现分类"),
)

private val SAMPLE_VALUES: Map<String, String> = mapOf(
    "searchUrl" to "https://example.com/search?key={{key}}",
    "bookUrl" to "",
    "regex" to "[a-z+",
    "searchKind" to "都市",
    "exploreKind" to "玄幻",
)

private val REGEX_PATTERNS: List<String> = listOf("\\d+", "第[0-9]+章", "[a-z+", ".*")
private const val REGEX_SAMPLE = "第三章 白鹿原 第12章 尘埃落定"

private val SELECTOR_SAMPLES: List<String> = listOf(
    "@css: .book-list",
    "@xpath: //li/a",
    "@regex: \\d+",
    "@json: $.books",
    "@unknown: foo",
    "纯文本兜底",
    "@css: ",
)

private val RETRY_KINDS: List<RetryKind> = RetryKind.entries.toList()

private fun switchText(defaultOn: Boolean?): String = when (defaultOn) {
    true -> "默认开"
    false -> "默认关"
    null -> "数值口径"
}

private fun RetryKind.label(): String = when (this) {
    RetryKind.NETWORK -> "网络"
    RetryKind.SOURCE_RULE -> "源规则"
    RetryKind.PARSE -> "解析"
    RetryKind.FILE -> "文件"
    RetryKind.UNKNOWN -> "未知"
}

@Composable
private fun RuleTextField(value: String, hint: String, modifier: Modifier, onChange: (String) -> Unit) {
    BasicTextField(
        value = value,
        onValueChange = onChange,
        singleLine = true,
        textStyle = TextStyle(
            color = ComponentTokens.textPrimary,
            fontSize = 15.sp,
            fontFamily = FontFamily.Serif,
        ),
        modifier = modifier.padding(vertical = 6.dp),
        decorationBox = { inner ->
            if (value.isBlank()) {
                BasicText(hint, TextStyle(color = ComponentTokens.textTertiary, fontSize = 14.sp))
            }
            inner()
        },
    )
}

/** 面板内一行「标签 + 值」；[accent] 用于空态 / 失败原因。 */
@Composable
private fun PreviewRow(label: String, value: String, accent: Boolean = false) {
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        BasicText(label, TextStyle(color = ComponentTokens.textTertiary, fontSize = 13.sp, fontFamily = FontFamily.Serif))
        BasicText(
            value,
            TextStyle(
                color = if (accent) ComponentTokens.brandCopper else ComponentTokens.textPrimary,
                fontSize = 15.sp,
                fontFamily = FontFamily.Serif,
            ),
        )
    }
}
