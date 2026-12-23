package io.legado.app.ui.tool.cpc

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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.core.timeline.topic.TimelineEntry
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.book.read.ink.InkTokens

/**
 * 党史大事年表 Tab。
 *
 * 上半屏：选中年份的史事条目；底部金线轴落篆章年份节点；点条目进半屏 Sheet。
 * 年份集合取自 core 窗口归一后的条目年键，不另造年份表。
 *
 * @param data 主题快照（core 归一窗口）
 * @param selectedEventId 当前选中条目 id；null 表示未展开 Sheet
 * @param onEventSelect 点条目回调
 */
@Composable
fun CpcTimelineTab(
    data: CpcTopicData,
    selectedEventId: String?,
    onEventSelect: (String) -> Unit,
) {
    var selectedYear by remember { mutableStateOf<Int?>(null) }
    val entries = remember(data) { data.entryPoint.window().all() }
    val years = remember(entries) { entries.mapNotNull { it.year }.distinct().sorted() }
    val year = selectedYear ?: years.firstOrNull()
    val yearEntries = remember(data, year) {
        if (year == null) emptyList() else data.entryPoint.window().at(year)
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(
                text = year?.toString() ?: "年份待核",
                style = TextStyle(
                    color = InkTokens.TEXT_PRIMARY,
                    fontSize = 16.sp,
                    fontFamily = InkFonts.composeTitleFamily,
                    fontWeight = FontWeight.Bold,
                ),
            )
            BasicText(
                text = "${yearEntries.size} 则史事",
                style = TextStyle(color = InkTokens.TEXT_SECONDARY, fontSize = 12.sp),
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
        ) {
            yearEntries.forEach { entry ->
                EventRow(entry = entry, selected = entry.id == selectedEventId, onClick = {
                    onEventSelect(entry.id)
                })
            }
            if (yearEntries.isEmpty()) {
                BasicText(
                    text = "该年份史事待核（资产回源后补录）",
                    style = TextStyle(color = InkTokens.TEXT_TERTIARY, fontSize = 11.sp),
                    modifier = Modifier.padding(vertical = 16.dp),
                )
            }
            Spacer(Modifier.height(16.dp))
        }

        GoldYearAxis(years = years, selectedYear = year, onYearSelect = { selectedYear = it })
    }
}

/** 史事条目行：标题 + 摘要 + 地点；点击进年表 Sheet。 */
@Composable
private fun EventRow(entry: TimelineEntry, selected: Boolean, onClick: () -> Unit) {
    Column(
        Modifier
            .padding(vertical = 5.dp)
            .background(if (selected) InkTokens.BG_SURFACE else androidx.compose.ui.graphics.Color.Transparent)
            .padding(12.dp)
            .fillMaxWidth()
            .clickable(onClick = onClick),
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
                            .clickable { onYearSelect(y) },
                    )
                }
            }
        }
    }
}

/** 年表半屏 Sheet 内容：年月日 / 地点 / 摘要 / 出处 / 置信度。 */
@Composable
internal fun EventSheetContent(entry: TimelineEntry) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        entry.year?.let { year ->
            val dateText = buildString {
                append(year)
                entry.month?.let { append("-").append(it.toString().padStart(2, '0')) }
                entry.day?.let { append("-").append(it.toString().padStart(2, '0')) }
            }
            SheetRow(label = "日期", value = dateText)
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
            text = "史事摘要",
            style = TextStyle(color = InkTokens.TEXT_SECONDARY, fontSize = 12.sp, fontFamily = InkFonts.composeFamily),
        )
        BasicText(
            text = entry.detail?.takeIf { it.isNotBlank() } ?: "摘要待核（公开史料回源后补录）",
            style = TextStyle(color = InkTokens.TEXT_PRIMARY, fontSize = 13.sp),
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

/** Sheet 单行：标签 + 值。 */
@Composable
private fun SheetRow(label: String, value: String) {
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
