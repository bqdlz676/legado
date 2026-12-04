package io.legado.app.core.text.layout.baselinegrid

import kotlin.math.abs

/**
 * 栅格线吸附回执。
 *
 * @property y 吸附后的栅格线坐标；[Flag.INVALID] 时保留调用方原始 y。
 * @property offset 吸附后 − 吸附前；向上为负、向下为正；invalid 时记 0。
 * @property flag 裁决标记。
 */
data class SnapResult(
    val y: Int,
    val offset: Int,
    val flag: Flag,
) {

    /** 吸附裁决：非法 / 恰在线上 / 向上 / 向下。 */
    enum class Flag { INVALID, ON_GRID, UP, DOWN }
}

/**
 * 把任意 y 吸附到最近的节律栅格线。
 *
 * 〔等距规则写死〕y 到上下两条邻线等距时默认吸向下一条（页内下移方向），不随参数摇摆。
 * 〔兜底〕吸附偏移越过半步说明调用方几何算错（不是吸附算法的问题），判
 * [SnapResult.Flag.INVALID] 并返原始 y，不替调用方猜落点。
 */
object Snap {

    /** 对给定节律做最近栅格线吸附。 */
    fun snap(rhythm: Rhythm, y: Int): SnapResult = decide(rhythm.startPx, rhythm.step, y)

    /**
     * 裁决本体：抽掉节律入参，便于单测直喂退化几何走 invalid 分支。
     *
     * @param startPx 栅格首线起点；[step] 节律步长；[y] 待吸附坐标。
     */
    internal fun decide(startPx: Int, step: Int, y: Int): SnapResult {
        if (step <= 0) return SnapResult(y, 0, SnapResult.Flag.INVALID)

        val k = floorDiv(y - startPx, step)
        val lower = startPx + k * step
        val upper = lower + step
        val toLower = y - lower
        val toUpper = upper - y

        if (toLower == 0) return SnapResult(lower, 0, SnapResult.Flag.ON_GRID)
        if (toUpper == 0) return SnapResult(upper, 0, SnapResult.Flag.ON_GRID)

        val snapped = when {
            toUpper < toLower -> upper   // 距下方线更近：向下吸附
            toLower < toUpper -> lower   // 距上方线更近：向上吸附
            else -> upper                // 等距默认向下（规则写死）
        }
        val offset = snapped - y
        if (beyondHalf(offset, step)) return SnapResult(y, 0, SnapResult.Flag.INVALID)

        val flag = if (snapped == lower) SnapResult.Flag.UP else SnapResult.Flag.DOWN
        return SnapResult(snapped, offset, flag)
    }

    /** 偏移越过半步：最近邻吸附本不该出现，出现即调用方几何越界。 */
    internal fun beyondHalf(offset: Int, step: Int): Boolean = abs(offset) > step / 2

    /** 向下取整除法：Kotlin 原生除法向零取整，负坐标必须按地板除归到上一条线。 */
    private fun floorDiv(a: Int, b: Int): Int {
        val q = a / b
        val r = a % b
        return if (r != 0 && ((a < 0) != (b < 0))) q - 1 else q
    }
}
