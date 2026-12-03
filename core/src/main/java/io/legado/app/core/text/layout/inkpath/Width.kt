package io.legado.app.core.text.layout.inkpath

import kotlin.math.hypot
import kotlin.math.isFinite

/**
 * 速度笔宽映射结果（纯数据，不可变）。
 *
 * @property widths 逐段笔宽，与锚点相邻对一一对应；末段已按收锋比例递减。
 * @property invalid 基准笔宽非法（非有限或 ≤0）、回落默认值的次数。
 * @property stalled 时间未推进（dt ≤0）、速度为 0 取基准宽的段数。
 * @property clamped 笔宽越出 [最小宽, 最大宽] 被钳制的段数。
 * @property tapered 做过收锋递减的段数（末段）。
 */
data class WidthOut(
    val widths: List<Float>,
    val invalid: Int,
    val stalled: Int,
    val clamped: Int,
    val tapered: Int,
)

/**
 * 笔宽映射内核（纯 JVM，零平台依赖）。
 *
 * 〔干什么〕按相邻锚点的位移 / 时间增量估速度，把速度映成笔宽：快写趋近 [fastW]（细），
 * 慢写趋近 [slowW]（粗），模拟硬笔随运笔快慢的压感变化；末段按收锋比例递减出锋。
 *
 * 〔为什么要速度锚点〕绝对速度没有上界，直接进插值会爆宽；以 [refSpeed] 为快写锚点把速度
 * 归一到 [0,1]，再在慢宽与快宽之间线性插值。时间未推进（dt ≤0）时速度不可定义，取基准
 * 宽并标 [stalled]，不拿零除出 Inf。
 *
 * 〔边界口径〕基准宽非法回落默认并标 [invalid]；快慢宽写反（快写反而更厚）时互换，不报错；
 * 最终笔宽一律钳在注入的最小 / 最大宽区间内并标 [clamped]；收锋比例越界回落默认。
 */
object Width {

    /** 默认基准笔宽（px）：停顿与时间未推进时取此宽。 */
    const val DEFAULT_BASE_W: Float = 4f

    /** 默认快写笔宽（px）：速度趋近锚点时收到此宽。 */
    const val DEFAULT_FAST_W: Float = 2f

    /** 默认慢写笔宽（px）：速度趋近 0 时放到此宽。 */
    const val DEFAULT_SLOW_W: Float = 6f

    /** 默认笔宽下界（px）。 */
    const val DEFAULT_MIN_W: Float = 0.5f

    /** 默认笔宽上界（px）。 */
    const val DEFAULT_MAX_W: Float = 12f

    /** 默认收锋比例：末段宽 = 原宽 × 此比例，出锋收尾。 */
    const val DEFAULT_TAPER_RATIO: Float = 0.5f

    /** 默认快写速度锚点（px/ms）：约 500px/s，超过即按快写处理。 */
    const val DEFAULT_REF_SPEED: Float = 0.5f

    /**
     * 入口：逐段估速 → 快慢宽插值 → 末段收锋 → 区间钳制。
     *
     * @param points 抽稀后锚点列。
     * @param baseW 基准笔宽；非有限或 ≤0 回落 [DEFAULT_BASE_W] 并标 invalid。
     * @param fastW 快写笔宽；与 slowW 写反时自动互换。
     * @param slowW 慢写笔宽。
     * @param minW 笔宽下界；非有限时回落 [DEFAULT_MIN_W]。
     * @param maxW 笔宽上界；非有限或小于下界时回落 [DEFAULT_MAX_W]。
     * @param taperRatio 末段收锋比例；非有限或不在 [0,1] 时回落 [DEFAULT_TAPER_RATIO]。
     * @param refSpeed 快写速度锚点；非有限或 ≤0 时回落 [DEFAULT_REF_SPEED]。
     */
    fun width(
        points: List<CleanSample>,
        baseW: Float = DEFAULT_BASE_W,
        fastW: Float = DEFAULT_FAST_W,
        slowW: Float = DEFAULT_SLOW_W,
        minW: Float = DEFAULT_MIN_W,
        maxW: Float = DEFAULT_MAX_W,
        taperRatio: Float = DEFAULT_TAPER_RATIO,
        refSpeed: Float = DEFAULT_REF_SPEED,
    ): WidthOut {
        var invalid = 0
        var base = baseW
        if (!base.isFinite() || base <= 0f) {
            invalid += 1
            base = DEFAULT_BASE_W
        }
        // 快慢宽互换：快写理应更细；写反时以几何关系为准，不把口径留给调用方。
        var fast = fastW
        var slow = slowW
        if (fast > slow) {
            val swap = fast
            fast = slow
            slow = swap
        }
        val lo = if (minW.isFinite()) minW.coerceAtLeast(0f) else DEFAULT_MIN_W
        val hi = if (maxW.isFinite() && maxW >= lo) maxW else DEFAULT_MAX_W
        val taper = if (taperRatio.isFinite() && taperRatio in 0f..1f) {
            taperRatio
        } else {
            DEFAULT_TAPER_RATIO
        }
        val ref = if (refSpeed.isFinite() && refSpeed > 0f) refSpeed else DEFAULT_REF_SPEED

        var stalled = 0
        var clamped = 0
        var tapered = 0
        val widths = mutableListOf<Float>()
        val segmentCount = points.size - 1
        for (i in 0 until segmentCount) {
            val a = points[i]
            val b = points[i + 1]
            val dt = b.tMs - a.tMs
            val distance = hypot(b.x - a.x, b.y - a.y)
            var rawWidth: Float
            if (dt <= 0L) {
                // 时间未推进：速度不可定义，取基准宽，避免零除出 Inf。
                stalled += 1
                rawWidth = base
            } else {
                val speed = distance / dt
                val k = (speed / ref).coerceIn(0f, 1f)
                rawWidth = slow + (fast - slow) * k
            }
            // 末段收锋：只对最后一段递减，出锋收尾。
            if (i == segmentCount - 1) {
                rawWidth *= taper
                tapered += 1
            }
            val clampedWidth = rawWidth.coerceIn(lo, hi)
            if (clampedWidth != rawWidth) {
                clamped += 1
            }
            widths += clampedWidth
        }
        return WidthOut(widths = widths, invalid = invalid, stalled = stalled, clamped = clamped, tapered = tapered)
    }
}
