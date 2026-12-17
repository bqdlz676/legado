package io.legado.app.ui.security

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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.model.ContentGate
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkButton
import io.legado.app.ui.components.InkButtonVariant
import io.legado.app.ui.components.InkEmptyState
// 为什么走 motion 子包：InkMotion 真实声明在 ui.components.motion，原 ui.components 路径会 Unresolved reference。
import io.legado.app.ui.components.motion.InkMotion
import io.legado.app.ui.components.material.paperGrain
import io.legado.app.ui.components.rememberSpringEnter
import io.legado.app.ui.components.springEnter
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui2.skin.compose.LocalSkin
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
 *
 * 取色口径：颜色只取 [LocalSkin] 当前皮肤色板（缺省回落绢帛墨金），屏内不裸写 hex；
 * 圆角 / 间距 / 细分隔线等组件规格走 [ComponentTokens]。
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

    // 皮肤色板：本屏所有前景 / 底色从这里取；皮肤未提供时由 LocalSkin 回落默认色板，不崩。
    val palette = LocalSkin.current.palette
    // 动效降级：系统 / 用户开启 reduce-motion 时，弹簧退近瞬时档，不反弹。
    val reduced = LocalSkin.current.motion.reduced
    // 页面进场：透明度 + 微缩放 + 上浮位移由 springEnter 派生，不在屏内另写动画曲线。
    val enter = rememberSpringEnter(visible = true)

    Box(
        Modifier
            .fillMaxSize()
            // 绢帛纸底：页面最底层底色，其上叠纸面颗粒材质。
            .background(Color(palette.paperBase))
            .paperGrain()
            .springEnter(enter),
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
    val palette = LocalSkin.current.palette
    val reduced = LocalSkin.current.motion.reduced
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    // 按下泛色走 pressFadeTween：透明度是均匀过渡，弹簧过冲会让金泛色一闪一闪。
    val overlayAlpha by animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = InkMotion.pressFadeTween(),
        label = "seccon-back-press",
    )
    // 按下微缩放走 pressSpring：近临界阻尼，松手回正不晃；reduce-motion 下由弹簧退近瞬时档。
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = InkMotion.pressSpring(reduced),
        label = "seccon-back-scale",
    )

    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 8.dp, end = 16.dp, top = 12.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(36.dp)
                .graphicsLayer(scaleX = scale, scaleY = scale)
                .clip(RoundedCornerShape(ComponentTokens.bubbleRadius))
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = onBack,
                )
                .padding(horizontal = 8.dp, vertical = 4.dp)
                .semantics { contentDescription = "返回" },
            contentAlignment = Alignment.Center,
        ) {
            if (overlayAlpha > 0f) {
                Box(
                    Modifier.matchParentSize()
                        // 按下金泛色：取暖金一阶，压到 10% 再乘覆盖系数；只做反馈不做底色。
                        .background(Color(palette.gold1).copy(alpha = 0.10f * overlayAlpha)),
                )
            }
            BasicText(
                text = "‹",
                style = TextStyle(color = Color(palette.textPrimary), fontSize = 26.sp, fontFamily = InkFonts.composeFamily),
            )
        }
        Spacer(Modifier.size(8.dp))
        Column {
            BasicText(
                text = "安全台",
                style = TextStyle(color = Color(palette.textPrimary), fontSize = 20.sp, fontFamily = InkFonts.composeTitleFamily),
            )
            BasicText(
                text = "闸门拦截 · 待复核 · 源体检 · 隔离恢复",
                // 副标题取三级字色：与主标题拉开层次，不抢正文阅读。
                style = TextStyle(color = Color(palette.textTertiary), fontSize = 12.sp, fontFamily = InkFonts.composeFamily),
            )
        }
    }
}

@Composable
private fun ConsoleLoading() {
    val palette = LocalSkin.current.palette
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(3) {
                    Box(
                        Modifier
                            .size(8.dp)
                            .clip(RoundedCornerShape(50))
                            // 三点递进金透：0.35 → 0.60 → 0.85，呈现轮转顺序；金一阶取色。
                            .background(Color(palette.gold1).copy(alpha = 0.35f + it * 0.25f)),
                    )
                }
            }
            BasicText(
                text = "正在归集闸门留痕…",
                style = TextStyle(color = Color(palette.textTertiary), fontSize = 13.sp, fontFamily = InkFonts.composeFamily),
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
    val palette = LocalSkin.current.palette
    Row(
        Modifier
            .clip(RoundedCornerShape(ComponentTokens.cardRadius))
            // 磨砂浮层底色：取浮起纸面，保留毛玻璃保底 tint。
            .background(Color(palette.paperRaised))
            // 细描边：取发丝描边档，浮层 / 卡片 1dp 金边统一口径。
            .border(1.dp, Color(palette.strokeHairline), RoundedCornerShape(ComponentTokens.cardRadius))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        BasicText(
            text = label,
            style = TextStyle(color = Color(palette.textTertiary), fontSize = 12.sp, fontFamily = InkFonts.composeFamily),
        )
        BasicText(
            text = value,
            style = TextStyle(color = Color(palette.textPrimary), fontSize = 15.sp, fontFamily = InkFonts.composeTitleFamily),
        )
    }
}

@Composable
private fun SectionHeader(title: String, count: Int) {
    val palette = LocalSkin.current.palette
    Row(
        Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(
            text = title,
            style = TextStyle(color = Color(palette.textPrimary), fontSize = 16.sp, fontFamily = InkFonts.composeTitleFamily),
        )
        Spacer(Modifier.size(8.dp))
        BasicText(
            text = "· $count",
            style = TextStyle(color = Color(palette.textTertiary), fontSize = 12.sp, fontFamily = InkFonts.composeFamily),
        )
        Box(
            Modifier
                .weight(1f)
                .height(1.dp)
                // 区块分隔线：取组件库细分隔线档（墨 8% 细线），压层次不抢卡片。
                .background(ComponentTokens.colorDivider),
        )
    }
}

@Composable
private fun EmptyHint(text: String) {
    InkEmptyState(message = text, compact = true)
}

@Composable
private fun ThreatCard(record: ThreatRecord, time: String) {
    val palette = LocalSkin.current.palette
    val reduced = LocalSkin.current.motion.reduced
    var expanded by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val overlayAlpha by animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = InkMotion.pressFadeTween(),
        label = "seccon-threat-press",
    )
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.97f else 1f,
        animationSpec = InkMotion.pressSpring(reduced),
        label = "seccon-threat-scale",
    )
    // 分档描边：已拦截取金一阶 55% 强描边；其余取发丝描边，两档可区分。
    val stroke = if (record.verdict == ThreatVerdict.DROP) {
        Color(palette.gold1).copy(alpha = 0.55f)
    } else {
        Color(palette.strokeHairline)
    }
    Box(
        Modifier
            .fillMaxWidth()
            .graphicsLayer(scaleX = scale, scaleY = scale)
            .clip(RoundedCornerShape(ComponentTokens.cardRadius))
            .background(Color(palette.paperRaised))
            .border(1.dp, stroke, RoundedCornerShape(ComponentTokens.cardRadius))
            .clickable(
                interactionSource = interactionSource,
                indication = null,
            ) { expanded = !expanded }
            .padding(14.dp),
    ) {
        if (overlayAlpha > 0f) {
            Box(
                Modifier.matchParentSize()
                    // 按下金泛色：低饱和 8% 乘覆盖系数，反馈止于卡片内。
                    .background(Color(palette.gold1).copy(alpha = 0.08f * overlayAlpha)),
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GradeChip(record.verdict.label, record.verdict == ThreatVerdict.DROP)
                BasicText(
                    text = record.ruleName ?: record.ruleId ?: "未命名规则",
                    style = TextStyle(
                        // 已拦截用主墨色加重，其余用次阶墨，保留处置强度差异。
                        color = if (record.verdict == ThreatVerdict.DROP) Color(palette.textPrimary) else Color(palette.textSecondary),
                        fontSize = 15.sp, fontFamily = InkFonts.composeTitleFamily,
                    ),
                    modifier = Modifier.weight(1f),
                )
                BasicText(
                    text = record.kind.label,
                    style = TextStyle(color = Color(palette.textTertiary), fontSize = 11.sp, fontFamily = InkFonts.composeFamily),
                )
            }
            BasicText(
                text = record.sourceUrl.ifBlank { "无来源地址" },
                style = TextStyle(color = Color(palette.textTertiary), fontSize = 12.sp, fontFamily = InkFonts.composeFamily),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            BasicText(
                text = record.excerpt.ifBlank { "（无片段留痕）" },
                style = TextStyle(color = Color(palette.textSecondary), fontSize = 13.sp, fontFamily = InkFonts.composeFamily),
                maxLines = if (expanded) Int.MAX_VALUE else 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (expanded) {
                DetailMeta(record, time)
            } else {
                BasicText(
                    text = time,
                    style = TextStyle(color = Color(palette.textTertiary), fontSize = 11.sp, fontFamily = InkFonts.composeFamily),
                )
            }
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
    val palette = LocalSkin.current.palette
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        BasicText(
            text = label,
            style = TextStyle(color = Color(palette.textTertiary), fontSize = 11.sp, fontFamily = InkFonts.composeFamily),
        )
        BasicText(
            text = value,
            style = TextStyle(color = Color(palette.textSecondary), fontSize = 12.sp, fontFamily = InkFonts.composeFamily),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun GradeChip(label: String, strong: Boolean) {
    val palette = LocalSkin.current.palette
    Box(
        Modifier
            .clip(RoundedCornerShape(ComponentTokens.pillRadius))
            // 分级徽标底：取暖辉光槽位，弱于卡片实底，呈现浮起印记。
            .background(Color(palette.glowWarm))
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        BasicText(
            text = label,
            style = TextStyle(
                // 强档（已拦截 / 高风险）取金一阶作前景；弱档取次阶墨，分档不靠同一 accent 硬撑。
                color = if (strong) Color(palette.gold1) else Color(palette.textSecondary),
                fontSize = 11.sp, fontFamily = InkFonts.composeFamily,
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
    val palette = LocalSkin.current.palette
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ComponentTokens.cardRadius))
            .background(Color(palette.paperRaised))
            .border(1.dp, Color(palette.strokeHairline), RoundedCornerShape(ComponentTokens.cardRadius))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GradeChip(record.verdict.label, strong = false)
            BasicText(
                text = record.ruleName ?: record.ruleId ?: "未命名规则",
                style = TextStyle(color = Color(palette.textPrimary), fontSize = 15.sp, fontFamily = InkFonts.composeTitleFamily),
                modifier = Modifier.weight(1f),
            )
        }
        BasicText(
            text = record.sourceUrl.ifBlank { "无来源地址" },
            style = TextStyle(color = Color(palette.textTertiary), fontSize = 12.sp, fontFamily = InkFonts.composeFamily),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        BasicText(
            text = record.excerpt.ifBlank { "（无片段留痕）" },
            style = TextStyle(color = Color(palette.textSecondary), fontSize = 13.sp, fontFamily = InkFonts.composeFamily),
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
            style = TextStyle(color = Color(palette.textTertiary), fontSize = 11.sp, fontFamily = InkFonts.composeFamily),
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
    val palette = LocalSkin.current.palette
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ComponentTokens.cardRadius))
            .background(Color(palette.paperRaised))
            .border(1.dp, Color(palette.strokeHairline), RoundedCornerShape(ComponentTokens.cardRadius))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GradeChip(entry.disposition.label, strong = entry.disposition == ReviewDisposition.DROPPED)
            BasicText(
                text = entry.ruleName ?: entry.ruleId ?: "未命名规则",
                style = TextStyle(color = Color(palette.textPrimary), fontSize = 15.sp, fontFamily = InkFonts.composeTitleFamily),
                modifier = Modifier.weight(1f),
            )
            BasicText(
                text = entry.kind.label,
                style = TextStyle(color = Color(palette.textTertiary), fontSize = 11.sp, fontFamily = InkFonts.composeFamily),
            )
        }
        BasicText(
            text = entry.sourceUrl.ifBlank { "无来源地址" },
            style = TextStyle(color = Color(palette.textTertiary), fontSize = 12.sp, fontFamily = InkFonts.composeFamily),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        BasicText(
            text = entry.excerpt.ifBlank { entry.reason.ifBlank { "（无片段留痕）" } },
            style = TextStyle(color = Color(palette.textSecondary), fontSize = 13.sp, fontFamily = InkFonts.composeFamily),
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
            style = TextStyle(color = Color(palette.textTertiary), fontSize = 11.sp, fontFamily = InkFonts.composeFamily),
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
    val palette = LocalSkin.current.palette
    val reduced = LocalSkin.current.motion.reduced
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val overlayAlpha by animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = InkMotion.pressFadeTween(),
        label = "seccon-toggle-press",
    )
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.97f else 1f,
        animationSpec = InkMotion.pressSpring(reduced),
        label = "seccon-toggle-scale",
    )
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
                .graphicsLayer(scaleX = scale, scaleY = scale)
                .clip(RoundedCornerShape(ComponentTokens.pillRadius))
                // 选中态底取暖辉光槽位；未选中回落浮起纸面，两态可辨。
                .background(if (onlyHighRisk) Color(palette.glowWarm) else Color(palette.paperRaised))
                .border(1.dp, Color(palette.strokeHairline), RoundedCornerShape(ComponentTokens.pillRadius))
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                ) { onToggleHighRisk(!onlyHighRisk) }
                .padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            if (overlayAlpha > 0f) {
                Box(
                    Modifier.matchParentSize()
                        .background(Color(palette.gold1).copy(alpha = 0.08f * overlayAlpha)),
                )
            }
            BasicText(
                text = "仅高风险",
                style = TextStyle(
                    // 选中取金一阶前景，未选中取次阶墨；与徽标分档口径一致。
                    color = if (onlyHighRisk) Color(palette.gold1) else Color(palette.textSecondary),
                    fontSize = 12.sp, fontFamily = InkFonts.composeFamily,
                ),
            )
        }
    }
}

@Composable
private fun SourceCard(result: SourceScanResult) {
    val palette = LocalSkin.current.palette
    // 三级描边：高风险金一阶 55% 强描边；留意取发丝描边；洁净取细分隔线档。三档强度递减，可区分。
    val stroke = when (result.grade) {
        SourceGrade.HIGH -> Color(palette.gold1).copy(alpha = 0.55f)
        SourceGrade.WATCH -> Color(palette.strokeHairline)
        SourceGrade.CLEAN -> ComponentTokens.colorDivider
    }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ComponentTokens.cardRadius))
            .background(Color(palette.paperRaised))
            .border(1.dp, stroke, RoundedCornerShape(ComponentTokens.cardRadius))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GradeChip(result.grade.label, result.grade == SourceGrade.HIGH)
            BasicText(
                text = result.sourceName.ifBlank { result.sourceUrl },
                style = TextStyle(color = Color(palette.textPrimary), fontSize = 15.sp, fontFamily = InkFonts.composeTitleFamily),
                modifier = Modifier.weight(1f),
            )
            BasicText(
                text = if (result.enabled) "启用" else "停用",
                style = TextStyle(color = Color(palette.textTertiary), fontSize = 11.sp, fontFamily = InkFonts.composeFamily),
            )
        }
        result.sourceGroup?.takeIf { it.isNotBlank() }?.let {
            BasicText(
                text = "分组 · $it",
                style = TextStyle(color = Color(palette.textTertiary), fontSize = 12.sp, fontFamily = InkFonts.composeFamily),
            )
        }
        if (result.hits.isEmpty()) {
            BasicText(
                text = "未命中闸门特征",
                style = TextStyle(color = Color(palette.textTertiary), fontSize = 13.sp, fontFamily = InkFonts.composeFamily),
            )
        } else {
            result.hits.forEach { hit ->
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        BasicText(
                            text = hit.field,
                            // 命中字段取金一阶作小标，扫读时先定位字段再看规则名。
                            style = TextStyle(color = Color(palette.gold1), fontSize = 11.sp, fontFamily = InkFonts.composeFamily),
                        )
                        BasicText(
                            text = hit.ruleName ?: hit.ruleId ?: "-",
                            style = TextStyle(color = Color(palette.textSecondary), fontSize = 12.sp, fontFamily = InkFonts.composeFamily),
                        )
                    }
                    BasicText(
                        text = hit.excerpt.ifBlank { "（无片段）" },
                        style = TextStyle(color = Color(palette.textTertiary), fontSize = 12.sp, fontFamily = InkFonts.composeFamily),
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
    val palette = LocalSkin.current.palette
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ComponentTokens.cardRadius))
            .background(Color(palette.paperRaised))
            .border(1.dp, Color(palette.strokeHairline), RoundedCornerShape(ComponentTokens.cardRadius))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GradeChip(if (entry.restored) "已恢复" else "隔离", strong = !entry.restored)
            BasicText(
                text = entry.ruleName ?: entry.ruleId ?: "未命名规则",
                style = TextStyle(color = Color(palette.textPrimary), fontSize = 15.sp, fontFamily = InkFonts.composeTitleFamily),
                modifier = Modifier.weight(1f),
            )
            BasicText(
                text = entry.kind.label,
                style = TextStyle(color = Color(palette.textTertiary), fontSize = 11.sp, fontFamily = InkFonts.composeFamily),
            )
        }
        BasicText(
            text = entry.sourceUrl.ifBlank { "无来源地址" },
            style = TextStyle(color = Color(palette.textTertiary), fontSize = 12.sp, fontFamily = InkFonts.composeFamily),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        BasicText(
            text = entry.excerpt.ifBlank { "（无片段留痕）" },
            style = TextStyle(color = Color(palette.textSecondary), fontSize = 13.sp, fontFamily = InkFonts.composeFamily),
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (entry.restored) {
                BasicText(
                    text = "已加入白名单，待下次拉取放行",
                    style = TextStyle(color = Color(palette.textTertiary), fontSize = 12.sp, fontFamily = InkFonts.composeFamily),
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
                style = TextStyle(color = Color(palette.textTertiary), fontSize = 11.sp, fontFamily = InkFonts.composeFamily),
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
    val palette = LocalSkin.current.palette
    val kind = ThreatKind.fromGateKind(entry.kind)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ComponentTokens.cardRadius))
            .background(Color(palette.paperRaised))
            .border(1.dp, Color(palette.strokeHairline), RoundedCornerShape(ComponentTokens.cardRadius))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GradeChip(kind.label, strong = false)
            BasicText(
                text = entry.key.ifBlank { "无来源地址" },
                style = TextStyle(color = Color(palette.textSecondary), fontSize = 15.sp, fontFamily = InkFonts.composeTitleFamily),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            BasicText(
                text = kind.label,
                style = TextStyle(color = Color(palette.textTertiary), fontSize = 11.sp, fontFamily = InkFonts.composeFamily),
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
