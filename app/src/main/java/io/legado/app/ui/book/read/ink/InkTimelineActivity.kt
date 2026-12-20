package io.legado.app.ui.book.read.ink

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.addCallback
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.core.chronicle.calendar.CalendarFacade
import io.legado.app.core.chronicle.calendar.GanzhiYearQuery
import io.legado.app.core.data.AssetSource
import io.legado.app.core.data.DataAssetRegistry
import io.legado.app.core.data.parse.CalendarTables
import io.legado.app.help.artifact.registry.ArtifactRegistry
import io.legado.app.help.artifact.seed.ArtifactSeedTable
import io.legado.app.help.chrono.Chronology
import io.legado.app.help.chrono.ContextAnchor
import io.legado.app.ui.components.ComponentTokens

/**
 * 纪年时间轴页（气泡 [io.legado.app.help.bubble.contract.Action.OpenTimeline] 的消费方）。
 *
 * 规格切片-03「纪年时间轴页」+ 切片-04 §3 Timeline 组件：竖线 + 年份节点 + 政权对照行，
 * 左右箭头切到相邻年份；纪年换算走 C1 [Chronology]，本层只做渲染与切年兜底，不复制纪年逻辑。
 *
 * 数据口径：[Chronology.timelineReport] 出公元年 + 干支 + 距今 + 同年各政权在位行；
 * 某政权该年无在位记录则不出行；全部无载时保留干支 / 距今标题，展示「世系未载」兜底行，
 * 不允许空白态。起始公元年由 Intent extra `year` 传入（负数 = 公元前），缺省取共享锚点年。
 */
class InkTimelineActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 本页无气泡 / 半屏 / 抽屉等页内覆盖层，返回即回阅读壳；显式回调与站内同类
        // Compose Activity（AudioPlayActivity / ReadMangaActivity）口径一致，
        // 避免依赖默认返回行为在后续加覆盖层时漏挂裁决。
        onBackPressedDispatcher.addCallback(this) { finish() }
        attachCalendarAssets()
        val year = intent.getIntExtra(EXTRA_YEAR, Int.MIN_VALUE)
            .takeIf { it != Int.MIN_VALUE }
        val label = intent.getStringExtra(EXTRA_LABEL)
        setContent {
            InkTimelineScreen(initialYear = year, label = label)
        }
    }

    /**
     * 历法表供给接缝：装配期把干支年 / 日、节气、朔望、术数五表注入 core 注册表；
     * 缺件 / 读失败返 null，交 core 空表降级态，不抛穿透到页面。
     */
    private fun attachCalendarAssets() {
        val source = AssetSource { _, assetName ->
            runCatching {
                when (assetName) {
                    "calendar/ganzhi_days.tsv", "calendar/ganzhi_years.tsv",
                    "calendar/solar_terms.tsv", "calendar/new_moons.tsv",
                    "calendar/shushu_tables.tsv" ->
                        assets.open(assetName).bufferedReader().use { it.readText() }
                    else -> null
                }
            }.getOrNull()
        }
        DataAssetRegistry.attachSource(source)
    }

    companion object {
        const val EXTRA_YEAR = "year"
        const val EXTRA_LABEL = "label"
    }
}

/** 时间轴一行：政权 + 称号 + 在位第几年（元年 = 1）。 */
internal data class InkTimelineRow(
    val state: String,
    val title: String,
    val nth: Int,
)

/** 时间轴页纯展示状态；由 [InkTimelinePresenter] 从 C1 报告装配，Compose 层不直接算纪年。 */
internal data class InkTimelineState(
    val year: Int,
    val ganzhi: String,
    val yearsAgo: Int,
    val title: String,
    val label: String?,
    val rows: List<InkTimelineRow>,
)

/**
 * 时间轴装配纯逻辑（离线 JVM 可单测）：把 [Chronology.timelineReport] 富结构拍平成展示模型；
 * 切年边界兜底也在此收口，Compose 层只消费状态。
 */
internal object InkTimelinePresenter {

    /** 由公元年装配整页状态；[label] 为气泡带来的原文纪年串（如「鲁隐公元年」），可空。 */
    fun build(year: Int, label: String?): InkTimelineState {
        val report = Chronology.timelineReport(year)
        return InkTimelineState(
            year = report.year,
            ganzhi = report.ganzhi,
            yearsAgo = report.yearsAgo,
            title = report.title,
            label = label,
            rows = report.rows.map { InkTimelineRow(it.state, it.title, it.nth) },
        )
    }

    /**
     * 左右切年：[current] 为空（锚点未定年）时先回退锚点年，再回退纪年基准年 1950，
     * 保证箭头永远有可切的年份，不出空状态。
     */
    fun shiftYear(current: Int?, delta: Int): Int {
        val base = current ?: ContextAnchor.getYear() ?: Chronology.PRESENT_BASE
        return base + delta
    }
}

/** 年份 / 距今数字段走等宽数字角色；其余文字保留基础族。 */
private fun numberAnnotated(text: String): AnnotatedString = buildAnnotatedString {
    var i = 0
    while (i < text.length) {
        if (text[i].isDigit()) {
            val start = i
            while (i < text.length && text[i].isDigit()) i++
            withStyle(SpanStyle(fontFamily = InkFonts.composeNumberFamily)) {
                append(text.substring(start, i))
            }
        } else {
            val start = i
            while (i < text.length && !text[i].isDigit()) i++
            append(text.substring(start, i))
        }
    }
}

@Composable
private fun InkTimelineScreen(initialYear: Int?, label: String?) {
    var year by remember { mutableStateOf(initialYear ?: ContextAnchor.getYear()) }
    val state = remember(year, label) {
        InkTimelinePresenter.build(year ?: Chronology.PRESENT_BASE, label)
    }

    // X50 名物年代聚合：内存名物池派生年代区间，年表查表互校后按年代成组；
    // 年表 / facade 缺件时交叉校验落原因注记，名物池空落兜底行，不留空白态。
    val eraGroups = remember(year, label) {
        val tables = CalendarTables.fromRegistry()
        val yearQuery = tables?.let { GanzhiYearQuery.from(it) }
        val facade = CalendarFacade.fromRegistry()
        val items = InkArtifactEraBridge.pool().map { entry ->
            val derived = InkArtifactEraBridge.derive(entry)
            val crossCheck = derived.anchorYear?.let { anchor ->
                InkArtifactEraBridge.crossCheck(
                    anchorYear = anchor,
                    arithmeticGanzhi = Chronology.yearGanzhi(anchor),
                    yearQuery = yearQuery,
                    facade = facade,
                )
            }
            derived.copy(crossCheck = crossCheck)
        }
        InkArtifactEraBridge.aggregate(items)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(InkTokens.BG_PAGE)
            .padding(horizontal = 20.dp, vertical = 24.dp),
    ) {
        // 年份节点头：左箭头 · 公元年 / 干支 / 距今 · 右箭头
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            InkIconButton(onClick = { year = InkTimelinePresenter.shiftYear(year, -1) }) {
                BasicText(
                    text = "‹",
                    style = TextStyle(
                        fontFamily = InkFonts.composeFamily,
                        fontSize = ComponentTokens.fontSize22,
                        color = InkTokens.BRAND_COPPER,
                    ),
                )
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (!state.label.isNullOrBlank()) {
                    BasicText(
                        text = state.label,
                        style = TextStyle(
                            fontFamily = InkFonts.composeFamily,
                            fontSize = ComponentTokens.fontSize13,
                            color = InkTokens.TEXT_SECONDARY,
                        ),
                    )
                }
                BasicText(
                    text = numberAnnotated(state.title),
                    style = TextStyle(
                        fontFamily = InkFonts.composeTitleFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = ComponentTokens.fontSize18,
                        color = InkTokens.TEXT_PRIMARY,
                    ),
                )
            }

            InkIconButton(onClick = { year = InkTimelinePresenter.shiftYear(year, 1) }) {
                BasicText(
                    text = "›",
                    style = TextStyle(
                        fontFamily = InkFonts.composeFamily,
                        fontSize = ComponentTokens.fontSize22,
                        color = InkTokens.BRAND_COPPER,
                    ),
                )
            }
        }

        // 金线分隔
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp),
        ) {
            drawLine(
                color = InkTokens.BRAND_GOLD.copy(alpha = 0.5f),
                start = Offset(0f, size.height / 2f),
                end = Offset(size.width, size.height / 2f),
                strokeWidth = 1.dp.toPx(),
            )
        }

        // 政权对照行：竖线 + 金节点 + 国号称号 + 在位第几年
        if (state.rows.isEmpty()) {
            TimelineFallbackRow()
        } else {
            state.rows.forEach { row -> TimelineRowItem(row) }
        }

        // 在册名物索引条（X5 接线）：注册表类目 + 种子条数，证明名物库在纪年页可达；
        // 种子表缺位 / 检索异常落「名物目录待载」兜底，不留空白槽。
        ArtifactIndexStrip(modifier = Modifier.padding(top = 16.dp))

        // 名物年代聚合（X50 接线）：按年代顺序成组、可折叠展开；与干支 / 节气 / 星宿
        // 三槽位上下共存，年代待考条目显式标注，不落空白态。
        ArtifactEraTimelinePanel(
            groups = eraGroups,
            modifier = Modifier.padding(top = 16.dp),
        )

        // 纪年体系槽位（X36 接线）：干支年 + 节气段 + 当值宿，由 core/chronicle 与
        // core/sky 真实内核推算；与名物索引条上下共存，槽位缺失落待定 / 待考兜底。
        ChronicleYearPanel(
            profile = remember(year, label) { InkChronicleBridge.build(year) },
            modifier = Modifier.padding(top = 16.dp),
        )
    }
}

/**
 * 名物库索引条：[ArtifactRegistry] 类目清单 + [ArtifactSeedTable] 种子条目总数。
 * 纯 JVM 只读汇总；不读盘、不联网；异常与空表统一回落兜底串。
 */
@Composable
private fun ArtifactIndexStrip(modifier: Modifier = Modifier) {
    val summary = remember {
        runCatching {
            val total = ArtifactSeedTable.entries.values.sumOf { it.size }
            if (total <= 0) return@runCatching "名物目录待载"
            val cats = ArtifactRegistry.REGISTRATIONS.joinToString(" · ") { it.displayName }
            "在册名物　$cats（共 $total 条）"
        }.getOrElse { "名物目录待载" }
    }
    BasicText(
        text = summary,
        style = TextStyle(
            fontFamily = InkFonts.composeFamily,
            fontSize = ComponentTokens.fontSize12,
            color = InkTokens.TEXT_TERTIARY,
        ),
        modifier = modifier,
    )
}

@Composable
private fun TimelineRowItem(row: InkTimelineRow) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 竖线 + 金节点：节点压在竖线上，行与行之间由竖线串联成时间轴。
        Box(
            modifier = Modifier
                .width(16.dp)
                .height(28.dp),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawLine(
                    color = InkTokens.COLOR_DIVIDER,
                    start = Offset(size.width / 2f, 0f),
                    end = Offset(size.width / 2f, size.height),
                    strokeWidth = 1.dp.toPx(),
                )
            }
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(InkTokens.BRAND_GOLD),
            )
        }

        BasicText(
            text = "${row.state} · ${row.title}",
            style = TextStyle(
                fontFamily = InkFonts.composeFamily,
                fontSize = ComponentTokens.fontSize15,
                color = InkTokens.TEXT_PRIMARY,
            ),
            modifier = Modifier.padding(start = 10.dp),
        )

        BasicText(
            text = "在位第 ${Chronology.chineseNumberText(row.nth)} 年",
            style = TextStyle(
                fontFamily = InkFonts.composeFamily,
                fontSize = ComponentTokens.fontSize12,
                color = InkTokens.TEXT_SECONDARY,
            ),
            modifier = Modifier
                .padding(start = 8.dp)
                .weight(1f),
        )
    }
}

/** 全部政权无在位记录的兜底行：不空白，标明「世系未载」，干支 / 距今仍在头部展示。 */
@Composable
private fun TimelineFallbackRow() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .width(16.dp)
                .height(28.dp),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(InkTokens.TEXT_TERTIARY),
            )
        }
        BasicText(
            text = "世系未载",
            style = TextStyle(
                fontFamily = InkFonts.composeFamily,
                fontSize = ComponentTokens.fontSize14,
                color = InkTokens.TEXT_TERTIARY,
            ),
            modifier = Modifier.padding(start = 10.dp),
        )
    }
}
