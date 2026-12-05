package io.legado.app.ui.tool.marx

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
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
 * D18 生平 Tab UI：事件 + 著作按年分组；右上角马 / 恩格斯切换；点著作弹半屏 Sheet
 * （核心概念摘要 + 原文摘录 + 来源 / 许可）。数据口径见 [MarxTimeline] / [MarxModels]。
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
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        PersonToggle(person, onPersonChange)
        if (events.isEmpty() && works.isEmpty()) {
            InkEmptyState(
                message = "暂无该人物生平资料",
                state = ComponentVisualState.EMPTY,
                compact = true
            )
            return
        }
        val years = (events.map { it.year } + works.map { it.year }).distinct().sorted()
        years.forEach { year ->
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
}

@Composable
private fun PersonToggle(person: MarxPerson, onChange: (MarxPerson) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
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

@Composable
private fun YearBlock(
    year: Int,
    events: List<MarxEvent>,
    works: List<MarxWork>,
    onOpenWork: (MarxWork) -> Unit
) {
    Column(Modifier.padding(top = 14.dp)) {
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

/** 著作半屏 Sheet：核心概念摘要 + 原文摘录 + 来源 / 许可；摘录为空表示待补，不编造。 */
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
                text = work.excerpt?.takeIf { it.isNotBlank() } ?: "原文摘录待补",
                style = TextStyle(fontSize = 12.sp, color = InkTokens.TEXT_SECONDARY, lineHeight = 18.sp),
                modifier = Modifier.padding(top = 10.dp)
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
