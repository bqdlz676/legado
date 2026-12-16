package io.legado.app.core.text.layout.tatter

import kotlin.math.min

/**
 * 残卷磨损规格：虫蛀孔数 / 孔半径 / 撕裂深度 / 缺角尺寸。
 *
 * 口径：
 *  - [holeCount] <0 钳到 0 并标 [clamped]：负孔数语义不成立；
 *  - [tearDepthPx] / [cornerCutPx] 超过短页边的 1/3 时钳到该上限并标 [clamped]：
 *    撕裂或缺角吃掉三分之一以上版心，整页已无可排区域，属规格与页尺寸不匹配；
 *  - [holeRadiusPx] <0 / 非有限按 0 收口并计入 [clamped]：半径不能为负或空。
 *
 * @param holeCount 虫蛀孔数（钳后）。
 * @param holeRadiusPx 单孔半径（坐标单位）。
 * @param tearDepthPx 撕裂边向页内吃入的最大深度。
 * @param cornerCutPx 缺角直角边长度。
 * @param clamped 任一参数被钳制时为真。
 */
data class WearSpec(
    val holeCount: Int,
    val holeRadiusPx: Double,
    val tearDepthPx: Double,
    val cornerCutPx: Double,
    val clamped: Boolean = false,
) {
    companion object {
        /** 单边磨损占短页边的比例上限：超过即钳，保住至少三分之二版心。 */
        const val EDGE_FRACTION: Double = 1.0 / 3.0

        /**
         * 构造入口：按页尺寸钳制磨损量并留 [clamped] 痕；页宽 / 页高 ≤0 时上限按 0 收口，
         * 非法页由孔位场与安全内框各自判 invalid / degenerate，本层不重复抛错。
         */
        fun of(
            holeCount: Int,
            holeRadiusPx: Double,
            tearDepthPx: Double,
            cornerCutPx: Double,
            pageW: Double,
            pageH: Double,
        ): WearSpec {
            val countClamped = holeCount < 0
            val count = if (countClamped) 0 else holeCount

            val radiusBad = !holeRadiusPx.isFinite() || holeRadiusPx < 0.0
            val radius = if (radiusBad) 0.0 else holeRadiusPx

            val shortSide = min(pageW, pageH)
            val depthBound = if (shortSide.isFinite() && shortSide > 0.0) {
                shortSide * EDGE_FRACTION
            } else {
                0.0
            }
            val depthClamped = !tearDepthPx.isFinite() || tearDepthPx > depthBound || tearDepthPx < 0.0
            val depth = when {
                !tearDepthPx.isFinite() -> 0.0
                tearDepthPx > depthBound -> depthBound
                tearDepthPx < 0.0 -> 0.0
                else -> tearDepthPx
            }
            val cornerClamped = !cornerCutPx.isFinite() || cornerCutPx > depthBound || cornerCutPx < 0.0
            val corner = when {
                !cornerCutPx.isFinite() -> 0.0
                cornerCutPx > depthBound -> depthBound
                cornerCutPx < 0.0 -> 0.0
                else -> cornerCutPx
            }

            return WearSpec(
                holeCount = count,
                holeRadiusPx = radius,
                tearDepthPx = depth,
                cornerCutPx = corner,
                clamped = countClamped || radiusBad || depthClamped || cornerClamped,
            )
        }
    }
}
