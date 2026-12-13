package io.legado.app.ui.security

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.EasternTokens
import io.legado.app.ui.components.InkButton
import io.legado.app.ui.components.InkButtonVariant
import io.legado.app.ui.components.InkEmptyState
import io.legado.app.ui.components.material.paperGrain
import io.legado.app.model.ContentGate
import java.text.SimpleDateFormat
import java.util.Locale

/** 安全台屏装配状态；纯数据，不持有视图引用。 */
data class ConsoleState(
    val loading: Boolean = true,
    val error: String? = null,
    val threats: List<ThreatRecord> = emptyList(),
    val isolation: List<IsolationEntry> = emptyList(),
    val scan: List<SourceScanResult> = emptyList(),
    val scanning: Boolean = false,
    val onlyHighRisk: Boolean = false,
    val whitelist: List<ContentGate.WhitelistEntry> = emptyList(),
    val reviews: List<ReviewQueueEntry> = emptyList(),
)

/**
 * 落文 · 安全台屏（R16）。
 *
 * 视觉口径：绢帛纸底 + 纸面颗粒，暖金辉光描边，磨砂毛玻璃浮层；分级用墨色浓淡与暖金强调，
 * 不走红黄绿交通灯。四块：威胁档案 / 处置区 / 扫描台 / 隔离区；空态、加载态、错误态均有收口。
 */
@Composable
fun SecurityConsoleScreen(
    state: ConsoleState,
    onBack: () -> Unit,
    onReload: () -> Unit,
    onRunScan: () -> Unit,
    onWhitelist: (ThreatRecord) -> Unit,
    onClean: (ThreatRecord) -> Unit,
    onRestore: (IsolationEntry) -> Unit,
    onRevokeWhitelist: (ContentGate.WhitelistEntry) -> Unit,
    onClearWhitelist: () -> Unit,
    onAllowReview: (ReviewQueueEntry) -> Unit,
    onDropReview: (ReviewQueueEntry) -> Unit,
    onIgnoreReview: (ReviewQueueEntry) -> Unit,
) {
    var onlyHighRisk by remember { mutableStateOf(state.onlyHighRisk) }
    var confirmClearWhitelist by remember { mutableStateOf(false) }
    val timeFormat = remember { SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()) }

    Box(
        Modifier
            .fillMaxSize()
            .background(EasternTokens.paper)
            .paperGrain(),
    ) {
        Column(Modifier.fillMaxSize()) {
            ConsoleTopBar(onBack = onBack)

            when {
                state.loading -> ConsoleLoading()
                state.error != null -> ConsoleError(state.error, onReload)
                else -> LazyColumn(
                    Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(
                        start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp,
                    ),
                ) {
                    item { SummaryStrip(state) }

                    item { SectionHeader("威胁档案", state.threats.size) }
                    if (state.threats.isEmpty()) {
                        item { EmptyHint("暂无闸门留痕记录") }
                    } else {
                        items(state.threats, key = { it.recordKey }) { record ->
                            ThreatCard(record, timeFormat.format(record.capturedAt))
                        }
                    }

                    val pending = state.threats.filter { it.pending }
                    item { SectionHeader("处置区", pending.size) }
                    if (pending.isEmpty()) {
                        item { EmptyHint("没有待复核条目") }
                    } else {
                        items(pending, key = { it.recordKey }) { record ->
                            DispositionCard(
                                record = record,
                                time = timeFormat.format(record.capturedAt),
                                onWhitelist = { onWhitelist(record) },
                                onClean = { onClean(record) },
                            )
                        }
                    }

                    item { SectionHeader("复核队列", state.reviews.size) }
                    if (state.reviews.isEmpty()) {
                        item { EmptyHint("暂无待复核") }
                    } else {
                        items(state.reviews, key = { it.recordKey }) { entry ->
                            ReviewQueueCard(
                                entry = entry,
                                time = timeFormat.format(entry.capturedAt),
                                onAllow = { onAllowReview(entry) },
                                onDrop = { onDropReview(entry) },
                                onIgnore = { onIgnoreReview(entry) },
                            )
                        }
                    }

                    item { SectionHeader("白名单", state.whitelist.size) }
                    if (state.whitelist.isEmpty()) {
                        item { EmptyHint("白名单为空") }
                    } else {
                        item {
                            WhitelistControls(
                                armed = confirmClearWhitelist,
                                onArm = { confirmClearWhitelist = it },
                                onClear = {
                                    onClearWhitelist()
                                    confirmClearWhitelist = false
                                },
                            )
                        }
                        items(state.whitelist, key = { "${it.kind.name}|${it.key}" }) { entry ->
                            WhitelistCard(entry, onRevoke = { onRevokeWhitelist(entry) })
                        }
                    }

                    item { SectionHeader("扫描台", state.scan.size) }
                    item {
                        ScanControls(
                            scanning = state.scanning,
                            onlyHighRisk = onlyHighRisk,
                            onRunScan = onRunScan,
                            onToggleHighRisk = { onlyHighRisk = it },
                        )
                    }
                    val scanResults = if (onlyHighRisk) {
                        state.scan.filter { it.grade == SourceGrade.HIGH }
                    } else {
                        state.scan
                    }
                    if (state.scan.isEmpty() && !state.scanning) {
                        item { EmptyHint("尚未对书源做静态体检") }
                    } else {
                        items(scanResults, key = { it.sourceUrl }) { result ->
                            SourceCard(result)
                        }
                    }

                    item { SectionHeader("隔离区", state.isolation.size) }
                    if (state.isolation.isEmpty()) {
                        item { EmptyHint("隔离区为空") }
                    } else {
                        items(state.isolation, key = { it.recordKey }) { entry ->
                            IsolationCard(
                                entry = entry,
                                time = timeFormat.format(entry.capturedAt),
                                onRestore = { onRestore(entry) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ConsoleTopBar(onBack: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 8.dp, end = 16.dp, top = 12.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(
            text = "‹",
            style = TextStyle(color = EasternTokens.ink, fontSize = 26.sp, fontFamily = FontFamily.Serif),
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onBack)
                .padding(horizontal = 8.dp, vertical = 4.dp),
        )
        Spacer(Modifier.size(8.dp))
        Column {
            BasicText(
                text = "安全台",
                style = TextStyle(color = EasternTokens.ink, fontSize = 20.sp, fontFamily = FontFamily.Serif),
            )
            BasicText(
                text = "闸门拦截 · 待复核 · 源体检 · 隔离恢复",
                style = TextStyle(color = EasternTokens.muted, fontSize = 12.sp, fontFamily = FontFamily.Serif),
            )
        }
    }
}

@Composable
private fun ConsoleLoading() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(3) {
                    Box(
                        Modifier
                            .size(8.dp)
                            .clip(RoundedCornerShape(50))
                            .background(EasternTokens.gold.copy(alpha = 0.35f + it * 0.25f)),
                    )
                }
            }
            BasicText(
                text = "正在归集闸门留痕…",
                style = TextStyle(color = EasternTokens.muted, fontSize = 13.sp, fontFamily = FontFamily.Serif),
            )
        }
    }
}

@Composable
private fun ConsoleError(message: String, onRetry: () -> Unit) {
    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        InkEmptyState(
            message = message.ifBlank { "安全台加载失败" },
            actionLabel = "重试",
            onAction = onRetry,
        )
    }
}

@Composable
private fun SummaryStrip(state: ConsoleState) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        SummaryChip("待复核", state.threats.count { it.pending }.toString())
        SummaryChip("已拦截", state.threats.count { it.verdict == ThreatVerdict.DROP }.toString())
        SummaryChip("隔离", state.isolation.size.toString())
        SummaryChip("源体检", state.scan.size.toString())
    }
}

@Composable
private fun SummaryChip(label: String, value: String) {
    Row(
        Modifier
            .clip(RoundedCornerShape(ComponentTokens.cardRadius))
            .background(EasternTokens.paperFrost)
            .border(1.dp, EasternTokens.goldStroke, RoundedCornerShape(ComponentTokens.cardRadius))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        BasicText(
            text = label,
            style = TextStyle(color = EasternTokens.muted, fontSize = 12.sp, fontFamily = FontFamily.Serif),
        )
        BasicText(
            text = value,
            style = TextStyle(color = EasternTokens.ink, fontSize = 15.sp, fontFamily = FontFamily.Serif),
        )
    }
}

@Composable
private fun SectionHeader(title: String, count: Int) {
    Row(
        Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(
            text = title,
            style = TextStyle(color = EasternTokens.ink, fontSize = 16.sp, fontFamily = FontFamily.Serif),
        )
        Spacer(Modifier.size(8.dp))
        BasicText(
            text = "· $count",
            style = TextStyle(color = EasternTokens.muted, fontSize = 12.sp, fontFamily = FontFamily.Serif),
        )
        Box(
            Modifier
                .weight(1f)
                .height(1.dp)
                .background(EasternTokens.inkDivider),
        )
    }
}

@Composable
private fun EmptyHint(text: String) {
    InkEmptyState(message = text, compact = true)
}

@Composable
private fun ThreatCard(record: ThreatRecord, time: String) {
    var expanded by remember { mutableStateOf(false) }
    val stroke = if (record.verdict == ThreatVerdict.DROP) {
        EasternTokens.gold.copy(alpha = 0.55f)
    } else {
        EasternTokens.goldStroke
    }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ComponentTokens.cardRadius))
            .background(EasternTokens.paperFrost)
            .border(1.dp, stroke, RoundedCornerShape(ComponentTokens.cardRadius))
            .clickable { expanded = !expanded }
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GradeChip(record.verdict.label, record.verdict == ThreatVerdict.DROP)
            BasicText(
                text = record.ruleName ?: record.ruleId ?: "未命名规则",
                style = TextStyle(
                    color = if (record.verdict == ThreatVerdict.DROP) EasternTokens.ink else EasternTokens.inkSoft,
                    fontSize = 15.sp, fontFamily = FontFamily.Serif,
                ),
                modifier = Modifier.weight(1f),
            )
            BasicText(
                text = record.kind.label,
                style = TextStyle(color = EasternTokens.muted, fontSize = 11.sp, fontFamily = FontFamily.Serif),
            )
        }
        BasicText(
            text = record.sourceUrl.ifBlank { "无来源地址" },
            style = TextStyle(color = EasternTokens.muted, fontSize = 12.sp, fontFamily = FontFamily.Serif),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        BasicText(
            text = record.excerpt.ifBlank { "（无片段留痕）" },
            style = TextStyle(color = EasternTokens.inkSoft, fontSize = 13.sp, fontFamily = FontFamily.Serif),
            maxLines = if (expanded) Int.MAX_VALUE else 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (expanded) {
            DetailMeta(record, time)
        } else {
            BasicText(
                text = time,
                style = TextStyle(color = EasternTokens.muted, fontSize = 11.sp, fontFamily = FontFamily.Serif),
            )
        }
    }
}

@Composable
private fun DetailMeta(record: ThreatRecord, time: String) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        MetaLine("规则", record.ruleId ?: "-")
        MetaLine("时刻", time)
        record.bookName?.let { MetaLine("书籍", it) }
        record.chapterTitle?.let { MetaLine("章节", it) }
    }
}

@Composable
private fun MetaLine(label: String, value: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        BasicText(
            text = label,
            style = TextStyle(color = EasternTokens.muted, fontSize = 11.sp, fontFamily = FontFamily.Serif),
        )
        BasicText(
            text = value,
            style = TextStyle(color = EasternTokens.inkSoft, fontSize = 12.sp, fontFamily = FontFamily.Serif),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun GradeChip(label: String, strong: Boolean) {
    Box(
        Modifier
            .clip(RoundedCornerShape(ComponentTokens.pillRadius))
            .background(EasternTokens.goldGlow)
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        BasicText(
            text = label,
            style = TextStyle(
                color = if (strong) EasternTokens.gold else EasternTokens.inkSoft,
                fontSize = 11.sp, fontFamily = FontFamily.Serif,
            ),
        )
    }
}

@Composable
private fun DispositionCard(
    record: ThreatRecord,
    time: String,
    onWhitelist: () -> Unit,
    onClean: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ComponentTokens.cardRadius))
            .background(EasternTokens.paperFrost)
            .border(1.dp, EasternTokens.goldStroke, RoundedCornerShape(ComponentTokens.cardRadius))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GradeChip(record.verdict.label, strong = false)
            BasicText(
                text = record.ruleName ?: record.ruleId ?: "未命名规则",
                style = TextStyle(color = EasternTokens.ink, fontSize = 15.sp, fontFamily = FontFamily.Serif),
                modifier = Modifier.weight(1f),
            )
        }
        BasicText(
            text = record.sourceUrl.ifBlank { "无来源地址" },
            style = TextStyle(color = EasternTokens.muted, fontSize = 12.sp, fontFamily = FontFamily.Serif),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        BasicText(
            text = record.excerpt.ifBlank { "（无片段留痕）" },
            style = TextStyle(color = EasternTokens.inkSoft, fontSize = 13.sp, fontFamily = FontFamily.Serif),
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            InkButton(
                text = "加白名单",
                onClick = onWhitelist,
                variant = InkButtonVariant.PRIMARY,
                modifier = Modifier.weight(1f),
            )
            InkButton(
                text = "确认清理",
                onClick = onClean,
                variant = InkButtonVariant.SECONDARY,
                modifier = Modifier.weight(1f),
            )
        }
        BasicText(
            text = time,
            style = TextStyle(color = EasternTokens.muted, fontSize = 11.sp, fontFamily = FontFamily.Serif),
        )
    }
}

@Composable
private fun ReviewQueueCard(
    entry: ReviewQueueEntry,
    time: String,
    onAllow: () -> Unit,
    onDrop: () -> Unit,
    onIgnore: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ComponentTokens.cardRadius))
            .background(EasternTokens.paperFrost)
            .border(1.dp, EasternTokens.goldStroke, RoundedCornerShape(ComponentTokens.cardRadius))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GradeChip(entry.disposition.label, strong = entry.disposition == ReviewDisposition.DROPPED)
            BasicText(
                text = entry.ruleName ?: entry.ruleId ?: "未命名规则",
                style = TextStyle(color = EasternTokens.ink, fontSize = 15.sp, fontFamily = FontFamily.Serif),
                modifier = Modifier.weight(1f),
            )
            BasicText(
                text = entry.kind.label,
                style = TextStyle(color = EasternTokens.muted, fontSize = 11.sp, fontFamily = FontFamily.Serif),
            )
        }
        BasicText(
            text = entry.sourceUrl.ifBlank { "无来源地址" },
            style = TextStyle(color = EasternTokens.muted, fontSize = 12.sp, fontFamily = FontFamily.Serif),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        BasicText(
            text = entry.excerpt.ifBlank { entry.reason.ifBlank { "（无片段留痕）" } },
            style = TextStyle(color = EasternTokens.inkSoft, fontSize = 13.sp, fontFamily = FontFamily.Serif),
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            InkButton(
                text = "放行",
                onClick = onAllow,
                variant = InkButtonVariant.PRIMARY,
                modifier = Modifier.weight(1f),
            )
            InkButton(
                text = "拦截",
                onClick = onDrop,
                variant = InkButtonVariant.SECONDARY,
                modifier = Modifier.weight(1f),
            )
            InkButton(
                text = "忽略",
                onClick = onIgnore,
                variant = InkButtonVariant.GHOST,
                modifier = Modifier.weight(1f),
            )
        }
        BasicText(
            text = time,
            style = TextStyle(color = EasternTokens.muted, fontSize = 11.sp, fontFamily = FontFamily.Serif),
        )
    }
}

@Composable
private fun ScanControls(
    scanning: Boolean,
    onlyHighRisk: Boolean,
    onRunScan: () -> Unit,
    onToggleHighRisk: (Boolean) -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        InkButton(
            text = if (scanning) "体检进行中" else "开始静态体检",
            onClick = onRunScan,
            variant = InkButtonVariant.PRIMARY,
            loading = scanning,
            enabled = !scanning,
        )
        Box(
            Modifier
                .clip(RoundedCornerShape(ComponentTokens.pillRadius))
                .background(if (onlyHighRisk) EasternTokens.goldGlow else EasternTokens.paperFrost)
                .border(1.dp, EasternTokens.goldStroke, RoundedCornerShape(ComponentTokens.pillRadius))
                .clickable { onToggleHighRisk(!onlyHighRisk) }
                .padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            BasicText(
                text = "仅高风险",
                style = TextStyle(
                    color = if (onlyHighRisk) EasternTokens.gold else EasternTokens.inkSoft,
                    fontSize = 12.sp, fontFamily = FontFamily.Serif,
                ),
            )
        }
    }
}

@Composable
private fun SourceCard(result: SourceScanResult) {
    val stroke = when (result.grade) {
        SourceGrade.HIGH -> EasternTokens.gold.copy(alpha = 0.55f)
        SourceGrade.WATCH -> EasternTokens.goldStroke
        SourceGrade.CLEAN -> EasternTokens.inkDivider
    }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ComponentTokens.cardRadius))
            .background(EasternTokens.paperFrost)
            .border(1.dp, stroke, RoundedCornerShape(ComponentTokens.cardRadius))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GradeChip(result.grade.label, result.grade == SourceGrade.HIGH)
            BasicText(
                text = result.sourceName.ifBlank { result.sourceUrl },
                style = TextStyle(color = EasternTokens.ink, fontSize = 15.sp, fontFamily = FontFamily.Serif),
                modifier = Modifier.weight(1f),
            )
            BasicText(
                text = if (result.enabled) "启用" else "停用",
                style = TextStyle(color = EasternTokens.muted, fontSize = 11.sp, fontFamily = FontFamily.Serif),
            )
        }
        result.sourceGroup?.takeIf { it.isNotBlank() }?.let {
            BasicText(
                text = "分组 · $it",
                style = TextStyle(color = EasternTokens.muted, fontSize = 12.sp, fontFamily = FontFamily.Serif),
            )
        }
        if (result.hits.isEmpty()) {
            BasicText(
                text = "未命中闸门特征",
                style = TextStyle(color = EasternTokens.muted, fontSize = 13.sp, fontFamily = FontFamily.Serif),
            )
        } else {
            result.hits.forEach { hit ->
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        BasicText(
                            text = hit.field,
                            style = TextStyle(color = EasternTokens.gold, fontSize = 11.sp, fontFamily = FontFamily.Serif),
                        )
                        BasicText(
                            text = hit.ruleName ?: hit.ruleId ?: "-",
                            style = TextStyle(color = EasternTokens.inkSoft, fontSize = 12.sp, fontFamily = FontFamily.Serif),
                        )
                    }
                    BasicText(
                        text = hit.excerpt.ifBlank { "（无片段）" },
                        style = TextStyle(color = EasternTokens.muted, fontSize = 12.sp, fontFamily = FontFamily.Serif),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun IsolationCard(
    entry: IsolationEntry,
    time: String,
    onRestore: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ComponentTokens.cardRadius))
            .background(EasternTokens.paperFrost)
            .border(1.dp, EasternTokens.goldStroke, RoundedCornerShape(ComponentTokens.cardRadius))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GradeChip(if (entry.restored) "已恢复" else "隔离", strong = !entry.restored)
            BasicText(
                text = entry.ruleName ?: entry.ruleId ?: "未命名规则",
                style = TextStyle(color = EasternTokens.ink, fontSize = 15.sp, fontFamily = FontFamily.Serif),
                modifier = Modifier.weight(1f),
            )
            BasicText(
                text = entry.kind.label,
                style = TextStyle(color = EasternTokens.muted, fontSize = 11.sp, fontFamily = FontFamily.Serif),
            )
        }
        BasicText(
            text = entry.sourceUrl.ifBlank { "无来源地址" },
            style = TextStyle(color = EasternTokens.muted, fontSize = 12.sp, fontFamily = FontFamily.Serif),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        BasicText(
            text = entry.excerpt.ifBlank { "（无片段留痕）" },
            style = TextStyle(color = EasternTokens.inkSoft, fontSize = 13.sp, fontFamily = FontFamily.Serif),
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (entry.restored) {
                BasicText(
                    text = "已加入白名单，待下次拉取放行",
                    style = TextStyle(color = EasternTokens.muted, fontSize = 12.sp, fontFamily = FontFamily.Serif),
                    modifier = Modifier.weight(1f),
                )
            } else {
                InkButton(
                    text = "恢复",
                    onClick = onRestore,
                    variant = InkButtonVariant.SECONDARY,
                    modifier = Modifier.weight(1f),
                )
            }
            BasicText(
                text = time,
                style = TextStyle(color = EasternTokens.muted, fontSize = 11.sp, fontFamily = FontFamily.Serif),
            )
        }
    }
}

@Composable
private fun WhitelistControls(
    armed: Boolean,
    onArm: (Boolean) -> Unit,
    onClear: () -> Unit,
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        InkButton(
            text = if (armed) "确认清空？" else "清空",
            onClick = {
                if (armed) onClear() else onArm(true)
            },
            variant = InkButtonVariant.SECONDARY,
        )
    }
}

@Composable
private fun WhitelistCard(
    entry: ContentGate.WhitelistEntry,
    onRevoke: () -> Unit,
) {
    val kind = ThreatKind.fromGateKind(entry.kind)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ComponentTokens.cardRadius))
            .background(EasternTokens.paperFrost)
            .border(1.dp, EasternTokens.goldStroke, RoundedCornerShape(ComponentTokens.cardRadius))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GradeChip(kind.label, strong = false)
            BasicText(
                text = entry.key.ifBlank { "无来源地址" },
                style = TextStyle(color = EasternTokens.inkSoft, fontSize = 15.sp, fontFamily = FontFamily.Serif),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            BasicText(
                text = kind.label,
                style = TextStyle(color = EasternTokens.muted, fontSize = 11.sp, fontFamily = FontFamily.Serif),
            )
            Spacer(Modifier.weight(1f))
            InkButton(
                text = "撤销",
                onClick = onRevoke,
                variant = InkButtonVariant.SECONDARY,
            )
        }
    }
}
