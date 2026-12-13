package io.legado.app.ui.tool.marx

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.core.timeline.topic.TimelineEntry
import io.legado.app.core.timeline.topic.TimelineKind
import io.legado.app.ui.book.read.ink.InkTokens
import io.legado.app.ui.components.InkEmptyState

/**
 * 生平时间轴 + 著作年表 Tab。
 *
 * 上半屏：当年内容（人物年龄 / 生平事件 / 同期世界史 / 著作条目）；底部金线轴落篆章年份节点；
 * 右上角「恩 / 马」切换恩格斯 / 马克思轴。著作条目点击进半屏 Sheet。
 *
 * @param data 主题快照（core 归一窗口 + 概念表）
 * @param person 当前轴人物：`marx` / `engels`
 * @param selectedYear 轴上选中年份；null 回落该人物最早有记录年
 * @param onYearSelect 点年份节点回调
 * @param onTogglePerson 切人物回调
 * @param onWorkSelect 点著作条目回调
 */
@Composable
fun MarxTimelineTab(
    data: MarxTopicData,
    person: String,
    selectedYear: Int?,
    onYearSelect: (Int) -> Unit,
    onTogglePerson: () -> Unit,
    onWorkSelect: (TimelineEntry) -> Unit,
) {
    val personEntries = remember(data, person) {
        data.entryPoint.window().all().filter { personOfEntryId(it.id) == person }
    }
    val years = remember(personEntries) {
        personEntries.mapNotNull { it.year }.distinct().sorted()
    }
    val year = selectedYear ?: years.firstOrNull()
    val yearEntries = remember(data, year) {
        if (year == null) emptyList() else data.entryPoint.window().at(year)
    }
    val events = yearEntries.filter { it.kind == TimelineKind.EVENT && personOfEntryId(it.id) == person }
    val worlds = yearEntries.filter { it.kind == TimelineKind.WORLD }
    val works = yearEntries.filter { it.kind == TimelineKind.WORK && personOfEntryId(it.id) == person }
    val birthYear = data.persons[person]?.birthYear
    val age = ageOf(year, birthYear)
    val personLabel = if (person == "engels") "恩格斯" else "马克思"

    Column(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(
                text = buildString {
                    append(year?.toString() ?: "年份待核")
                    age?.let { append(" · $personLabel ${it} 岁") }
                },
                style = TextStyle(
                    color = InkTokens.TEXT_PRIMARY,
                    fontSize = 16.sp,
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.Bold,
                ),
            )
            // 右上角人物切换：马 ⇄ 恩。
            Box(
                modifier = Modifier
                    .padding(4.dp)
                    .background(InkTokens.BRAND_GOLD.copy(alpha = 0.12f))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
                BasicText(
                    text = if (person == "engels") "马 →" else "→ 恩",
                    style = TextStyle(color = InkTokens.BRAND_COPPER, fontSize = 12.sp),
                    modifier = Modifier.clickableNoRipple(onTogglePerson),
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScrollSafe(),
        ) {
            SectionBlock(label = "生平事件", entries = events, clickable = false, onWorkSelect = onWorkSelect)
            SectionBlock(label = "代表著作", entries = works, clickable = true, onWorkSelect = onWorkSelect)
            SectionBlock(label = "同期世界史", entries = worlds, clickable = false, onWorkSelect = onWorkSelect)
            MarxChapterDirectory(chapters = data.chapters)
            Spacer(Modifier.height(16.dp))
        }

        GoldYearAxis(years = years, selectedYear = year, onYearSelect = onYearSelect)
    }
}

/** 小节块：标签 + 条目行；`clickable` 为 true 时整行进著作 Sheet（仅著作块）。 */
@Composable
private fun SectionBlock(
    label: String,
    entries: List<TimelineEntry>,
    clickable: Boolean,
    onWorkSelect: (TimelineEntry) -> Unit,
) {
    if (entries.isEmpty()) return
    BasicText(
        text = label,
        style = TextStyle(
            color = InkTokens.TEXT_SECONDARY,
            fontSize = 12.sp,
            fontFamily = FontFamily.Serif,
        ),
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
    )
    entries.forEach { entry ->
        Column(
            Modifier
                .padding(horizontal = 16.dp, vertical = 5.dp)
                .then(if (clickable) Modifier.clickableNoRipple { onWorkSelect(entry) } else Modifier),
        ) {
            BasicText(
                text = entry.title,
                style = TextStyle(color = InkTokens.TEXT_PRIMARY, fontSize = 13.sp),
            )
            entry.detail?.takeIf { it.isNotBlank() }?.let { detail ->
                BasicText(
                    text = detail,
                    style = TextStyle(color = InkTokens.TEXT_SECONDARY, fontSize = 11.sp),
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            entry.place?.takeIf { it.isNotBlank() }?.let { place ->
                BasicText(
                    text = "地点：$place",
                    style = TextStyle(color = InkTokens.TEXT_TERTIARY, fontSize = 10.sp),
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
    }
}

/**
 * 章节目录 section：选读件章节按资产源序列出（章节名 / 所属部分卷次 / 序号）。
 * 空表回落既有 [InkEmptyState] 内置空态文案；缺地点条目展示封闭兜底文案，不补假地名。
 * 颜色只取 [InkTokens] 语义槽，不另造色值。
 */
@Composable
private fun MarxChapterDirectory(chapters: List<MarxChapterView>) {
    if (chapters.isEmpty()) {
        InkEmptyState(message = "", compact = true)
        return
    }
    BasicText(
        text = "章节目录",
        style = TextStyle(
            color = InkTokens.TEXT_SECONDARY,
            fontSize = 12.sp,
            fontFamily = FontFamily.Serif,
        ),
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
    )
    chapters.forEach { chapter ->
        Column(
            Modifier.padding(horizontal = 16.dp, vertical = 5.dp),
        ) {
            BasicText(
                text = "${chapter.ordinal}. ${chapter.title}",
                style = TextStyle(color = InkTokens.TEXT_PRIMARY, fontSize = 13.sp),
            )
            listOfNotNull(chapter.work, chapter.place)
                .joinToString(" · ")
                .takeIf { it.isNotBlank() }
                ?.let { subtitle ->
                    BasicText(
                        text = subtitle,
                        style = TextStyle(color = InkTokens.TEXT_TERTIARY, fontSize = 11.sp),
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
        }
    }
}

/**
 * 底部金线时间轴：金线横贯，年份以篆章节点落点；点击节点选年。
 * 年份集合取自 core 窗口归一后的条目年键，不另造年份表。
 */
@Composable
private fun GoldYearAxis(
    years: List<Int>,
    selectedYear: Int?,
    onYearSelect: (Int) -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(InkTokens.BRAND_GOLD.copy(alpha = 0.6f)),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            years.forEach { y ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier
                            .width(8.dp)
                            .height(8.dp)
                            .background(
                                if (y == selectedYear) InkTokens.BRAND_GOLD else InkTokens.TEXT_TERTIARY,
                            ),
                    )
                    BasicText(
                        text = y.toString(),
                        style = TextStyle(
                            color = if (y == selectedYear) InkTokens.BRAND_GOLD else InkTokens.TEXT_SECONDARY,
                            fontSize = 10.sp,
                        ),
                        modifier = Modifier
                            .padding(top = 4.dp)
                            .clickableNoRipple { onYearSelect(y) },
                    )
                }
            }
        }
    }
}

/** 著作半屏 Sheet 内容：核心概念摘要（缺考待核）+ 原文摘录 + 出处。 */
@Composable
internal fun WorkSheetContent(entry: TimelineEntry) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        entry.year?.let { year ->
            SheetRow(label = "年份", value = year.toString())
        }
        entry.place?.takeIf { it.isNotBlank() }?.let { place ->
            SheetRow(label = "地点", value = place)
        }
        entry.source?.takeIf { it.isNotBlank() }?.let { source ->
            SheetRow(label = "出处", value = source)
        }
        entry.confidence?.takeIf { it.isNotBlank() }?.let { confidence ->
            SheetRow(label = "置信度", value = confidence)
        }

        Spacer(Modifier.height(10.dp))
        BasicText(
            text = "核心概念摘要",
            style = TextStyle(color = InkTokens.TEXT_SECONDARY, fontSize = 12.sp, fontFamily = FontFamily.Serif),
        )
        BasicText(
            text = "摘要待核（公版译本节选回源后补录）",
            style = TextStyle(color = InkTokens.TEXT_TERTIARY, fontSize = 11.sp),
            modifier = Modifier.padding(top = 4.dp),
        )

        Spacer(Modifier.height(10.dp))
        BasicText(
            text = "原文摘录",
            style = TextStyle(color = InkTokens.TEXT_SECONDARY, fontSize = 12.sp, fontFamily = FontFamily.Serif),
        )
        BasicText(
            text = entry.detail?.takeIf { it.isNotBlank() } ?: "摘录待核（公版原文回源后补录）",
            style = TextStyle(color = InkTokens.TEXT_PRIMARY, fontSize = 13.sp),
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

/** Sheet 单行：标签 + 值。 */
@Composable
internal fun SheetRow(label: String, value: String) {
    Row(Modifier.padding(vertical = 3.dp)) {
        BasicText(
            text = "$label：",
            style = TextStyle(color = InkTokens.TEXT_SECONDARY, fontSize = 11.sp),
        )
        BasicText(
            text = value,
            style = TextStyle(color = InkTokens.TEXT_PRIMARY, fontSize = 11.sp),
        )
    }
}

/** 竖向滚动安全壳：内容超高时可滚，空态不崩。 */
@Composable
private fun Modifier.verticalScrollSafe(): Modifier =
    this.verticalScroll(rememberScrollState())

/** 无 ripple 点击口径（与卡片既有手势一致的轻量回调槽）。 */
private fun Modifier.clickableNoRipple(onClick: () -> Unit): Modifier =
    this.clickable(onClick = onClick)
