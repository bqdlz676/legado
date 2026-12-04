package io.legado.app.core.text.layout.ribbon

import kotlin.math.min

/**
 * 绶带轮廓上的一个折点：x 向右、y 向下，原点在带框左上角。
 *
 * 为什么单列值对象：点列要同时供描边、填充命中与统计长度三层使用，捆在一起避免某一层
 * 手里只有序号却要回查坐标。
 */
data class RibbonPoint(val x: Float, val y: Float)

/**
 * 绶带轮廓结果：折点点列、内容方向净长、收口标记。
 *
 * @property points 顺时针折点点列；塌陷态为空列表，上层不得据此描边。
 * @property lengthPx 内容方向净长（px）：截到上限后的带长，不含两端装饰外伸。
 * @property heightPx 有效带高（px）。
 * @property truncated 文字所需宽超过带长上限、轮廓被截到上限时为 true。
 * @property collapsed 轮廓净长或带高 ≤0、无面可画时为 true。
 */
data class RibbonOutline(
    val points: List<RibbonPoint>,
    val lengthPx: Float,
    val heightPx: Float,
    val truncated: Boolean,
    val collapsed: Boolean,
) {

    companion object {
        /**
         * 绶带轮廓核算：斜切角 + 两端燕尾的折点点列；只算几何，不描边、不接 Paint。
         *
         * 〔横排点列口径〕原点带框左上，外框 W×H，顺时针：
         * 顶沿左切角点 → 左上燕尾翼角 → 左燕尾凹底 → 左下燕尾翼角 → 底沿左切角点 →
         * 底沿右切角点 → 右下燕尾翼角 → 右燕尾凹底 → 右上燕尾翼角 → 顶沿右切角点，闭合。
         * 斜切角进深 [RibbonSpec.cutPx] 作用在顶 / 底沿端点内退；燕尾进深 [RibbonSpec.tailPx]
         * 作用在端部腰位 V 凹口。二者分量在不同边上，本层不修剪重叠，交叠风险由上层回退装饰档。
         *
         * 〔竖排口径〕[vertical] 为 true 时带子横过来，点列 x / y 转置；净长仍是内容方向长度。
         */

        /**
         * 出轮廓点列。
         *
         * @param spec 已钳制规格。
         * @param textWidthPx 文字所需宽（px）；超过上限截到上限。
         * @param vertical 竖排标题带子是否横过来；true 时点列坐标转置。
         */
        fun outline(
            spec: RibbonSpec,
            textWidthPx: Float,
            vertical: Boolean = false,
        ): RibbonOutline {
            val rawWidth = if (textWidthPx.isFinite()) textWidthPx else 0f
            val truncated = rawWidth > spec.maxWidthPx
            val width = min(rawWidth, spec.maxWidthPx).coerceAtLeast(0f)
            val height = spec.heightPx.coerceAtLeast(0f)
            val collapsed = width <= 0f || height <= 0f

            if (collapsed) {
                return RibbonOutline(
                    points = emptyList(),
                    lengthPx = width,
                    heightPx = height,
                    truncated = truncated,
                    collapsed = true,
                )
            }

            val c = spec.cutPx.coerceIn(0f, width)
            val t = spec.tailPx.coerceIn(0f, width)
            val mid = height / 2f

            val raw = listOf(
                RibbonPoint(c, 0f),
                RibbonPoint(0f, 0f),
                RibbonPoint(t, mid),
                RibbonPoint(0f, height),
                RibbonPoint(c, height),
                RibbonPoint(width - c, height),
                RibbonPoint(width, height),
                RibbonPoint(width - t, mid),
                RibbonPoint(width, 0f),
                RibbonPoint(width - c, 0f),
            )
            val points = if (vertical) raw.map { RibbonPoint(it.y, it.x) } else raw

            return RibbonOutline(
                points = points,
                lengthPx = width,
                heightPx = height,
                truncated = truncated,
                collapsed = false,
            )
        }
    }
}

