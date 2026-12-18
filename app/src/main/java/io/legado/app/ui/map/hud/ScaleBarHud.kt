package io.legado.app.ui.map.hud

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.sp
import io.legado.app.ui.components.ComponentTokens

/**
 * 比例尺条 HUD（MAP-HUD-01 独立成层）。
 *
 * 〔分层断言〕本件是纯 Compose 叠加层：不读 3D 渲染帧数据、不持渲染句柄，入参为外部算好的
 * [ScaleBarMeasure.ScaleBarView] 快照；关闭 3D 层时本件仍可按入参独立显示（断言①），也不参与
 * 3D 帧预算（断言②）。
 *
 * 〔kill switch〕显隐由外部 [visible] 控制；换算非法落 [ScaleBarMeasure.ScaleBarView.Invalid]
 * 时本件不挂载任何节点，不遮地图。
 *
 * 〔视觉口径〕色 / 间距 / 圆角 / 线宽全部走 [ComponentTokens] 既有槽；文案字阶沿用地图叠加层
 * 12.sp 衬线口径；无 emoji 图标，刻度以形状线条表达。
 *
 * 预留：图例 LegendHud、罗盘 CompassHud 不在本批，槽位与预算见 [HudControlBudget]。
 */
@Composable
internal fun ScaleBarHud(
    view: ScaleBarMeasure.ScaleBarView,
    visible: Boolean,
    modifier: Modifier = Modifier,
) {
    // kill switch：隐藏态或非法输入直接不挂载，容器不占位、不遮地图。
    if (!visible || view !is ScaleBarMeasure.ScaleBarView.Ready) return

    val density = LocalDensity.current
    val barWidthDp = with(density) { view.barPx.toFloat().toDp() }

    Column(
        modifier = modifier
            .background(
                color = ComponentTokens.bgSurface,
                shape = RoundedCornerShape(ComponentTokens.chipRadius),
            )
            .padding(ComponentTokens.spaceSm)
            .semantics { contentDescription = "比例尺 ${view.labelText}" },
        verticalArrangement = Arrangement.spacedBy(ComponentTokens.spaceXs),
        horizontalAlignment = Alignment.Start,
    ) {
        BasicText(
            text = view.labelText,
            style = TextStyle(
                color = ComponentTokens.textSecondary,
                fontSize = 12.sp,
                fontFamily = FontFamily.Serif,
            ),
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            // 左端刻度竖线
            Box(
                Modifier
                    .width(ComponentTokens.borderWidth)
                    .height(ComponentTokens.thumbRadius.times(3))
                    .background(ComponentTokens.brandGold),
            )
            // 主刻度条：宽由纯 JVM 核心算出的 px 经密度折算
            Box(
                Modifier
                    .width(barWidthDp)
                    .height(ComponentTokens.thumbRadius.times(2))
                    .background(ComponentTokens.brandGold),
            )
            // 右端刻度竖线
            Box(
                Modifier
                    .width(ComponentTokens.borderWidth)
                    .height(ComponentTokens.thumbRadius.times(3))
                    .background(ComponentTokens.brandGold),
            )
        }
    }
}
