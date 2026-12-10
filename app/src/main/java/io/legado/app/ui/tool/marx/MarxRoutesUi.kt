package io.legado.app.ui.tool.marx

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
 * D18 行迹 Tab UI（清单 D18 ③）：马暖金实线 / 恩铜虚线两条行迹线；巴黎 / 布鲁塞尔 / 伦敦
 * 交汇点呼吸光晕；点节点竹简信息卡；底部时间轴 1818—1895。
 *
 * 边界口径：3D 地球仪贴线渲染归 D17 地图壳（见 [MarxRoutes] KDoc），本宿主不造 3D 地球、
 * 不持相机 / 手势态；坐标缺失 / 越界的点已在装载期挡下计数。本页为坐标 / 年份 / 出处数据视图。
 */

@Composable
internal fun RoutesTab(result: MarxRoutes.Result) {
    if (result.lines.all { it.points.isEmpty() }) {
        InkEmptyState(
            message = "行迹资料待补",
            state = ComponentVisualState.EMPTY,
            modifier = Modifier.fillMaxSize()
        )
        return
    }
    var selectedPoint by remember { mutableStateOf<MarxRoutePoint?>(null) }
    var axisYear by remember { mutableStateOf<Int?>(null) }

    val allPoints = result.lines.flatMap { it.points }
    val axisYears = remember(allPoints) {
        allPoints.mapNotNull { listOfNotNull(it.fromYear, it.toYear) }.flatten().distinct().sorted()
    }

    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                LegendSwatch(dashed = false, label = "马克思 · 暖金实线")
                Spacer(Modifier.width(14.dp))
                LegendSwatch(dashed = true, label = "恩格斯 · 铜虚线")
            }
            result.lines.forEach { line ->
                RouteLineCard(
                    line = line,
                    activeYear = axisYear,
                    onOpenPoint = { selectedPoint = it }
                )
            }

            if (result.crossPoints.isNotEmpty()) {
                BasicText(
                    text = "交汇地点",
                    style = TextStyle(
                        fontSize = 13.sp,
                        fontFamily = FontFamily.Serif,
                        fontWeight = FontWeight.SemiBold,
                        color = InkTokens.TEXT_PRIMARY
                    ),
                    modifier = Modifier.padding(top = 16.dp)
                )
                Row(
                    Modifier.padding(top = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    result.crossPoints.forEach { place -> CrossChip(place) }
                }
            }

            BasicText(
                text = "3D 地球仪贴线渲染由地图模块（D17）舆图壳呈现；本页列坐标与到过地点。",
                style = TextStyle(fontSize = 10.sp, color = InkTokens.TEXT_TERTIARY),
                modifier = Modifier.padding(top = 16.dp)
            )
            if (result.droppedPoints > 0) {
                BasicText(
                    text = "另有 ${result.droppedPoints} 个坐标缺失 / 越界的行迹点未收录",
                    style = TextStyle(fontSize = 10.sp, color = InkTokens.TEXT_TERTIARY),
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }

        // 底部时间轴 1818—1895：选年高亮当年在住行迹点；再点同年复位全量。
        RouteYearAxis(
            years = axisYears,
            activeYear = axisYear,
            onSelect = { axisYear = if (it == axisYear) null else it },
            modifier = Modifier.align(Alignment.BottomCenter)
        )

        selectedPoint?.let { point ->
            RoutePointCard(
                point = point,
                onDismiss = { selectedPoint = null },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 64.dp)
            )
        }
    }
}

@Composable
private fun LegendSwatch(dashed: Boolean, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .width(18.dp)
                .height(2.dp)
                .background(if (dashed) InkTokens.BRAND_COPPER else InkTokens.BRAND_GOLD)
        )
        Spacer(Modifier.width(6.dp))
        BasicText(
            text = label,
            style = TextStyle(fontSize = 10.5.sp, color = InkTokens.TEXT_SECONDARY)
        )
    }
}

@Composable
private fun RouteLineCard(
    line: MarxRoutes.RouteLine,
    activeYear: Int?,
    onOpenPoint: (MarxRoutePoint) -> Unit
) {
    val visible = MarxRoutes.activeInYear(line.points, activeYear)
    Column(
        Modifier
            .padding(top = 14.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(InkTokens.BG_SURFACE)
            .padding(14.dp)
    ) {
        BasicText(
            text = if (line.person == MarxPerson.MARX) "马克思行迹" else "恩格斯行迹",
            style = TextStyle(
                fontSize = 14.sp,
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.SemiBold,
                color = InkTokens.TEXT_PRIMARY
            )
        )
        if (visible.isEmpty()) {
            BasicText(
                text = activeYear?.let { "$it 年前后无在住行迹点" } ?: "行迹资料待补",
                style = TextStyle(fontSize = 12.sp, color = InkTokens.TEXT_TERTIARY),
                modifier = Modifier.padding(top = 6.dp)
            )
        } else {
            visible.forEach { point ->
                PointRow(point = point, onClick = { onOpenPoint(point) })
            }
        }
        val firstYear = line.points.mapNotNull { it.fromYear }.minOrNull()
        val lastYear = line.points.mapNotNull { it.toYear }.maxOrNull()
        if (firstYear != null && lastYear != null) {
            BasicText(
                text = "$firstYear—$lastYear",
                style = TextStyle(fontSize = 10.sp, color = InkTokens.BRAND_COPPER),
                modifier = Modifier.padding(top = 6.dp)
            )
        }
    }
}

@Composable
private fun PointRow(point: MarxRoutePoint, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BasicText(
            text = point.place,
            style = TextStyle(fontSize = 12.5.sp, fontFamily = FontFamily.Serif, color = InkTokens.TEXT_PRIMARY),
            modifier = Modifier.weight(1f)
        )
        BasicText(
            text = yearRange(point),
            style = TextStyle(fontSize = 10.sp, color = InkTokens.BRAND_COPPER)
        )
    }
}

/** 交汇点呼吸光晕：无限往返透明度，暖金底 + 铜色字；纯 Compose 动画，不持壳内相机态。 */
@Composable
private fun CrossChip(place: String) {
    val transition = rememberInfiniteTransition(label = "cross-glow")
    val glowAlpha by transition.animateFloat(
        initialValue = 0.22f,
        targetValue = 0.55f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1600),
            repeatMode = RepeatMode.Reverse
        ),
        label = "glow-alpha"
    )
    Box(
        Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(InkTokens.BRAND_GOLD.copy(alpha = glowAlpha))
            .padding(10.dp, 6.dp)
    ) {
        BasicText(
            text = place,
            style = TextStyle(fontSize = 11.sp, color = InkTokens.BRAND_COPPER)
        )
    }
}

/** 底部时间轴 1818—1895：金线 + 篆章节点，点选按年过滤；两端标史年窗口。 */
@Composable
private fun RouteYearAxis(
    years: List<Int>,
    activeYear: Int?,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier
            .fillMaxWidth()
            .background(InkTokens.BG_PAGE)
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BasicText(
                text = "1818",
                style = TextStyle(fontSize = 9.sp, color = InkTokens.TEXT_TERTIARY),
                modifier = Modifier.padding(end = 6.dp)
            )
            years.forEachIndexed { index, year ->
                val isActive = year == activeYear
                Box(
                    Modifier
                        .width(40.dp)
                        .clickable { onSelect(year) },
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            Modifier
                                .width(8.dp)
                                .height(8.dp)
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
                            )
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
            BasicText(
                text = "1895",
                style = TextStyle(fontSize = 9.sp, color = InkTokens.TEXT_TERTIARY),
                modifier = Modifier.padding(start = 6.dp)
            )
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(InkTokens.BRAND_GOLD.copy(alpha = 0.35f))
        )
    }
}

/** 竹简信息卡：地名 / 人物 / 在住年份 / 备注 / 出处许可；点节点弹出。 */
@Composable
private fun RoutePointCard(
    point: MarxRoutePoint,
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
                    text = point.place,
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
                text = listOfNotNull(
                    if (point.person == MarxPerson.MARX) "马克思" else "恩格斯",
                    yearRange(point).takeIf { it != "年份待考" }
                ).joinToString(" · "),
                style = TextStyle(fontSize = 10.5.sp, color = InkTokens.BRAND_COPPER),
                modifier = Modifier.padding(top = 5.dp)
            )
            point.note?.takeIf { it.isNotBlank() }?.let { note ->
                BasicText(
                    text = note,
                    style = TextStyle(fontSize = 12.sp, color = InkTokens.TEXT_SECONDARY, lineHeight = 18.sp),
                    modifier = Modifier.padding(top = 10.dp)
                )
            }
            point.source?.takeIf { it.isNotBlank() }?.let { source ->
                BasicText(
                    text = "来源：$source",
                    style = TextStyle(fontSize = 9.5.sp, color = InkTokens.TEXT_TERTIARY),
                    modifier = Modifier.padding(top = 10.dp)
                )
            }
            point.license?.takeIf { it.isNotBlank() }?.let { license ->
                BasicText(
                    text = "许可：$license",
                    style = TextStyle(fontSize = 9.5.sp, color = InkTokens.TEXT_TERTIARY),
                    modifier = Modifier.padding(top = 3.dp)
                )
            }
        }
    }
}

private fun yearRange(point: MarxRoutePoint): String {
    val from = point.fromYear
    val to = point.toYear
    return when {
        from != null && to != null -> "$from—$to"
        from != null -> "$from 起"
        else -> "年份待考"
    }
}
