package io.legado.app.core.host.dyestep

import io.legado.app.core.host.dyestep.DyeStepCode.ERR_NAN
import io.legado.app.core.host.dyestep.DyeStepCode.ERR_NEGATIVE
import io.legado.app.core.host.dyestep.DyeStepCode.OK
import io.legado.app.core.host.dyestep.DyeStepCode.ERR_TOO_DEEP
import kotlin.math.min

/**
 * Host：染色深度落阶判定。
 * 等值归属写死：等于下边界时归入高阶（0.2 入浅阶、0.4 入中阶、0.6 入深阶、0.8 入浓阶）；
 * 1.0 仍属浓阶，0.0 属素阶。
 */
class DyeStepHost {

    /** 五阶边界，相邻两界夹一阶；末阶闭到 1.0。 */
    private val bounds = DoubleArray(DyeStepLevel.values().size + 1) { i ->
        DyeStepRule.MIN_DEPTH + i * DyeStepRule.LEVEL_SPAN
    }

    /** 入口：判定一条深度；非法输入返回带错误码的占位结果，指标字段不保留 NaN。 */
    fun classify(input: DyeStepInput): DyeStepOutcome {
        val code = validate(input.depth)
        if (code != OK) {
            return DyeStepOutcome(
                depth = input.depth,
                level = DyeStepLevel.PLAIN,
                lower = 0.0,
                upper = 0.0,
                errorCode = code
            )
        }
        return place(input.depth)
    }

    /** 校验顺序：先 NaN，再负值，再超过 1.0；顺序固定便于边界测试逐条对照。 */
    private fun validate(depth: Double): Int {
        if (depth.isNaN()) return ERR_NAN
        if (depth < DyeStepRule.MIN_DEPTH) return ERR_NEGATIVE
        if (depth > DyeStepRule.MAX_DEPTH) return ERR_TOO_DEEP
        return OK
    }

    /**
     * 落阶：从素阶起逐级比较，depth 小于上界即入本阶；
     * 等于上界时不命中本阶，顺次落到下一阶，由此实现“等值归高阶”。
     */
    private fun place(depth: Double): DyeStepOutcome {
        val levels = DyeStepLevel.values()
        for (i in 0 until levels.size) {
            val upper = bounds[i + 1]
            val isLast = i == levels.size - 1
            if (isLast || depth < upper) {
                val lower = bounds[i]
                return DyeStepOutcome(
                    depth = depth,
                    level = levels[i],
                    lower = lower,
                    upper = upper,
                    errorCode = OK
                )
            }
        }
        // 理论上不会走到：校验已保证 depth 在 0..1，循环必命中；此分支仅作兜底。
        return DyeStepOutcome(depth, DyeStepLevel.RICH, bounds[4], bounds[5], OK)
    }

    /** 阶内相对位置：0 到 1，供渲染层在阶内做轻微明暗过渡；越界返回 0。 */
    fun intraLevel(depth: Double, level: DyeStepLevel): Double {
        val index = level.ordinal
        val lower = bounds[index]
        val upper = bounds[index + 1]
        val span = upper - lower
        if (span <= 0.0) return 0.0
        return ((depth - lower) / span).coerceIn(0.0, 1.0)
    }

    /** 相邻阶差：返回目标阶相对当前阶的序号差；翻阶动画按此差值取档位，方向由序号差正负表达。 */
    fun stepGap(from: DyeStepLevel, to: DyeStepLevel): Int {
        return to.ordinal - from.ordinal
    }

    /** 阶边界：返回某阶的下界与上界，末阶上界闭到 1.0；供调试与渲染取阶内色带。 */
    fun boundsOf(level: DyeStepLevel): Pair<Double, Double> {
        val index = level.ordinal
        return bounds[index] to bounds[index + 1]
    }

    /** 是否恰好落在阶边界上：容差写死 1e-9，避免浮点尾数把边界判成阶内。 */
    fun isBoundary(depth: Double): Boolean {
        if (depth.isNaN() || depth < 0.0 || depth > 1.0) return false
        return bounds.any { kotlin.math.abs(it - depth) <= BOUNDARY_EPS }
    }

    /** 到最近边界的距离：判断当前深度是否处在翻阶临界点；距离越小越接近换阶，渲染据此提前过渡。 */
    fun distanceToNearestBoundary(depth: Double): Double {
        if (depth.isNaN()) return Double.NaN
        var nearest = Double.MAX_VALUE
        for (bound in bounds) {
            nearest = min(nearest, kotlin.math.abs(bound - depth))
        }
        return nearest
    }

    /** 上一阶：已在素阶时返回自身，避免越界枚举；下一阶同理在浓阶停住。 */
    fun upperOf(level: DyeStepLevel): DyeStepLevel {
        val next = level.ordinal + 1
        return if (next >= DyeStepLevel.values().size) level else DyeStepLevel.values()[next]
    }

    /** 下一阶方向的反向：回退一阶，到素阶停住，供撤销染色时逐级退回。 */
    fun lowerOf(level: DyeStepLevel): DyeStepLevel {
        val prev = level.ordinal - 1
        return if (prev < 0) level else DyeStepLevel.values()[prev]
    }

    /** 阶间对比：两阶序号差的绝对值；差越大配色拉开幅度越大，供整批色带按阶距分级。 */
    fun contrast(a: DyeStepLevel, b: DyeStepLevel): Int {
        return kotlin.math.abs(a.ordinal - b.ordinal)
    }

    /** 安全归一：把任意深度夹回 0..1；NaN 记 0.0，供渲染取默认素色而不崩。 */
    fun normalizeDepth(depth: Double): Double {
        if (depth.isNaN()) return DyeStepRule.MIN_DEPTH
        return depth.coerceIn(DyeStepRule.MIN_DEPTH, DyeStepRule.MAX_DEPTH)
    }

    /** 阶内色带位置：与 intraLevel 对应，但先归一深度，容忍调用方传入的轻微越界值。 */
    fun bandPosition(depth: Double, level: DyeStepLevel): Double {
        return intraLevel(normalizeDepth(depth), level)
    }

    /** 色带描述：把某一阶的区间与宽度打包；图例渲染一次取出，不必重复算边界与宽度。 */
    fun bandOf(level: DyeStepLevel): DyeStepBand {
        val (lower, upper) = boundsOf(level)
        return DyeStepBand(level = level, lower = lower, upper = upper, width = upper - lower)
    }

    /** 族归并：素浅归浅族、深浓归重族、中阶单列；整批底纹按族调色，同族取相近色。 */
    fun familyOf(level: DyeStepLevel): DyeToneFamily {
        return when (level) {
            DyeStepLevel.PLAIN, DyeStepLevel.LIGHT -> DyeToneFamily.LIGHT
            DyeStepLevel.MIDDLE -> DyeToneFamily.MIDDLE
            DyeStepLevel.DEEP, DyeStepLevel.RICH -> DyeToneFamily.HEAVY
        }
    }

    /** 阶中点深度：取阶内正中位置；作为该阶默认样色采样点，避免样色贴到某侧边界。 */
    fun midpointOf(level: DyeStepLevel): Double {
        val (lower, upper) = boundsOf(level)
        return (lower + upper) / 2.0
    }

    /** 两阶间线性插值：t 取 0..1，从起点阶中点走到终点阶中点，供翻阶过渡帧取色。 */
    fun interpolate(from: DyeStepLevel, to: DyeStepLevel, t: Double): Double {
        val clamped = t.coerceIn(0.0, 1.0)
        val a = midpointOf(from)
        val b = midpointOf(to)
        return a + (b - a) * clamped
    }

    /** 是否重阶：深、浓两阶判为重；纹样是否叠加厚墨粒子据此分流，浅中阶不加重墨。 */
    fun isHeavyLevel(level: DyeStepLevel): Boolean {
        return familyOf(level) == DyeToneFamily.HEAVY
    }

    companion object {
        private const val BOUNDARY_EPS = 1.0e-9
    }
}
