package io.legado.app.core.text.layout.waterprint

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.round

/** 单元宽高取整对齐策略：默认四舍五入。 */
enum class RoundMode {

    /** 四舍五入到最近整数。 */
    HALF_UP,

    /** 向下取整。 */
    FLOOR,

    /** 向上取整。 */
    CEILING,
}

/**
 * 跨页相位结果（不可变纯数据）。
 *
 * @property phaseX 页内格线横向偏移；本层格线对齐页原点，恒 0。
 * @property phaseY 页内格线纵向偏移；累计页高带来的错位由排版主线按步长取模后叠加。
 * @property clamped 负页序被钳到 0。
 * @property rounded 单元宽或高经取整策略对齐过。
 * @property pitchXRounded 取整后的横向步长（单元宽 + 间距口径归上层；此处记对齐宽）。
 * @property pitchYRounded 取整后的纵向步长（对齐高）。
 */
data class SeamPhase(
    val phaseX: Float,
    val phaseY: Float,
    val clamped: Boolean,
    val rounded: Boolean,
    val pitchXRounded: Int,
    val pitchYRounded: Int,
)

/**
 * 接缝连续：给每页纹样的相位偏移，使跨页接缝处纹样落在同一格线上。
 *
 * 〔漂移口径〕单元宽高若非整数，浮点步长在多页累加后接缝处会积出半格错位；按可注入
 * 取整策略对齐成整数步长并标 [SeamPhase.rounded]。
 * 〔页序口径〕pageIndex 为负钳 0 并标 [SeamPhase.clamped]；本层不持页高状态，
 * 全局格线位置由排版主线按累计页高对整数步长取模叠加。
 */
object Seamless {

    /** 取整判零容差：差值不足千分之一像素视为未改。 */
    private const val ROUND_EPS: Float = 1e-6f

    /**
     * 求一页的接缝相位。
     *
     * @param tile 纹样单元。
     * @param pageIndex 页序号（0 起）；负值钳 0。
     * @param mode 宽高取整策略，缺省四舍五入。
     */
    fun seamPhase(
        tile: Tile,
        pageIndex: Int,
        mode: RoundMode = RoundMode.HALF_UP,
    ): SeamPhase {
        val clamped = pageIndex < 0
        val index = pageIndex.coerceAtLeast(0)

        val widthRounded = roundToInt(tile.widthPx, mode).coerceAtLeast(1)
        val heightRounded = roundToInt(tile.heightPx, mode).coerceAtLeast(1)
        val rounded =
            abs(tile.widthPx - widthRounded) > ROUND_EPS ||
                abs(tile.heightPx - heightRounded) > ROUND_EPS

        // 相位沿整数步长回绕：相邻页相位差为步长整数倍，接缝不出现半格错位。
        val phaseX = (index * widthRounded % widthRounded).toFloat()
        val phaseY = (index * heightRounded % heightRounded).toFloat()

        return SeamPhase(
            phaseX = phaseX,
            phaseY = phaseY,
            clamped = clamped,
            rounded = rounded,
            pitchXRounded = widthRounded,
            pitchYRounded = heightRounded,
        )
    }

    /** 按策略取整；非正数回 1，保证步长可整除。 */
    private fun roundToInt(value: Float, mode: RoundMode): Int = when (mode) {
        RoundMode.HALF_UP -> round(value).toInt()
        RoundMode.FLOOR -> floor(value).toInt()
        RoundMode.CEILING -> ceil(value).toInt()
    }
}
