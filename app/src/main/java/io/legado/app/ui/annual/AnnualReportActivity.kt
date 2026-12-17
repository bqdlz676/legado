package io.legado.app.ui.annual

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.addCallback
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import io.legado.app.R
import io.legado.app.help.annual.AnnualReport
import io.legado.app.help.annual.AnnualReportRepository
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

/**
 * 年度阅读年报宿主（规格 原文-03 §3）。
 *
 * 职责：装配 Repository 读取、把 [AnnualReport] 挂上 Compose 内容层；聚合逻辑归纯层，
 * 本 Activity 不持有业务算法。返回键收口回上一页。空报告 / 无数据走兜底文案，不白屏。
 */
class AnnualReportActivity : ComponentActivity() {

    private var report by mutableStateOf<AnnualReport?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        onBackPressedDispatcher.addCallback(this) { finish() }
        setContent { AnnualReportScreen(report = report) }
        loadReport()
    }

    private fun loadReport() {
        lifecycleScope.launch(Dispatchers.IO) {
            val loaded = AnnualReportRepository.load(this@AnnualReportActivity, LocalDate.now().year)
            withContext(Dispatchers.Main) { report = loaded }
        }
    }
}

/** 年报长卷屏：宣纸底 + 绢帛面板，自上而下逐屏铺指标。 */
@Composable
private fun AnnualReportScreen(report: AnnualReport?) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ComponentTokens.bgPage),
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                horizontal = ComponentTokens.spaceMd,
                vertical = ComponentTokens.spaceMd,
            ),
            verticalArrangement = Arrangement.spacedBy(ComponentTokens.spaceMd),
        ) {
            item { ReportHeader(report) }
            val current = report
            if (current == null || !current.hasData) {
                item { EmptyReportPanel() }
                return@LazyColumn
            }
            item { OverviewPanel(current) }
            item { TokenRankPanel(current) }
            item { PersonRankPanel(current) }
            item { SlowestBookPanel(current) }
            item { TotalsPanel(current) }
            item { MissingReasons(current.missingReasons) }
        }
    }
}

/** 页眉：年份 + 标题。 */
@Composable
private fun ReportHeader(report: AnnualReport?) {
    Column(verticalArrangement = Arrangement.spacedBy(ComponentTokens.spaceXs)) {
        BasicText(
            text = report?.year?.let { "$it 年度" } ?: LocalDate.now().year.toString(),
            style = TextStyle(
                fontFamily = InkFonts.composeFamily,
                fontSize = 14.sp,
                color = ComponentTokens.textSecondary,
            ),
        )
        BasicText(
            text = LocalContext.current.getString(R.string.annual_report_title),
            style = TextStyle(
                fontFamily = InkFonts.composeFamily,
                fontSize = 28.sp,
                fontWeight = FontWeight.SemiBold,
                color = ComponentTokens.textPrimary,
            ),
        )
    }
}

/** 绢帛面板壳：统一圆角 / 底色 / 内边距。 */
@Composable
private fun ReportPanel(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ComponentTokens.cardRadius))
            .background(ComponentTokens.bgSurface)
            .padding(ComponentTokens.spaceMd),
        verticalArrangement = Arrangement.spacedBy(ComponentTokens.spaceSm),
    ) {
        content()
    }
}

/** 总览：年度书目数 + 累计时长 + 最常读时段与画像。 */
@Composable
private fun OverviewPanel(report: AnnualReport) {
    ReportPanel {
        PanelLabel("这一年读过的书")
        MetricRow(
            bigValue = report.bookCount.toString(),
            unit = "本",
            note = "累计 ${formatMinutes(report.totalMinutes)}",
        )
        if (report.topHour != null) {
            MetricRow(
                bigValue = report.hourLabel,
                unit = "",
                note = report.readerPersona,
            )
        }
    }
}

/** 查字榜：朱砂色大号 top 10。 */
@Composable
private fun TokenRankPanel(report: AnnualReport) {
    ReportPanel {
        PanelLabel("最常查的字")
        if (report.topTokens.isEmpty()) {
            PanelNote("查字记录暂无数据，待接")
        } else {
            report.topTokens.forEachIndexed { index, token ->
                RankRow(
                    rank = index + 1,
                    name = token.token,
                    count = token.count,
                    accent = ComponentTokens.textAccent,
                )
            }
        }
    }
}

/** 人物榜：暖金 top 5。 */
@Composable
private fun PersonRankPanel(report: AnnualReport) {
    ReportPanel {
        PanelLabel("最关心的历史人物")
        if (report.topPersons.isEmpty()) {
            PanelNote("人物访问日志暂无数据，待接")
        } else {
            report.topPersons.forEachIndexed { index, person ->
                RankRow(
                    rank = index + 1,
                    name = person.name,
                    count = person.count,
                    accent = ComponentTokens.brandGold,
                )
            }
        }
    }
}

/** 最慢书：章级明细未闭合时按累计时长兜底并标注。 */
@Composable
private fun SlowestBookPanel(report: AnnualReport) {
    ReportPanel {
        PanelLabel("读得最慢的一本书")
        val slowest = report.slowestBook
        if (!slowest.available) {
            PanelNote("暂无停留时长数据")
        } else {
            MetricRow(
                bigValue = slowest.title,
                unit = "",
                note = "累计 ${formatMinutes(slowest.totalMinutes)}",
            )
            if (slowest.averageChapterMinutes == null) {
                PanelNote("章级停留时长明细未闭合，此处按累计时长兜底")
            }
        }
    }
}

/** 总字数 / 总气泡点击数。 */
@Composable
private fun TotalsPanel(report: AnnualReport) {
    ReportPanel {
        PanelLabel("全年合计")
        MetricRow(
            bigValue = report.totalChars.toString(),
            unit = "字",
            note = "总阅读字数",
        )
        MetricRow(
            bigValue = report.totalBubbleClicks.toString(),
            unit = "次",
            note = "总点击气泡数",
        )
        if (!report.bubbleClickSourceOpen) {
            PanelNote("气泡点击日志暂无数据源，点击数待接")
        }
    }
}

/** 空报告兜底文案：不白屏、不造样例数。 */
@Composable
private fun EmptyReportPanel() {
    ReportPanel {
        PanelLabel("年度书单")
        PanelNote(LocalContext.current.getString(R.string.annual_report_empty))
    }
}

@Composable
private fun PanelLabel(text: String) {
    BasicText(
        text = text,
        style = TextStyle(
            fontFamily = InkFonts.composeFamily,
            fontSize = 14.sp,
            color = ComponentTokens.textSecondary,
        ),
    )
}

@Composable
private fun PanelNote(text: String) {
    BasicText(
        text = text,
        style = TextStyle(
            fontFamily = InkFonts.composeFamily,
            fontSize = 12.sp,
            color = ComponentTokens.textTertiary,
        ),
    )
}

@Composable
private fun MetricRow(bigValue: String, unit: String, note: String) {
    Column(verticalArrangement = Arrangement.spacedBy(ComponentTokens.spaceXs)) {
        BasicText(
            text = if (unit.isEmpty()) bigValue else "$bigValue $unit",
            style = TextStyle(
                fontFamily = InkFonts.composeFamily,
                fontSize = 24.sp,
                fontWeight = FontWeight.SemiBold,
                color = ComponentTokens.textPrimary,
            ),
        )
        if (note.isNotBlank()) {
            PanelNote(note)
        }
    }
}

@Composable
private fun RankRow(rank: Int, name: String, count: Int, accent: Color) {
    Column(verticalArrangement = Arrangement.spacedBy(ComponentTokens.spaceXs)) {
        BasicText(
            text = "${rank}. $name",
            style = TextStyle(
                fontFamily = InkFonts.composeFamily,
                fontSize = 22.sp,
                fontWeight = FontWeight.Medium,
                color = accent,
            ),
        )
        PanelNote("$count 次")
    }
}

/** 未闭合数据源说明：三级小字逐行列出。 */
@Composable
private fun MissingReasons(reasons: List<String>) {
    if (reasons.isEmpty()) return
    ReportPanel {
        reasons.forEach { reason -> PanelNote(reason) }
    }
}

/** 时长归一：分钟 → 口语文案；不足 1 分钟落 0 分钟。 */
private fun formatMinutes(totalMinutes: Long): String {
    val safe = totalMinutes.coerceAtLeast(0L)
    val hours = safe / 60L
    val minutes = safe % 60L
    return when {
        hours > 0L && minutes > 0L -> "${hours} 小时 ${minutes} 分钟"
        hours > 0L -> "${hours} 小时"
        else -> "${minutes} 分钟"
    }
}
