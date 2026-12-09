package io.legado.app.ui.video.ink

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.book.read.ink.frostedSurface
import io.legado.app.ui.book.read.ink.InkTokens

/** 浮层面板种类：倍速 / 清晰度；None 表示面板收起。 */
enum class VideoPanelKind { None, Speed, Clarity }

/** 倍速档位表；与内核原 ChoiceSpeedDialog 口径一致，不引入额外档位。 */
private val SPEED_OPTIONS = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f, 2.5f, 3.0f)

/**
 * 倍速磨砂面板：绢帛磨砂底 + 暖金选中态，竖排档位。
 * @param current 当前倍速；@param onPick 选定后回写桥接层并收起面板。
 */
@Composable
fun SpeedPanel(
    current: Float,
    onPick: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .width(168.dp)
            .clip(RoundedCornerShape(12.dp))
            .frostedSurfacePanel()
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        SPEED_OPTIONS.forEach { speed ->
            val selected = speed == current
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onPick(speed) }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                BasicText(
                    text = "${speed}×",
                    style = TextStyle(
                        color = if (selected) InkTokens.BRAND_GOLD else InkTokens.BG_PAGE,
                        fontSize = 15.sp,
                        fontFamily = FontFamily.Serif,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        letterSpacing = 1.sp,
                    ),
                )
                if (selected) {
                    BasicText(
                        text = "已选",
                        style = TextStyle(
                            color = InkTokens.BRAND_GOLD,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Serif,
                        ),
                    )
                }
            }
        }
    }
}

/**
 * 清晰度磨砂面板。
 * 内核当前未暴露轨道清晰度列表，[qualities] 为空时壳层不渲染入口；
 * 面板结构预留，待内核给出 track 分组后直接灌数据，不改壳层布局。
 */
@Composable
fun ClarityPanel(
    qualities: List<String>,
    current: String?,
    onPick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (qualities.isEmpty()) return
    Column(
        modifier = modifier
            .width(168.dp)
            .clip(RoundedCornerShape(12.dp))
            .frostedSurfacePanel()
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        qualities.forEach { quality ->
            val selected = quality == current
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onPick(quality) }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BasicText(
                    text = quality,
                    style = TextStyle(
                        color = if (selected) InkTokens.BRAND_GOLD else InkTokens.BG_PAGE,
                        fontSize = 15.sp,
                        fontFamily = FontFamily.Serif,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    ),
                )
            }
        }
    }
}

/** 磨砂面板底：复用阅读页磨砂修饰符；深色绢帛面压在视频之上，不做 Material 卡片底。 */
private fun Modifier.frostedSurfacePanel(): Modifier = this
    .background(InkTokens.BG_OVERLAY)
    .then(Modifier.frostedSurface(RoundedCornerShape(12.dp)))
