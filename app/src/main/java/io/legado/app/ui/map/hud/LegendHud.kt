package io.legado.app.ui.map.hud

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.components.ComponentTokens

/**
 * 图例 HUD（MAP-HUD-01 独立成层）。
 *
 * 〔分层断言〕纯 Compose 叠加层：不读 3D 渲染帧状态，条目与色值由 [LegendModel] 纯 JVM 口径
 * 给出；关闭 3D 层时本件仍可按入参独立显示，不参与 3D 帧预算。
 *
 * 〔展开 / 收起〕收起态只留摘要条，展开态按 [LegendModel.DEFAULT_MAX_VISIBLE] 上限截断；
 * 切换按钮热区横纵均不小于全站最小触控档 48dp。
 *
 * 〔kill switch〕[visible] 为 false 或条目表为空时不挂载节点，不占位、不遮地图；构建失败的
 * 空表由 [LegendModel.buildSafe] 兜底，本件不再二次兜底渲染。
 *
 * 〔视觉口径〕色 / 间距 / 圆角全走 [ComponentTokens] 既有槽；无 emoji 图标，展开箭头以
 * 排印三角字符表达。
 */
@Composable
internal fun LegendHud(
    entries: List<LegendModel.LegendEntry>,
    expanded: Boolean,
    visible: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    maxVisible: Int = LegendModel.DEFAULT_MAX_VISIBLE,
) {
    // kill switch：隐藏态或空表直接不挂载。
    if (!visible || entries.isEmpty()) return

    val count = LegendModel.visibleCount(expanded, entries.size, maxVisible)
    val shown = entries.take(count)

    Column(
        modifier = modifier
            .background(
                color = ComponentTokens.bgSurface,
                shape = RoundedCornerShape(ComponentTokens.chipRadius),
            )
            .padding(ComponentTokens.spaceSm)
            .semantics { contentDescription = "图例 ${entries.size} 条" },
        verticalArrangement = Arrangement.spacedBy(ComponentTokens.spaceXs),
        horizontalAlignment = Alignment.Start,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(ComponentTokens.spaceXs),
        ) {
            BasicText(
                text = LEGEND_TITLE,
                style = TextStyle(
                    color = ComponentTokens.textSecondary,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Serif,
                ),
            )
            Box(
                modifier = Modifier
                    .sizeIn(minWidth = MinTouchDp, minHeight = MinTouchDp)
                    .pointerInput(onToggle) {
                        detectTapGestures(onTap = { onToggle() })
                    }
                    .semantics {
                        contentDescription = if (expanded) "收起图例" else "展开图例"
                    },
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    text = if (expanded) GLYPH_COLLAPSE else GLYPH_EXPAND,
                    style = TextStyle(
                        color = ComponentTokens.brandGoldDeep,
                        fontSize = 14.sp,
                        fontFamily = FontFamily.Serif,
                    ),
                )
            }
        }

        shown.forEach { entry ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(ComponentTokens.spaceXs),
            ) {
                Box(
                    modifier = Modifier
                        .size(ComponentTokens.thumbRadius.times(2))
                        .background(Color(entry.argb)),
                )
                BasicText(
                    text = entry.label,
                    style = TextStyle(
                        color = ComponentTokens.textSecondary,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Serif,
                    ),
                )
            }
        }
    }
}

/** 最小触控档 48dp：全站既有 a11y 口径，组件库暂未提供对应尺寸槽。 */
private val MinTouchDp = 48.dp

/** 图例标题。 */
private const val LEGEND_TITLE = "图例"

/** 展开箭头（排印三角，非 emoji）。 */
private const val GLYPH_EXPAND = "▴"

/** 收起箭头（排印三角，非 emoji）。 */
private const val GLYPH_COLLAPSE = "▾"
