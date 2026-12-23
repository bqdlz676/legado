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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.core.timeline.topic.TimelineEntry
import io.legado.app.core.timeline.topic.TimelineKind
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.book.read.ink.InkTokens
import io.legado.app.ui.components.InkBottomSheet
import io.legado.app.ui.components.InkEmptyState

/**
 * 生平时间轴 + 著作年表 Tab。
 *
 * 上半屏：当年内容（人物年龄 / 生平事件 / 同期世界史 / 著作条目）；底部金线轴落篆章年份节点；
 * 右上角「恩 / 马」切换恩格斯 / 马克思轴。著作条目与章节目录章节行点击各进半屏 Sheet；
 * 章节目录按 work 卷分组折叠（默认全展开），折叠态 remember 在本屏内；章节选中锚点由上层
 * 章节导航状态持有，本屏件只做受控渲染。
 *
 * @param data 主题快照（core 归一窗口 + 概念表）
 * @param person 当前轴人物：`marx` / `engels`
 * @param selectedYear 轴上选中年份；null 回落该人物最早有记录年
 * @param onYearSelect 点年份节点回调
 * @param onTogglePerson 切人物回调
 * @param onWorkSelect 点著作条目回调
 * @param selectedChapterId 当前选中章节 id；null 未展开章节浮层（来自章节导航状态）
 * @param onChapterSelect 点章节 / 收口章节浮层回调；null 表示收口
 */
@Composable
fun MarxTimelineTab(
    data: MarxTopicData,
    person: String,
    selectedYear: Int?,
    onYearSelect: (Int) -> Unit,
    onTogglePerson: () -> Unit,
    onWorkSelect: (TimelineEntry) -> Unit,
    selectedChapterId: String?,
    onChapterSelect: (String?) -> Unit,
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

    // 章节锚点来自上层导航状态；卷分组折叠态在本屏内闭环。
    val chapterGroups = remember(data.chapters) { groupChaptersByWork(data.chapters) }
    val selectedChapter = remember(selectedChapterId, data.chapters) {
        data.chapters.firstOrNull { it.id == selectedChapterId }
    }

    Box(Modifier.fillMaxSize()) {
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
                    fontFamily = InkFonts.composeTitleFamily,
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
            MarxChapterDirectory(
                groups = chapterGroups,
                onChapterSelect = { onChapterSelect(it.id) },
            )
            Spacer(Modifier.height(16.dp))
        }

        GoldYearAxis(years = years, selectedYear = year, onYearSelect = onYearSelect)
    }

    // 章节目录半屏 Sheet：章标题（浮层标题槽）+ 所属卷 + 条目数 + 卷内选读章节清单；
    // 清单为空回落封闭占位文案，不造空白态。
    InkBottomSheet(
        visible = selectedChapterId != null,
        onDismiss = { onChapterSelect(null) },
        title = selectedChapter?.title.orEmpty(),
    ) {
        selectedChapter?.let { chapter ->
            ChapterSheetContent(
                chapter = chapter,
                group = groupOfChapter(chapter, chapterGroups),
            )
        }
    }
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
            fontFamily = InkFonts.composeFamily,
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
 * 章节目录 section：选读章节按 work 卷分组列示；卷头一行（卷名 + 章数）点击折叠 / 展开，
 * 默认全展开；章节行点击进章节目录半屏 Sheet。空表回落既有 [InkEmptyState] 内置空态文案。
 * 颜色只取 [InkTokens] 语义槽，不另造色值；折叠态 remember 在本屏内，不进 VM。
 */
@Composable
private fun MarxChapterDirectory(
    groups: List<MarxChapterGroup>,
    onChapterSelect: (MarxChapterView) -> Unit,
) {
    if (groups.isEmpty()) {
        InkEmptyState(message = "", compact = true)
        return
    }
    // 折叠卷头标签集合；默认空集即全展开，点卷头在集合内 / 外翻转。
    val collapsed = remember { mutableStateOf<Set<String>>(emptySet()) }

    BasicText(
        text = "章节目录",
        style = TextStyle(
            color = InkTokens.TEXT_SECONDARY,
            fontSize = 12.sp,
            fontFamily = InkFonts.composeFamily,
        ),
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
    )
    groups.forEach { group ->
        val isCollapsed = group.workLabel in collapsed.value
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickableNoRipple {
                    collapsed.value = if (isCollapsed) {
                        collapsed.value - group.workLabel
                    } else {
                        collapsed.value + group.workLabel
                    }
                }
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(
                text = if (isCollapsed) "▸ " else "▾ ",
                style = TextStyle(color = InkTokens.BRAND_GOLD, fontSize = 12.sp),
            )
            BasicText(
                text = group.workLabel,
                style = TextStyle(
                    color = InkTokens.TEXT_PRIMARY,
                    fontSize = 13.sp,
                    fontFamily = InkFonts.composeTitleFamily,
                    fontWeight = FontWeight.Bold,
                ),
                modifier = Modifier.weight(1f),
            )
            BasicText(
                text = "${group.chapterCount} 章",
                style = TextStyle(color = InkTokens.TEXT_TERTIARY, fontSize = 11.sp),
            )
        }
        if (!isCollapsed) {
            group.chapters.forEach { chapter ->
                Column(
                    Modifier
                        .padding(horizontal = 16.dp, vertical = 5.dp)
                        .clickableNoRipple { onChapterSelect(chapter) },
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
    }
}

/**
 * 章节目录半屏 Sheet 内容：所属卷 + 条目数 + 卷内选读章节清单；当前章以品牌金标出。
 * 清单为空回落封闭占位文案 [CHAPTER_ENTRIES_PENDING]，不造空白态、不补假条目。
 */
@Composable
internal fun ChapterSheetContent(chapter: MarxChapterView, group: MarxChapterGroup?) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        val workLabel = group?.workLabel
            ?: chapter.work?.takeIf { it.isNotBlank() }
            ?: WORK_UNKNOWN
        SheetRow(label = "所属卷", value = workLabel)
        SheetRow(label = "条目数", value = (group?.chapterCount ?: 0).toString())
        chapter.year?.let { year -> SheetRow(label = "年份", value = year.toString()) }
        chapter.place.takeIf { it.isNotBlank() && it != PLACE_UNKNOWN }?.let { place ->
            SheetRow(label = "地点", value = place)
        }

        Spacer(Modifier.height(10.dp))
        BasicText(
            text = "卷内选读章节",
            style = TextStyle(
                color = InkTokens.TEXT_SECONDARY,
                fontSize = 12.sp,
                fontFamily = InkFonts.composeFamily,
            ),
        )
        val entries = group?.chapters.orEmpty()
        if (entries.isEmpty()) {
            InkEmptyState(message = CHAPTER_ENTRIES_PENDING, compact = true)
        } else {
            entries.forEach { item ->
                BasicText(
                    text = "${item.ordinal}. ${item.title}",
                    style = TextStyle(
                        color = if (item.id == chapter.id) InkTokens.BRAND_GOLD else InkTokens.TEXT_PRIMARY,
                        fontSize = 12.sp,
                    ),
                    modifier = Modifier.padding(vertical = 3.dp),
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
            style = TextStyle(color = InkTokens.TEXT_SECONDARY, fontSize = 12.sp, fontFamily = InkFonts.composeFamily),
        )
        BasicText(
            text = "摘要待核（公版译本节选回源后补录）",
            style = TextStyle(color = InkTokens.TEXT_TERTIARY, fontSize = 11.sp),
            modifier = Modifier.padding(top = 4.dp),
        )

        Spacer(Modifier.height(10.dp))
        BasicText(
            text = "原文摘录",
            style = TextStyle(color = InkTokens.TEXT_SECONDARY, fontSize = 12.sp, fontFamily = InkFonts.composeFamily),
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
