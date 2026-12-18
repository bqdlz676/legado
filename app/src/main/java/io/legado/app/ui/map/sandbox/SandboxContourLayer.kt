package io.legado.app.ui.map.sandbox

import kotlin.math.abs

/**
 * 一条等高线线段（归一坐标，纯 JVM 几何产物，不绑定任何绘制壳）。
 *
 * 为什么坐标是 0..1 归一值：不同屏幕尺寸共用同一份线段，渲染层再乘屏幕尺寸，
 * 尺寸变化不必重建等高线；levelIndex 留给渲染层按档位调透明度 / 线宽。
 */
data class ContourSegment(
    val x0: Float,
    val y0: Float,
    val x1: Float,
    val y1: Float,
    val levelIndex: Int,
)

/**
 * 沙盘等高线分层：从高程栅格用 marching squares 抽线段，并给分层设色出口。
 *
 * 为什么单独成层：本零件只出几何线段与色值，不做绘制、不绑任何界面框架类型，
 * 避免和既有渲染壳耦合；颜色一律走 [SandboxTokens] 与 [ColorMath]，不另写色值。
 */
object SandboxContourLayer {

    /** 档位边界比例：低地 / 台地 / 山脊 / 雪线四段断点。 */
    private const val BAND_LOW_TOP = 0.35f
    private const val BAND_MID_TOP = 0.65f
    private const val BAND_RIDGE_TOP = 0.88f

    /** 边沿交点插值时，两端高差小于此值视为等高，取中点防除零。 */
    private const val EPS = 1e-9f

    /**
     * 把 0..max 均分成 maxLevels 档，返回档高。
     *
     * 为什么先定档高再按档出线：让整幅图的等高线间距一致，而不是逐格各自算阈值。
     * max <= 0 或 maxLevels <= 0 时回 1f：防除零、防零档，调用方拿到的仍是可运行的步长。
     */
    fun levelStep(maxElevation: Float, maxLevels: Int = 6): Float {
        if (maxElevation <= 0f || !maxElevation.isFinite() || maxLevels <= 0) return 1f
        return maxElevation / maxLevels
    }

    /**
     * 逐格做 marching squares，把跨阈值的边交点连成线段追加到 out。
     *
     * 数据异常（维度不足 / 长度不足 / 步长非正或非有限）时原样返回 out，不清空调用方已有内容：
     * 宁可不出线，也不许抛异常或画出乱线。
     */
    fun contours(
        heights: FloatArray,
        cols: Int,
        rows: Int,
        step: Float,
        out: MutableList<ContourSegment> = ArrayList(),
    ): List<ContourSegment> {
        // 边界安全：维度不足、栅格长度不足、步长非法都直接返回，不产生任何线段
        if (cols < 2 || rows < 2) return out
        if (heights.size < cols * rows) return out
        if (step <= 0f || !step.isFinite()) return out

        val w = cols - 1
        val h = rows - 1

        for (r in 0 until h) {
            for (c in 0 until w) {
                // NaN/Infinity 高程按 0 处理：不洗数据的话比较恒 false、插值会吐 NaN 坐标，
                // 画布上 NaN 会让整帧空白，宁可把坏点当海平面（验收已抓这个缺口）。
                val hTL = finiteOrZero(heights[r * cols + c])
                val hTR = finiteOrZero(heights[r * cols + c + 1])
                val hBR = finiteOrZero(heights[(r + 1) * cols + c + 1])
                val hBL = finiteOrZero(heights[(r + 1) * cols + c])

                val cellMin = minOf(hTL, hTR, hBR, hBL)
                val cellMax = maxOf(hTL, hTR, hBR, hBL)
                // 四角全相等（平坦）或全部落在同一侧阈值之下：本格不出线
                if (cellMin == cellMax) continue

                var j = 1
                while (true) {
                    val threshold = step * j
                    if (!threshold.isFinite() || threshold >= cellMax) break

                    // 16 种情形：bit0=TL, bit1=TR, bit2=BR, bit3=BL，高于阈值置位
                    val case =
                        (if (hTL > threshold) 1 else 0) or
                            (if (hTR > threshold) 2 else 0) or
                            (if (hBR > threshold) 4 else 0) or
                            (if (hBL > threshold) 8 else 0)

                    // 全在一侧（0 / 15）不出线
                    if (case == 0 || case == 15) {
                        j++
                        continue
                    }

                    // 四条边的交点（格点坐标，归一化留到出口统一做）
                    val top = interpolate(hTL, hTR, threshold)
                    val right = interpolate(hTR, hBR, threshold)
                    val bottom = interpolate(hBL, hBR, threshold)
                    val left = interpolate(hTL, hBL, threshold)

                    // 四条边的交点用标量承载而不是 arrayOf<Pair>：本段在「每格 × 每档」双层循环里，
                    // 高配 28×28 网格 + 6 档就是每帧上千个 4 元素数组，属于最贵的分配热点之一。
                    val topX = c + top
                    val topY = r.toFloat()
                    val rightX = (c + 1).toFloat()
                    val rightY = r + right
                    val bottomX = c + bottom
                    val bottomY = (r + 1).toFloat()
                    val leftX = c.toFloat()
                    val leftY = r + left

                    val pairs = CONTOUR_TABLE[case]
                    // levelIndex 0 起：第 1 条阈值线归第 0 档，供渲染层按档调样式
                    val levelIndex = j - 1
                    var k = 0
                    while (k < pairs.size) {
                        val i0 = pairs[k]
                        val i1 = pairs[k + 1]
                        out.add(
                            ContourSegment(
                                x0 = edgeX(i0, topX, rightX, bottomX, leftX) / w,
                                y0 = edgeY(i0, topY, rightY, bottomY, leftY) / h,
                                x1 = edgeX(i1, topX, rightX, bottomX, leftX) / w,
                                y1 = edgeY(i1, topY, rightY, bottomY, leftY) / h,
                                levelIndex = levelIndex,
                            ),
                        )
                        k += 2
                    }
                    j++
                }
            }
        }
        return out
    }

    /**
     * 分层设色出口：低地 → 台地 → 山脊 → 雪线四档，档间按位置轻微 lerp，不留硬色阶断层。
     *
     * maxElevation <= 0 或 elevation 非有限时回 bgSurface：整块地形不许出现无底色的脏色。
     */
    /** 坏点洗成 0：见 cell 读取处注释。 */
    private fun finiteOrZero(v: Float): Float = if (v.isFinite()) v else 0f

    /** 边序号 → 交点 X（0=上 1=右 2=下 3=左），内联取标量，避免为取点再建容器。 */
    private fun edgeX(i: Int, top: Float, right: Float, bottom: Float, left: Float): Float =
        when (i) {
            0 -> top
            1 -> right
            2 -> bottom
            else -> left
        }

    /** 边序号 → 交点 Y，口径同 [edgeX]。 */
    private fun edgeY(i: Int, top: Float, right: Float, bottom: Float, left: Float): Float =
        when (i) {
            0 -> top
            1 -> right
            2 -> bottom
            else -> left
        }

    fun bandColor(elevation: Float, maxElevation: Float): Long {
        if (maxElevation <= 0f || !elevation.isFinite()) return SandboxTokens.bgSurface

        // 超界夹紧到 0..1，超出部分不外推色值
        val e = (elevation / maxElevation).coerceIn(0f, 1f)

        val bg = SandboxTokens.bgSurface
        // 四个档锚点色：低地绢底 / 台地古铜轻混 / 山脊暖金轻混 / 雪线向纸白提亮
        val anchorLow = bg
        val anchorMid = ColorMath.mix(bg, SandboxTokens.brandCopper, 0.35f)
        val anchorRidge = ColorMath.mix(bg, SandboxTokens.brandGold, 0.30f)
        val anchorSnow = ColorMath.lighten(bg, SandboxTokens.bgPage, 0.55f)
        val anchorSnowTop = ColorMath.lighten(bg, SandboxTokens.bgPage, 0.62f)

        return when {
            e <= BAND_LOW_TOP ->
                ColorMath.mix(anchorLow, anchorMid, e / BAND_LOW_TOP)
            e <= BAND_MID_TOP ->
                ColorMath.mix(anchorMid, anchorRidge, (e - BAND_LOW_TOP) / (BAND_MID_TOP - BAND_LOW_TOP))
            e <= BAND_RIDGE_TOP ->
                ColorMath.mix(anchorRidge, anchorSnow, (e - BAND_MID_TOP) / (BAND_RIDGE_TOP - BAND_MID_TOP))
            else ->
                ColorMath.mix(anchorSnow, anchorSnowTop, (e - BAND_RIDGE_TOP) / (1f - BAND_RIDGE_TOP))
        }
    }

    /**
     * 边交点参数 t：阈值在两端之间的线性位置。
     *
     * 两端高度差为 0 时取中点：此时两端同侧本不应出线，分支只是防御，避免除零出 NaN。
     */
    private fun interpolate(a: Float, b: Float, threshold: Float): Float {
        val delta = b - a
        if (abs(delta) < EPS) return 0.5f
        return ((threshold - a) / delta).coerceIn(0f, 1f)
    }

    /**
     * marching squares 标准情形表：边号 0=上 1=右 2=下 3=左，成对给出相连的两条边。
     * 5 / 10 为歧义格，固定一种对角拆分，保证同一栅格结果可复现。
     */
    private val CONTOUR_TABLE: Array<IntArray> = arrayOf(
        intArrayOf(),             // 0 全在下侧
        intArrayOf(3, 0),        // 1 仅 TL 在上
        intArrayOf(0, 1),         // 2 仅 TR 在上
        intArrayOf(3, 1),         // 3 TL TR 在上
        intArrayOf(1, 2),         // 4 仅 BR 在上
        intArrayOf(3, 0, 1, 2),   // 5 对角 TL/BR 在上（歧义 A）
        intArrayOf(0, 2),         // 6 TR BR 在上
        intArrayOf(3, 2),         // 7 BL 在下
        intArrayOf(2, 3),         // 8 仅 BL 在上
        intArrayOf(0, 2),         // 9 TL BL 在上
        intArrayOf(0, 1, 2, 3),   // 10 对角 TR/BL 在上（歧义 B）
        intArrayOf(1, 2),         // 11 BR 在下
        intArrayOf(3, 1),         // 12 TL TR 在下
        intArrayOf(0, 1),         // 13 TR 在下
        intArrayOf(3, 0),         // 14 TL 在下其余在上
        intArrayOf(),             // 15 全在上侧
    )
}
