package io.legado.app.ui.book.read.stats

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.book.read.ink.InkTokens
import io.legado.app.ui.book.read.ink.ReadTimer
import java.time.format.DateTimeFormatter

/**
 * 阅读统计页（Compose 屏）：关键数字 + 近期 12 周日历热力 + 单书榜 + 干支日 / 节气标注。
 *
 * 视觉口径（绢帛 / 暖金体系，沿用阅读页冻结 token，不另立色值）：
 * - 底：宣纸 [InkTokens.BG_PAGE]；格面：绢帛 [InkTokens.BG_SURFACE]；
 * - 热力强度：绢帛 → 暖金 [InkTokens.BRAND_GOLD] 按字数归一插值；今日格压古铜
 *   [InkTokens.BRAND_COPPER] 细边；节气日落金点儿。
 * - 数字走等宽数字族；标题走宋体族；缺件 / 空态由兜底行承接，不留空白槽。
 *
 * 数据口径：[ReadStatsModel.build] 从事件流落库聚合；干支日 / 节气由 core/chronicle
 * 查表推算，本层不复制干支表 / 节气表。
 */
@Composable
fun ReadStatsScreen(modifier: Modifier = Modifier) {
    val report = remember { ReadStatsModel.build() }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(InkTokens.BG_PAGE)
            .padding(horizontal = 20.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        StatsHeader(report)
        StatsKeyNumbers(report)
        StatsHeatmap(report)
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
                text = report.days.lastOrNull()?.date?.format(dateFormatter).orEmpty(),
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
            text = ReadTimer.formatDuration(ms),
            style = TextStyle(
                fontFamily = InkFonts.composeNumberFamily,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                color = InkTokens.TEXT_PRIMARY,
            ),
        )
        BasicText(
            text = formatChars(chars),
            style = TextStyle(
                fontFamily = InkFonts.composeNumberFamily,
                fontSize = 12.sp,
                color = InkTokens.TEXT_SECONDARY,
            ),
        )
    }
}

/** 近期 12 周日历热力：7 行（周一至周日）× 12 列（周）；强度按字数归一到暖金。 */
@Composable
private fun StatsHeatmap(report: ReadStatsModel.ReadStatsReport) {
    val days = report.days
    val maxChars = remember(days) { days.maxOfOrNull { it.chars } ?: 0 }
    val weekLabels = listOf("一", "二", "三", "四", "五", "六", "日")

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        BasicText(
            text = "近期留痕",
            style = TextStyle(
                fontFamily = InkFonts.composeFamily,
                fontSize = 13.sp,
                color = InkTokens.TEXT_PRIMARY,
            ),
        )
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            weekLabels.forEachIndexed { rowIndex, label ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    BasicText(
                        text = label,
                        style = TextStyle(
                            fontFamily = InkFonts.composeFamily,
                            fontSize = 10.sp,
                            color = InkTokens.TEXT_TERTIARY,
                        ),
                        modifier = Modifier.size(width = 12.dp, height = 16.dp),
                    )
                    // 每行第 rowIndex 个日落该行；列序 = 周序，与 days 由旧到新对齐。
                    days.chunked(7).forEach { week ->
                        val day = week.getOrNull(rowIndex)
                        HeatCell(day = day, maxChars = maxChars)
                    }
                }
            }
        }
    }
}

/** 单格：绢帛底 / 暖金强度；今日古铜细边；节气日落金点儿。 */
@Composable
private fun HeatCell(day: ReadStatsModel.ReadStatsDay?, maxChars: Int) {
    val intensity = when {
        day == null || day.chars <= 0 -> 0f
        maxChars <= 0 -> 0f
        else -> day.chars.toFloat() / maxChars.toFloat()
    }
    val cellColor = Color.lerp(InkTokens.BG_SURFACE, InkTokens.BRAND_GOLD, intensity)
    Box(
        modifier = Modifier
            .size(16.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(cellColor)
            .then(
                if (day?.isToday == true) {
                    Modifier.border(1.dp, InkTokens.BRAND_COPPER, RoundedCornerShape(4.dp))
                } else {
                    Modifier
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (day?.term != null) {
            Box(
                modifier = Modifier
                    .size(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(InkTokens.BRAND_COPPER),
            )
        }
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
                        text = "${formatChars(book.chars)} · ${ReadTimer.formatDuration(book.ms)}",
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

/** 字数可读文案：万级折「X.X 万」，不足万出具体字数；0 落「0 字」。 */
private fun formatChars(chars: Int): String {
    if (chars <= 0) return "0 字"
    if (chars >= 10_000) {
        val wan = chars / 10000.0
        return String.format("%.1f 万字", wan)
    }
    return "$chars 字"
}
