package io.legado.app.core.text.layout.zone

import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * 版心内一个分区矩形（不可变纯数据）：半开区间 `[leftX, rightX) × [topY, bottomY)`，
 * 右沿 / 下沿贴线归属相邻矩形，相邻区不在同一边界点重复命中。
 *
 * @property index 逻辑区序号（0 起，先左后右）。
 * @property leftX 左沿 x（含）。
 * @property rightX 右沿 x（不含）。
 * @property topY 上沿 y（含）。
 * @property bottomY 下沿 y（不含）。
 * @property squeezed 区宽低于下限，仍保留供小屏兜底。
 */
data class Region(
    val index: Int,
    val leftX: Int,
    val rightX: Int,
    val topY: Int,
    val bottomY: Int,
    val squeezed: Boolean,
) {

    /** 区宽（px）。 */
    val widthPx: Int get() = rightX - leftX

    /** 区高（px）。 */
    val heightPx: Int get() = bottomY - topY

    companion object {
        /**
         * 版心分区切分：按部分栏数等分扣列缝，按边距倍率再收版心；只算矩形，不排文字。
         */

        /** 多栏列缝默认宽（px）：相邻栏之间的留白，不占栏内文字宽。 */
        const val DEFAULT_GUTTER_PX: Int = 12

        /** 区域宽下限：低于此值标 [Region.squeezed]。 */
        const val DEFAULT_MIN_REGION_PX: Int = 40

        /**
         * 按 [section] 的栏数与边距倍率切分 [frame]。
         *
         * 〔收边口径〕基础边距 × 倍率得生效边距：倍率 >1 放大边距、版心向内收；收过头到
         * 工作区非正时退回整块版心，不在负宽上切栏。
         *
         * 〔等分口径〕栏数 1 整块；≥2 先扣全部列缝再等分，末栏吸收取整零头，左右沿守恒。
         */
        fun regions(
            frame: Frame,
            section: Section,
            gutterPx: Int = DEFAULT_GUTTER_PX,
            minRegionPx: Int = DEFAULT_MIN_REGION_PX,
        ): RegionSet {
            if (frame.empty) {
                // 空版心不切：一块零面积区域兜底，留痕 invalid。
                val empty = Region(0, 0, 0, 0, 0, squeezed = false)
                return RegionSet(listOf(empty), invalid = true, squeezed = false)
            }

            val scale = if (section.marginScale > 0.0) section.marginScale else 1.0
            val effLeft = (frame.left * scale).roundToInt()
            val effRight = (frame.right * scale).roundToInt()
            val effTop = (frame.top * scale).roundToInt()
            val effBottom = (frame.bottom * scale).roundToInt()

            var workLeft = effLeft
            var workRight = frame.pageW - effRight
            var workTop = effTop
            var workBottom = frame.pageH - effBottom
            val workW = workRight - workLeft
            val workH = workBottom - workTop

            val cols = section.columns.coerceAtLeast(1)
            val gutter = gutterPx.coerceAtLeast(0)

            if (workW <= 0 || workH <= 0) {
                // 倍率收过头：退回整块原版心兜底，不许丢内容。
                workLeft = frame.left
                workRight = frame.pageW - frame.right
                workTop = frame.top
                workBottom = frame.pageH - frame.bottom
                return wholeFrame(frame, workLeft, workRight, workTop, workBottom, minRegionPx, invalid = true)
            }

            if (cols == 1) {
                val squeezed = workRight - workLeft < minRegionPx
                val region = Region(0, workLeft, workRight, workTop, workBottom, squeezed = squeezed)
                return RegionSet(listOf(region), invalid = false, squeezed = squeezed)
            }

            val totalGutter = (cols - 1) * gutter
            val colW = floor((workW - totalGutter).toDouble() / cols).toInt()
            if (colW <= 0) {
                // 列缝 / 栏数把栏宽吃光：退回整块版心兜底，不切零宽栏。
                return wholeFrame(frame, workLeft, workRight, workTop, workBottom, minRegionPx, invalid = true)
            }

            val out = ArrayList<Region>(cols)
            var x = workLeft
            for (i in 0 until cols) {
                val right = if (i == cols - 1) workRight else x + colW
                out += Region(
                    index = i,
                    leftX = x,
                    rightX = right,
                    topY = workTop,
                    bottomY = workBottom,
                    squeezed = right - x < minRegionPx,
                )
                x = right + gutter
            }
            return RegionSet(regions = out, invalid = false, squeezed = out.any { it.squeezed })
        }

        /** 整块版心兜底回执：一块区域覆盖工作区，按宽下限标 squeezed。 */
        private fun wholeFrame(
            frame: Frame,
            left: Int,
            right: Int,
            top: Int,
            bottom: Int,
            minRegionPx: Int,
            invalid: Boolean,
        ): RegionSet {
            val squeezed = right - left < minRegionPx
            val region = Region(0, left, right, top, bottom, squeezed = squeezed)
            return RegionSet(listOf(region), invalid = invalid, squeezed = squeezed)
        }
    }
}

/**
 * 分区切分回执：区域列表 + 留痕标记。
 *
 * @property regions 切出的区域；兜底回执恒含一块整块版心，不许空列表丢内容。
 * @property invalid 版心不可用 / 收过头 / 栏宽归零，已退回整块版心兜底。
 * @property squeezed 任一区域宽低于下限。
 */
data class RegionSet(
    val regions: List<Region>,
    val invalid: Boolean,
    val squeezed: Boolean,
)

