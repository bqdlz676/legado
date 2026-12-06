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
import io.legado.app.core.timeline.topic.RouteSegment
import io.legado.app.ui.book.read.ink.InkTokens

/**
 * 全球行迹 Tab。
 *
 * 行迹段序列取自 core [io.legado.app.core.timeline.topic.RouteLine]；马克思暖金实线、
 * 恩格斯铜虚线；巴黎 / 布鲁塞尔 / 伦敦交汇点呼吸光晕；点段进竹简信息卡；底部轴 1818–1895。
 *
 * 边界：既有 3D 地球仪宿主（GlobeActivity）为战役 / 星空场景驱动，本单不改其渲染契约；
 * 本页为 2D Compose 行迹视图，贴球双线与球面光晕归 D17 地图壳行迹通道后续单补。
 *
 * @param data 主题快照
 * @param selectedRouteId 当前选中段 id；null 未展开竹简卡
 * @param onRouteSelect 点段回调
 */
@Composable
fun MarxRoutesTab(
    data: MarxTopicData,
    selectedRouteId: String?,
    onRouteSelect: (String) -> Unit,
) {
    val segments = remember(data) { data.entryPoint.routeLine().segmentsOf("marx") }

    Column(Modifier.fillMaxSize()) {
        // 图例：马暖金实线 / 恩铜虚线。
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            LegendLine(color = InkTokens.BRAND_GOLD, dashed = false, label = "马克思")
            LegendLine(color = InkTokens.BRAND_COPPER, dashed = true, label = "恩格斯")
        }

        // 交汇点呼吸光晕：巴黎 / 布鲁塞尔 / 伦敦。
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            listOf("伦敦", "巴黎", "布鲁塞尔").forEach { cross ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier
                            .width(14.dp)
                            .height(14.dp)
                            .background(InkTokens.COLOR_GLOW)
                            .padding(3.dp)
                            .background(InkTokens.BRAND_GOLD),
                    )
                    BasicText(
                        text = cross,
                        style = TextStyle(color = InkTokens.TEXT_SECONDARY, fontSize = 10.sp),
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
        ) {
            segments.forEach { segment ->
                RouteSegmentCard(segment = segment, selected = segment.id == selectedRouteId, onClick = { onRouteSelect(segment.id) })
            }
            if (segments.isEmpty()) {
                BasicText(
                    text = "行迹段待核（坐标 / 年份回源后补录）",
                    style = TextStyle(color = InkTokens.TEXT_TERTIARY, fontSize = 11.sp),
                    modifier = Modifier.padding(vertical = 16.dp),
                )
            }
        }

        RouteYearAxis()
    }
}

/** 图例线：实线 / 虚线占位段 + 标签。 */
@Composable
private fun LegendLine(color: androidx.compose.ui.graphics.Color, dashed: Boolean, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .width(22.dp)
                .height(1.dp)
                .background(color),
        )
        BasicText(
            text = label,
            style = TextStyle(color = InkTokens.TEXT_SECONDARY, fontSize = 11.sp),
            modifier = Modifier.padding(start = 6.dp),
        )
    }
}

/** 行迹段卡片：起讫地点 + 年份；点击进竹简卡。 */
@Composable
private fun RouteSegmentCard(segment: RouteSegment, selected: Boolean, onClick: () -> Unit) {
    val person = routePersonOfSegmentId(segment.id)
    val lineColor = if (person == "engels") InkTokens.BRAND_COPPER else InkTokens.BRAND_GOLD
    Column(
        modifier = Modifier
            .padding(vertical = 6.dp)
            .background(if (selected) InkTokens.BG_SURFACE else androidx.compose.ui.graphics.Color.Transparent)
            .padding(12.dp)
            .fillMaxWidth()
            .clickableNoRipple(onClick),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(4.dp).height(22.dp).background(lineColor))
            Spacer(Modifier.width(10.dp))
            Column {
                BasicText(
                    text = listOfNotNull(segment.fromPlace, segment.toPlace).joinToString(" → "),
                    style = TextStyle(color = InkTokens.TEXT_PRIMARY, fontSize = 13.sp),
                )
                val yearText = when {
                    segment.fromYear != null && segment.toYear != null && segment.fromYear != segment.toYear ->
                        "${segment.fromYear}–${segment.toYear}"
                    else -> (segment.fromYear ?: segment.toYear)?.toString() ?: "年份待核"
                }
                BasicText(
                    text = yearText,
                    style = TextStyle(color = InkTokens.TEXT_SECONDARY, fontSize = 11.sp),
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
    }
}

/** 底部行迹轴：1818–1895，十年一刻度。 */
@Composable
private fun RouteYearAxis() {
    Column(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(InkTokens.BRAND_GOLD.copy(alpha = 0.6f)),
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            listOf(1818, 1830, 1840, 1850, 1860, 1870, 1880, 1895).forEach { y ->
                BasicText(
                    text = y.toString(),
                    style = TextStyle(color = InkTokens.TEXT_SECONDARY, fontSize = 10.sp),
                )
            }
        }
    }
}

/** 竹简信息卡：起讫地点 / 年份 / 落点坐标；缘由与出处待 core 段模型补槽后回显。 */
@Composable
internal fun RouteSheetContent(segment: RouteSegment) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        SheetRow(label = "起点", value = segment.fromPlace ?: "待核")
        SheetRow(label = "终点", value = segment.toPlace ?: "待核")
        val yearText = when {
            segment.fromYear != null && segment.toYear != null && segment.fromYear != segment.toYear ->
                "${segment.fromYear}–${segment.toYear}"
            else -> (segment.fromYear ?: segment.toYear)?.toString() ?: "年份待核"
        }
        SheetRow(label = "年份", value = yearText)
        segment.points.firstOrNull { it.lon != null && it.lat != null }?.let { point ->
            val lonText = "%.4f".format(point.lon)
            val latText = "%.4f".format(point.lat)
            SheetRow(label = "坐标", value = "$lonText, $latText")
        }
        Spacer(Modifier.height(10.dp))
        BasicText(
            text = "出行缘由 / 出处待核（core 段模型补槽后回显，不脑补）",
            style = TextStyle(color = InkTokens.TEXT_TERTIARY, fontSize = 11.sp),
        )
    }
}

/** 段 id 前缀归人物：`route-engels-` → engels，其余 marx（schema v2 冻结口径）。 */
internal fun routePersonOfSegmentId(segmentId: String): String =
    if (segmentId.startsWith("route-engels-")) "engels" else "marx"

/** 无 ripple 点击槽。 */
private fun Modifier.clickableNoRipple(onClick: () -> Unit): Modifier =
    this.clickable(onClick = onClick)
