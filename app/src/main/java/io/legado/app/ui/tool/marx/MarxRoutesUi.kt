package io.legado.app.ui.tool.marx

import androidx.compose.foundation.background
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
 * D18 行迹 Tab UI：列马 / 恩两条行迹线到过地点 + 交汇地点。
 *
 * 边界口径：3D 地球仪贴线渲染归 D17 地图壳（见 [MarxRoutes] KDoc），本宿主不造 3D 地球、
 * 不持相机 / 手势态；坐标缺失 / 越界的点已在装载期挡下计数。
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
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            LegendSwatch(dashed = false, label = "马克思 · 暖金实线")
            Spacer(Modifier.width(14.dp))
            LegendSwatch(dashed = true, label = "恩格斯 · 铜虚线")
        }
        result.lines.forEach { line -> RouteLineCard(line) }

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
}

@Composable
private fun LegendSwatch(dashed: Boolean, label: String) {
    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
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
private fun RouteLineCard(line: MarxRoutes.RouteLine) {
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
        BasicText(
            text = line.points.joinToString(" · ") { it.place }.ifBlank { "行迹资料待补" },
            style = TextStyle(fontSize = 12.sp, color = InkTokens.TEXT_SECONDARY, lineHeight = 18.sp),
            modifier = Modifier.padding(top = 6.dp)
        )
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
private fun CrossChip(place: String) {
    Box(
        Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(InkTokens.BRAND_GOLD.copy(alpha = 0.16f))
            .padding(10.dp, 6.dp)
    ) {
        BasicText(
            text = place,
            style = TextStyle(fontSize = 11.sp, color = InkTokens.BRAND_COPPER)
        )
    }
}
