package io.legado.app.ui.tool.cpc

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
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.book.read.ink.InkTokens

/**
 * 根据地分节 Tab。
 *
 * 根据地清单取自 [CpcTopicData.areas]（base_areas.json）；按建立年份升序落卡，
 * 卡片呈现名号 / 年份 / 层级 / 圈定口径；点卡片进根据地半屏 Sheet。
 * 多边形示意范围与坐标归地图层，本页不投影。
 *
 * @param data 主题快照
 * @param selectedAreaId 当前选中根据地 id；null 未展开 Sheet
 * @param onAreaSelect 点卡片回调
 */
@Composable
fun CpcSectionTab(
    data: CpcTopicData,
    selectedAreaId: String?,
    onAreaSelect: (String) -> Unit,
) {
    val areas = remember(data) { data.areas.sortedBy { it.year ?: Int.MAX_VALUE } }

    Column(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(
                text = "革命根据地",
                style = TextStyle(
                    color = InkTokens.TEXT_PRIMARY,
                    fontSize = 16.sp,
                    fontFamily = InkFonts.composeTitleFamily,
                    fontWeight = FontWeight.Bold,
                ),
            )
            BasicText(
                text = "${areas.size} 处根据地",
                style = TextStyle(color = InkTokens.TEXT_SECONDARY, fontSize = 12.sp),
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
        ) {
            areas.forEach { area ->
                AreaCard(
                    area = area,
                    selected = area.id == selectedAreaId,
                    onClick = { onAreaSelect(area.id) },
                )
            }
            if (areas.isEmpty()) {
                BasicText(
                    text = "根据地数据待核（资产回源后补录）",
                    style = TextStyle(color = InkTokens.TEXT_TERTIARY, fontSize = 11.sp),
                    modifier = Modifier.padding(vertical = 16.dp),
                )
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

/** 根据地卡片：名号 + 年份层级 + 口径摘要；点击进半屏 Sheet。 */
@Composable
private fun AreaCard(area: CpcAreaView, selected: Boolean, onClick: () -> Unit) {
    Column(
        Modifier
            .padding(vertical = 6.dp)
            .background(if (selected) InkTokens.BG_SURFACE else androidx.compose.ui.graphics.Color.Transparent)
            .padding(12.dp)
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(4.dp).height(22.dp).background(InkTokens.COLOR_LINK))
            Spacer(Modifier.width(10.dp))
            Column {
                BasicText(
                    text = area.name,
                    style = TextStyle(color = InkTokens.TEXT_PRIMARY, fontSize = 13.sp),
                )
                val meta = buildList {
                    area.year?.let { add("${it} 年建立") }
                    area.tier?.let { add("层级 $it") }
                }.joinToString(" · ")
                if (meta.isNotBlank()) {
                    BasicText(
                        text = meta,
                        style = TextStyle(color = InkTokens.TEXT_SECONDARY, fontSize = 11.sp),
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
        }
        area.note?.takeIf { it.isNotBlank() }?.let { note ->
            BasicText(
                text = note,
                style = TextStyle(color = InkTokens.TEXT_TERTIARY, fontSize = 10.sp),
                modifier = Modifier.padding(top = 6.dp),
            )
        }
    }
}

/** 根据地半屏 Sheet 内容：年份 / 层级 / 口径说明 / 出处 / 置信度 / 类型。 */
@Composable
internal fun AreaSheetContent(area: CpcAreaView) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        area.year?.let { year -> SheetRow(label = "建立年份", value = year.toString()) }
        area.tier?.let { tier -> SheetRow(label = "层级", value = tier.toString()) }
        area.type?.takeIf { it.isNotBlank() }?.let { type -> SheetRow(label = "范围类型", value = type) }

        Spacer(Modifier.height(10.dp))
        BasicText(
            text = "圈定口径",
            style = TextStyle(color = InkTokens.TEXT_SECONDARY, fontSize = 12.sp, fontFamily = InkFonts.composeFamily),
        )
        BasicText(
            text = area.note?.takeIf { it.isNotBlank() } ?: "口径说明待核（文献方位回源后补录）",
            style = TextStyle(color = InkTokens.TEXT_PRIMARY, fontSize = 13.sp),
            modifier = Modifier.padding(top = 4.dp),
        )

        Spacer(Modifier.height(10.dp))
        area.source?.takeIf { it.isNotBlank() }?.let { source -> SheetRow(label = "出处", value = source) }
        area.confidence?.takeIf { it.isNotBlank() }?.let { confidence ->
            SheetRow(label = "置信度", value = confidence)
        }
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
