package io.legado.app.ui.book.read.stats

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.book.read.ink.InkTokens
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 阅读统计页（Compose 屏）：关键数字 + 近 7 日柱图 + 近 30 日热力 + 单书榜 + 干支日 / 节气标注。
 *
 * 视觉口径（绢帛 / 暖金体系，沿用阅读页冻结 token，不另立色值）：
 * - 底：宣纸 [InkTokens.BG_PAGE]；格面：绢帛 [InkTokens.BG_SURFACE]；
 * - 柱 / 格强度按当日净时长落 [StatsTiers] 五档配色；今日压古铜 [InkTokens.BRAND_COPPER] 细边；
 * - 数字走等宽数字族；标题走宋体族；空态 / 失败态由兜底面板承接，不留空白槽。
 *
 * 数据口径：[ReadStatsModel.build] 优先读 Room 逐日明细（X112），新表为空 / 不可读时回落事件流
 * 留痕聚合；本层不复制干支表 / 节气表，不造样例数；点柱 / 点格回显当日真实时长、字数与书目数，
 * 来源标注随报告上屏（`report.dataSource`）。
 * 顶部 [StatsCumulativeBlock] 走 Room 阅读记录快照（书卷去重本数 + readTime 全表求和），
 * 与下方逐日图表（事件留痕窗口聚合）口径不同，块内已注明，二者不可直接相减。
 */
@Composable
fun ReadStatsScreen(modifier: Modifier = Modifier) {
    val report = remember { ReadStatsModel.build() }
    // 累计快照走 Room 记录库（书卷口径），IO 线程读；null = 尚未取到 / 查询异常，块内两项显「—」。
    var cumulative by remember { mutableStateOf<ReadStatsCumulative.Outcome?>(null) }
    LaunchedEffect(Unit) {
        cumulative = withContext(Dispatchers.IO) { ReadStatsCumulative.load() }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(InkTokens.BG_PAGE)
            .padding(horizontal = 20.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        StatsHeader(report)
        StatsCumulativeBlock(cumulative)
        StatsKeyNumbers(report)
        val status = report.status
        when (status) {
            is ReadStatsModel.LoadStatus.Ready -> {
                StatsWeekChart(report.week)
                StatsHeatGrid(report.heat)
            }
            is ReadStatsModel.LoadStatus.Empty -> StatsEmptyState()
            is ReadStatsModel.LoadStatus.Failed -> StatsFailedState(status.reason)
        }
        StatsBookRank(report)
        report.missingReasons.firstOrNull()?.let { reason ->
            BasicText(
                text = reason,
                style = TextStyle(
                    fontFamily = InkFonts.composeFamily,
                    fontSize = 11.sp,
                    color = InkTokens.TEXT_TERTIARY,
                ),
            )
        }
    }
}

/** 页头：标题 + 今日日期 / 干支日 / 节气 + 连续阅读天数。 */
@Composable
private fun StatsHeader(report: ReadStatsModel.ReadStatsReport) {
    val dateFormatter = remember { DateTimeFormatter.ofPattern("yyyy/M/d") }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        BasicText(
            text = "阅读留痕",
            style = TextStyle(
                fontFamily = InkFonts.composeTitleFamily,
                fontSize = 22.sp,
                fontWeight = FontWeight.SemiBold,
                color = InkTokens.TEXT_PRIMARY,
            ),
        )
        Column(horizontalAlignment = Alignment.End) {
            BasicText(
                text = report.heat.lastOrNull()?.date?.format(dateFormatter).orEmpty(),
                style = TextStyle(
                    fontFamily = InkFonts.composeNumberFamily,
                    fontSize = 12.sp,
                    color = InkTokens.TEXT_SECONDARY,
                ),
            )
            val ganzhiTerm = listOfNotNull(report.todayGanzhi, report.todayTerm).joinToString(" · ")
            if (ganzhiTerm.isNotBlank()) {
                BasicText(
                    text = ganzhiTerm,
                    style = TextStyle(
                        fontFamily = InkFonts.composeFamily,
                        fontSize = 12.sp,
                        color = InkTokens.BRAND_COPPER,
                    ),
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
    }

    Row(
        modifier = Modifier.padding(top = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StatChip("连续阅读 ${report.streakDays} 天")
        StatChip("在册 ${report.activeDays} 天")
    }
    BasicText(
        text = "数据来源：${report.dataSource}",
        style = TextStyle(
            fontFamily = InkFonts.composeFamily,
            fontSize = 10.sp,
            color = InkTokens.TEXT_TERTIARY,
        ),
        modifier = Modifier.padding(top = 4.dp),
    )
}

/** 关键数字三卡：今日 / 本周 / 累计，各出时长与字数。 */
@Composable
private fun StatsKeyNumbers(report: ReadStatsModel.ReadStatsReport) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
        StatCard(
            modifier = Modifier.weight(1f),
            label = "今日",
            ms = report.todayMs,
            chars = report.todayChars,
        )
        StatCard(
            modifier = Modifier.weight(1f),
            label = "本周",
            ms = report.weekMs,
            chars = report.weekChars,
        )
        StatCard(
            modifier = Modifier.weight(1f),
            label = "累计",
            ms = report.totalMs,
            chars = report.totalChars,
        )
    }
}

/** 累计快照块（记录口径）：全部书卷去重本数 + 累计时长；数据来自 Room 阅读记录快照，
 *  不经过事件留痕聚合。查询未取到 / 异常时两项显「—」，不落假 0；空库出真实 0。
 *  口径注记：与下方近 7 日 / 30 日逐日图表（事件留痕窗口聚合，仅近 180 天）口径不同，不可直接相减。 */
@Composable
private fun StatsCumulativeBlock(outcome: ReadStatsCumulative.Outcome?) {
    val ok = outcome as? ReadStatsCumulative.Outcome.Ok
    val failed = outcome as? ReadStatsCumulative.Outcome.Failed
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(InkTokens.BG_SURFACE)
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(28.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CumulativeStat(
                label = "累计在册",
                value = ok?.let { "${it.bookCount} 卷" } ?: "—",
            )
            CumulativeStat(
                label = "累计时长",
                value = ok?.let { StatsTiers.formatDuration(it.totalMs) } ?: "—",
            )
        }
        BasicText(
            text = "累计口径：取阅读记录快照的全部书卷与累计时长；下方近 7 日 / 30 日图表为逐日留痕聚合（仅近 180 天窗口），两者口径不同，不可直接相减。",
            style = TextStyle(
                fontFamily = InkFonts.composeFamily,
                fontSize = 10.sp,
                color = InkTokens.TEXT_TERTIARY,
            ),
        )
        if (failed != null) {
            BasicText(
                text = failed.reason,
                style = TextStyle(
                    fontFamily = InkFonts.composeFamily,
                    fontSize = 11.sp,
                    color = InkTokens.TEXT_SECONDARY,
                ),
            )
        }
    }
}

/** 累计块内单个数值：小标题 muted，数值墨色等宽数字族；失败态由调用方传「—」。 */
@Composable
private fun CumulativeStat(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        BasicText(
            text = label,
            style = TextStyle(
                fontFamily = InkFonts.composeFamily,
                fontSize = 11.sp,
                color = InkTokens.TEXT_SECONDARY,
            ),
        )
        BasicText(
            text = value,
            style = TextStyle(
                fontFamily = InkFonts.composeNumberFamily,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                color = InkTokens.TEXT_PRIMARY,
            ),
        )
    }
}

@Composable
private fun StatCard(modifier: Modifier, label: String, ms: Long, chars: Int) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(InkTokens.BG_SURFACE)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        BasicText(
            text = label,
            style = TextStyle(
                fontFamily = InkFonts.composeFamily,
                fontSize = 12.sp,
                color = InkTokens.TEXT_SECONDARY,
            ),
        )
        BasicText(
            text = StatsTiers.formatDuration(ms),
            style = TextStyle(
                fontFamily = InkFonts.composeNumberFamily,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                color = InkTokens.TEXT_PRIMARY,
            ),
        )
        BasicText(
            text = StatsTiers.formatChars(chars),
            style = TextStyle(
                fontFamily = InkFonts.composeNumberFamily,
                fontSize = 12.sp,
                color = InkTokens.TEXT_SECONDARY,
            ),
        )
    }
}

/** 近 7 日柱图：每日净时长归一到窗内最大值；点柱回显当日时长与书目数。 */
@Composable
private fun StatsWeekChart(week: List<ReadStatsModel.DayPoint>) {
    var selected by remember { mutableStateOf<ReadStatsModel.DayPoint?>(null) }
    val maxMs = week.maxOfOrNull { it.ms } ?: 0L

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(
                text = "近 7 日 · 阅读时长",
                style = TextStyle(
                    fontFamily = InkFonts.composeFamily,
                    fontSize = 13.sp,
                    color = InkTokens.TEXT_PRIMARY,
                ),
            )
            BasicText(
                text = "点柱查看当日",
                style = TextStyle(
                    fontFamily = InkFonts.composeFamily,
                    fontSize = 10.sp,
                    color = InkTokens.TEXT_TERTIARY,
                ),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            week.forEach { point ->
                val frac = if (maxMs > 0L) point.ms.toFloat() / maxMs.toFloat() else 0f
                WeekBar(
                    point = point,
                    frac = frac,
                    selected = selected == point,
                    onClick = { selected = if (selected == point) null else point },
                )
            }
        }
        selected?.let { DayTooltip(it) }
    }
}

/** 单根柱：净时长越高柱体越高、金档越深；零时长落 3dp 绢帛桩，不虚高。 */
@Composable
private fun RowScope.WeekBar(
    point: ReadStatsModel.DayPoint,
    frac: Float,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val barHeight = when {
        point.ms > 0L -> (88.dp * frac).coerceAtLeast(10.dp)
        else -> 3.dp
    }
    val barColor = if (selected) InkTokens.BRAND_GOLD else StatsTiers.colorFor(point.ms)
    Column(
        modifier = Modifier.weight(1f),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Bottom,
    ) {
        Box(
            modifier = Modifier
                .width(20.dp)
                .height(barHeight)
                .clip(RoundedCornerShape(6.dp))
                .background(barColor)
                .then(
                    if (selected) {
                        Modifier.border(1.dp, InkTokens.BRAND_COPPER, RoundedCornerShape(6.dp))
                    } else {
                        Modifier
                    },
                )
                .clickable { onClick() },
        )
        BasicText(
            text = weekdayLabel(point.date.dayOfWeek.value),
            style = TextStyle(
                fontFamily = InkFonts.composeNumberFamily,
                fontSize = 10.sp,
                color = InkTokens.TEXT_TERTIARY,
            ),
            modifier = Modifier.padding(top = 6.dp),
        )
    }
}

/** 近 30 日热力：5 行 × 6 列，由旧到新；按当日净时长分档配色，点格回显当日。 */
@Composable
private fun StatsHeatGrid(heat: List<ReadStatsModel.DayPoint>) {
    var selected by remember { mutableStateOf<ReadStatsModel.DayPoint?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(
                text = "近 30 日 · 留痕热力",
                style = TextStyle(
                    fontFamily = InkFonts.composeFamily,
                    fontSize = 13.sp,
                    color = InkTokens.TEXT_PRIMARY,
                ),
            )
            HeatLegend()
        }
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            heat.chunked(6).forEach { row ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    row.forEach { point ->
                        HeatCell(
                            point = point,
                            selected = selected == point,
                            onClick = { selected = if (selected == point) null else point },
                        )
                    }
                }
            }
        }
        selected?.let { DayTooltip(it) }
        BasicText(
            text = "绢帛空格 = 当日无留痕",
            style = TextStyle(
                fontFamily = InkFonts.composeFamily,
                fontSize = 10.sp,
                color = InkTokens.TEXT_TERTIARY,
            ),
        )
    }
}

/** 单格：0 档绢帛底，1..4 档金度递增；今日古铜细边。 */
@Composable
private fun HeatCell(
    point: ReadStatsModel.DayPoint,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(16.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(StatsTiers.colorFor(point.ms))
            .then(
                when {
                    selected -> Modifier.border(1.dp, InkTokens.BRAND_COPPER, RoundedCornerShape(4.dp))
                    point.isToday -> Modifier.border(1.dp, InkTokens.BRAND_COPPER, RoundedCornerShape(4.dp))
                    else -> Modifier
                },
            )
            .clickable { onClick() },
    )
}

/** 分档图例：绢帛 → 满金五档，少 / 多两端标注。 */
@Composable
private fun HeatLegend() {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        BasicText(
            text = "少",
            style = TextStyle(
                fontFamily = InkFonts.composeFamily,
                fontSize = 10.sp,
                color = InkTokens.TEXT_TERTIARY,
            ),
        )
        listOf(
            0L,
            StatsTiers.TIER_1_MS,
            StatsTiers.TIER_2_MS,
            StatsTiers.TIER_3_MS,
            StatsTiers.TIER_3_MS + 1L,
        ).forEach { ms ->
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(StatsTiers.colorFor(ms)),
                )
            }
        BasicText(
            text = "多",
            style = TextStyle(
                fontFamily = InkFonts.composeFamily,
                fontSize = 10.sp,
                color = InkTokens.TEXT_TERTIARY,
            ),
        )
    }
}

/** 点选回显条：日期 · 当日净时长 · 书目数；有字数时附字数。 */
@Composable
private fun DayTooltip(point: ReadStatsModel.DayPoint) {
    val dateFormatter = remember { DateTimeFormatter.ofPattern("M/d") }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(InkTokens.BG_SURFACE)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            BasicText(
                text = "${point.date.format(dateFormatter)} ${weekdayLabel(point.date.dayOfWeek.value)}" +
                    " · ${StatsTiers.formatDuration(point.ms)} · ${point.bookCount} 卷",
                style = TextStyle(
                    fontFamily = InkFonts.composeNumberFamily,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = InkTokens.TEXT_PRIMARY,
                ),
            )
            if (point.chars > 0) {
                BasicText(
                    text = StatsTiers.formatChars(point.chars),
                    style = TextStyle(
                        fontFamily = InkFonts.composeNumberFamily,
                        fontSize = 11.sp,
                        color = InkTokens.TEXT_SECONDARY,
                    ),
                )
            }
        }
    }
}

/** 空态：无任何记录；不画假柱 / 假格，只出引导面板。 */
@Composable
private fun StatsEmptyState() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(InkTokens.BG_SURFACE)
            .padding(horizontal = 20.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        BasicText(
            text = "卷帙未启",
            style = TextStyle(
                fontFamily = InkFonts.composeTitleFamily,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                color = InkTokens.TEXT_PRIMARY,
            ),
        )
        BasicText(
            text = "翻开一卷，阅读留痕自此日始",
            style = TextStyle(
                fontFamily = InkFonts.composeFamily,
                fontSize = 12.sp,
                color = InkTokens.TEXT_TERTIARY,
            ),
        )
    }
}

/** 失败态：留痕读盘 / 解码异常；原因上屏，图表不以样例数据填充。 */
@Composable
private fun StatsFailedState(reason: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(InkTokens.BG_SURFACE)
            .padding(horizontal = 20.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        BasicText(
            text = "留痕读取失败",
            style = TextStyle(
                fontFamily = InkFonts.composeTitleFamily,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = InkTokens.TEXT_ACCENT,
            ),
        )
        BasicText(
            text = reason,
            style = TextStyle(
                fontFamily = InkFonts.composeFamily,
                fontSize = 12.sp,
                color = InkTokens.TEXT_SECONDARY,
            ),
        )
        BasicText(
            text = "图表未以样例数据填充；请稍后回到本页重试",
            style = TextStyle(
                fontFamily = InkFonts.composeFamily,
                fontSize = 11.sp,
                color = InkTokens.TEXT_TERTIARY,
            ),
        )
    }
}

/** 单书榜：按字数降序；条长 = 榜内字数归一（core `NumericAggregates.normalizeProgress`）。 */
@Composable
private fun StatsBookRank(report: ReadStatsModel.ReadStatsReport) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        BasicText(
            text = "单书累计",
            style = TextStyle(
                fontFamily = InkFonts.composeFamily,
                fontSize = 13.sp,
                color = InkTokens.TEXT_PRIMARY,
            ),
        )
        if (report.books.isEmpty()) {
            BasicText(
                text = "尚无阅读留痕，翻开一卷即开始记痕",
                style = TextStyle(
                    fontFamily = InkFonts.composeFamily,
                    fontSize = 12.sp,
                    color = InkTokens.TEXT_TERTIARY,
                ),
                modifier = Modifier.padding(vertical = 8.dp),
            )
            return
        }
        report.books.forEachIndexed { index, book ->
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        BasicText(
                            text = "${index + 1}",
                            style = TextStyle(
                                fontFamily = InkFonts.composeNumberFamily,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = InkTokens.BRAND_COPPER,
                            ),
                        )
                        Column {
                            BasicText(
                                text = book.bookName.ifBlank { "未题名书卷" },
                                style = TextStyle(
                                    fontFamily = InkFonts.composeFamily,
                                    fontSize = 14.sp,
                                    color = InkTokens.TEXT_PRIMARY,
                                ),
                            )
                            if (book.author.isNotBlank()) {
                                BasicText(
                                    text = book.author,
                                    style = TextStyle(
                                        fontFamily = InkFonts.composeFamily,
                                        fontSize = 11.sp,
                                        color = InkTokens.TEXT_SECONDARY,
                                    ),
                                )
                            }
                        }
                    }
                    BasicText(
                        text = "${StatsTiers.formatChars(book.chars)} · ${StatsTiers.formatDuration(book.ms)}",
                        style = TextStyle(
                            fontFamily = InkFonts.composeNumberFamily,
                            fontSize = 12.sp,
                            color = InkTokens.TEXT_SECONDARY,
                        ),
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(2.dp))
                        .background(InkTokens.BG_SURFACE),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(book.bar01.coerceIn(0f, 1f))
                            .clip(RoundedCornerShape(2.dp))
                            .background(InkTokens.BRAND_GOLD),
                    )
                }
            }
        }
    }
}

/** 小胶囊：连续天数 / 在册天数标签。 */
@Composable
private fun StatChip(text: String) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(InkTokens.BG_SURFACE)
            .padding(horizontal = 10.dp, vertical = 5.dp),
    ) {
        BasicText(
            text = text,
            style = TextStyle(
                fontFamily = InkFonts.composeFamily,
                fontSize = 12.sp,
                color = InkTokens.TEXT_SECONDARY,
            ),
        )
    }
}

/** 星期序号（1=周一 … 7=周日）→ 单字标签。 */
private fun weekdayLabel(dayOfWeek: Int): String =
    listOf("一", "二", "三", "四", "五", "六", "日").getOrElse(dayOfWeek - 1) { "" }
