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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.book.read.ink.InkTokens
import io.legado.app.ui.components.InkEmptyState
import io.legado.app.ui.components.contract.ComponentVisualState

/**
 * D18 生平 Tab UI（清单 D18 ①）：底部金线 1818—1883 篆章节点；上半屏本年内容
 * （当年年龄 + 事件 + 同期世界史）；点著作弹半屏 Sheet（核心概念摘要 + 原文摘录）；
 * 右上角「恩」切恩格斯时间轴。数据口径见 [MarxTimeline] / [MarxModels]。
 */

@Composable
internal fun TimelineTab(
    bundle: MarxTimeline.Bundle,
    person: MarxPerson,
    onPersonChange: (MarxPerson) -> Unit,
    onOpenWork: (MarxWork) -> Unit
) {
    val events = MarxTimeline.eventsByPerson(bundle.events, person)
    val works = MarxTimeline.worksByPerson(bundle.works, person)
    val years = MarxTimeline.yearsOf(events, works)
    var selectedYear by remember(person) { mutableStateOf<Int?>(null) }
    val activeYear = selectedYear ?: years.firstOrNull()

    Column(
        Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            PersonToggle(person, onPersonChange)
        }

        if (events.isEmpty() && works.isEmpty()) {
            InkEmptyState(
                message = "暂无该人物生平资料",
                state = ComponentVisualState.EMPTY,
                compact = true
            )
            return
        }

        // 上半屏：选中年的本年内容（年龄 + 事件 + 同期世界史 + 著作年表）。
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
        ) {
            activeYear?.let { year ->
                YearBlock(
                    year = year,
                    events = events.filter { it.year == year },
                    works = works.filter { it.year == year },
                    onOpenWork = onOpenWork
                )
            }
            if (bundle.rejected > 0) {
                BasicText(
                    text = "另有 ${bundle.rejected} 条史料因来源 / 年份不合规未收录",
                    style = TextStyle(fontSize = 10.sp, color = InkTokens.TEXT_TERTIARY),
                    modifier = Modifier.padding(top = 12.dp)
                )
            }
        }

        // 底部金线：篆章节点逐年落位，点选切换上半屏本年内容。
        YearAxis(
            years = years,
            activeYear = activeYear,
            onSelect = { selectedYear = it }
        )
    }
}

@Composable
private fun PersonToggle(person: MarxPerson, onChange: (MarxPerson) -> Unit) {
    Row(horizontalArrangement = Arrangement.End) {
        MarxPerson.entries.forEach { candidate ->
            val isActive = candidate == person
            Box(
                Modifier
                    .padding(start = 8.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(
                        if (isActive) InkTokens.BRAND_GOLD.copy(alpha = 0.18f)
                        else InkTokens.BG_SURFACE
                    )
                    .clickable { onChange(candidate) }
                    .padding(10.dp, 6.dp)
            ) {
                BasicText(
                    text = if (candidate == MarxPerson.MARX) "马克思" else "恩格斯",
                    style = TextStyle(
                        fontSize = 11.sp,
                        color = if (isActive) InkTokens.TEXT_PRIMARY else InkTokens.TEXT_SECONDARY
                    )
                )
            }
        }
    }
}

/** 底部金线 1818—1883 篆章节点轴：金线上逐年落篆章，选中章暖金填底。 */
@Composable
private fun YearAxis(
    years: List<Int>,
    activeYear: Int?,
    onSelect: (Int) -> Unit
) {
    if (years.isEmpty()) return
    Column(Modifier.padding(top = 12.dp)) {
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically
        ) {
            years.forEachIndexed { index, year ->
                val isActive = year == activeYear
                Box(
                    Modifier
                        .width(44.dp)
                        .clickable { onSelect(year) },
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            Modifier
                                .width(9.dp)
                                .height(9.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(
                                    if (isActive) InkTokens.BRAND_GOLD
                                    else InkTokens.TEXT_TERTIARY.copy(alpha = 0.5f)
                                )
                        )
                        BasicText(
                            text = year.toString(),
                            style = TextStyle(
                                fontSize = 9.sp,
                                color = if (isActive) InkTokens.TEXT_PRIMARY else InkTokens.TEXT_TERTIARY,
                                fontFamily = FontFamily.Serif,
                            ),
                            modifier = Modifier.padding(top = 3.dp)
                        )
                    }
                }
                if (index != years.lastIndex) {
                    Box(
                        Modifier
                            .height(1.dp)
                            .width(6.dp)
                            .background(InkTokens.BRAND_GOLD.copy(alpha = 0.5f))
                    )
                }
            }
        }
        // 金线基线（token: BRAND_GOLD）。
        Box(
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(InkTokens.BRAND_GOLD.copy(alpha = 0.35f))
        )
    }
}

@Composable
private fun YearBlock(
    year: Int,
    events: List<MarxEvent>,
    works: List<MarxWork>,
    onOpenWork: (MarxWork) -> Unit
) {
    Column(Modifier.padding(top = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(3.dp).height(16.dp).background(InkTokens.BRAND_GOLD))
            Spacer(Modifier.width(8.dp))
            BasicText(
                text = "$year",
                style = TextStyle(
                    fontSize = 15.sp,
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.SemiBold,
                    color = InkTokens.TEXT_PRIMARY
                )
            )
        }
        events.forEach { EventRow(it) }
        works.forEach { WorkRow(it, onOpenWork) }
    }
}

@Composable
private fun EventRow(event: MarxEvent) {
    Column(Modifier.padding(start = 11.dp, top = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BasicText(
                text = event.text,
                style = TextStyle(fontSize = 12.5.sp, color = InkTokens.TEXT_PRIMARY),
                modifier = Modifier.weight(1f)
            )
            event.age?.let { age ->
                BasicText(
                    text = "${age} 岁",
                    style = TextStyle(fontSize = 10.sp, color = InkTokens.BRAND_COPPER)
                )
            }
        }
        event.worldContext.forEach { context ->
            BasicText(
                text = "同期 · $context",
                style = TextStyle(fontSize = 10.5.sp, color = InkTokens.TEXT_TERTIARY),
                modifier = Modifier.padding(top = 3.dp)
            )
        }
        BasicText(
            text = "来源：${event.source}",
            style = TextStyle(fontSize = 9.sp, color = InkTokens.TEXT_TERTIARY),
            modifier = Modifier.padding(top = 3.dp)
        )
    }
}

@Composable
private fun WorkRow(work: MarxWork, onOpenWork: (MarxWork) -> Unit) {
    Row(
        Modifier
            .padding(start = 11.dp, top = 8.dp)
            .clickable { onOpenWork(work) },
        verticalAlignment = Alignment.CenterVertically
    ) {
        BasicText(
            text = "《${work.title}》",
            style = TextStyle(fontSize = 12.5.sp, fontFamily = FontFamily.Serif, color = InkTokens.TEXT_PRIMARY),
            modifier = Modifier.weight(1f)
        )
        val meta = listOfNotNull(work.kind, work.year.toString()).joinToString(" · ")
        BasicText(
            text = meta,
            style = TextStyle(fontSize = 10.sp, color = InkTokens.BRAND_COPPER)
        )
    }
}

/** 著作半屏 Sheet：核心概念摘要 + 原文摘录 + 来源 / 许可；摘录 / 摘要为空表示待补，不编造。 */
@Composable
internal fun WorkSheet(
    work: MarxWork,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier
            .fillMaxWidth()
            .background(InkTokens.BG_SURFACE)
            .padding(20.dp, 18.dp, 20.dp, 24.dp)
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BasicText(
                    text = "《${work.title}》",
                    style = TextStyle(
                        fontSize = 16.sp,
                        fontFamily = FontFamily.Serif,
                        fontWeight = FontWeight.SemiBold,
                        color = InkTokens.TEXT_PRIMARY
                    ),
                    modifier = Modifier.weight(1f)
                )
                BasicText(
                    text = "关闭",
                    style = TextStyle(fontSize = 11.sp, color = InkTokens.TEXT_SECONDARY),
                    modifier = Modifier.clickable { onDismiss() }
                )
            }
            BasicText(
                text = listOfNotNull(work.kind, work.year.toString()).joinToString(" · "),
                style = TextStyle(fontSize = 10.5.sp, color = InkTokens.BRAND_COPPER),
                modifier = Modifier.padding(top = 5.dp)
            )
            BasicText(
                text = "核心概念摘要",
                style = TextStyle(fontSize = 10.sp, color = InkTokens.TEXT_TERTIARY),
                modifier = Modifier.padding(top = 10.dp)
            )
            BasicText(
                text = work.conceptSummary?.takeIf { it.isNotBlank() } ?: "摘要待核（公版译本节选回源后补录）",
                style = TextStyle(fontSize = 12.sp, color = InkTokens.TEXT_SECONDARY, lineHeight = 18.sp),
                modifier = Modifier.padding(top = 3.dp)
            )
            BasicText(
                text = "原文摘录",
                style = TextStyle(fontSize = 10.sp, color = InkTokens.TEXT_TERTIARY),
                modifier = Modifier.padding(top = 10.dp)
            )
            BasicText(
                text = work.excerpt?.takeIf { it.isNotBlank() } ?: "原文摘录待补",
                style = TextStyle(fontSize = 12.sp, color = InkTokens.TEXT_SECONDARY, lineHeight = 18.sp),
                modifier = Modifier.padding(top = 3.dp)
            )
            BasicText(
                text = "来源：${work.source}",
                style = TextStyle(fontSize = 9.5.sp, color = InkTokens.TEXT_TERTIARY),
                modifier = Modifier.padding(top = 10.dp)
            )
            work.license?.takeIf { it.isNotBlank() }?.let { license ->
                BasicText(
                    text = "许可：$license",
                    style = TextStyle(fontSize = 9.5.sp, color = InkTokens.TEXT_TERTIARY),
                    modifier = Modifier.padding(top = 3.dp)
                )
            }
        }
    }
}
