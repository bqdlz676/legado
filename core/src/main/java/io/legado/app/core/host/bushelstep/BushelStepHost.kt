package io.legado.app.core.host.bushelstep

/**
 * 五阶切分 Host：把一个量值判定到忽/丝/毫/分/斗之一。
 *
 * 判定规则写死：
 * - 区间左闭右开 [lower, upper)，边界值归入上一阶；
 * - NaN、无穷大、负值分别返回错误码，不抛异常；
 * - 等值比较用 `==` 直判，不做容差吸收，避免边界归属随舍入漂移。
 */
class BushelStepHost {

    /** 主入口：落阶判定。
     *  适用条件：value 为有限非负双精度浮点；其余情形返回错误对象。 */
    fun classify(value: Double): BushelStepResult {
        // 第一步：NaN 先行。NaN 与任何边界比较都为 false，若不拦截会漏到最后一阶。
        if (value.isNaN()) {
            return BushelStepResult.error(BushelStepCode.ERR_NAN, value)
        }

        // 第二步：无穷大单独拦截。斗阶上界虽是无穷，但只承接有限大值，
        // 无穷大不代表一个可注记的量，并入斗阶会污染阶位统计。
        if (value.isInfinite()) {
            return BushelStepResult.error(BushelStepCode.ERR_INFINITE, value)
        }

        // 第三步：负值拦截。度量衡注记的量值非负，负值属于录入错误。
        if (value < BushelStepConstants.NEGATIVE_BOUND) {
            return BushelStepResult.error(BushelStepCode.ERR_NEGATIVE, value)
        }

        // 第四步：逐阶匹配。阶序由小到大，左闭右开；
        // 命中即返回，保证边界值落到上一阶而非当前阶。
        for (tier in BushelStepTier.ordered()) {
            if (inTier(value, tier)) {
                val side = boundarySide(value, tier)
                return BushelStepResult.success(
                    value = value,
                    tier = tier,
                    onBoundary = side != "none",
                    boundarySide = side
                )
            }
        }

        // 理论上不可达：有限非负浮点必落在斗阶 [1.0, +∞)。
        return BushelStepResult.error(BushelStepCode.ERR_INTERNAL, value)
    }

    /** 批量落阶：逐条走同一链路，单条非法不影响其余。 */
    fun classifyAll(values: List<Double>): List<BushelStepResult> {
        return values.map { classify(it) }
    }

    /** 区间判定：value >= lower 且（value < upper 或上界无穷）。
     *  上界无穷时跳过上限比较，避免无穷减法产生 NaN。 */
    private fun inTier(value: Double, tier: BushelStepTier): Boolean {
        if (value < tier.lowerBound) return false
        if (tier.upperBound.isInfinite()) return true
        return value < tier.upperBound
    }

    /** 边界方位：等于下界记 lower；其余记 none。
     *  为什么不记 upper：左闭右开下，等于上界的值已被上一阶的下界接住，
     *  在命中阶里它就是下界边界。 */
    private fun boundarySide(value: Double, tier: BushelStepTier): String {
        if (BushelStepConstants.EXACT_BOUNDARY_MATCH && value == tier.lowerBound) {
            return "lower"
        }
        return "none"
    }

    /** 阶位边界清单：供注记层画五阶刻度轴，返回序号—阶名—下界—上界。 */
    fun boundaryTable(): List<BushelStepTier> {
        return BushelStepTier.ordered()
    }

    /** 幂等自检：同一量值判定两次，阶序号、阶名、边界标记必须一致。 */
    fun sameInputTwice(value: Double): Boolean {
        val first = classify(value)
        val second = classify(value)
        return first.ok == second.ok &&
            first.code == second.code &&
            first.tierIndex == second.tierIndex &&
            first.tierLabel == second.tierLabel &&
            first.onBoundary == second.onBoundary
    }

    /** 相邻阶查询：返回某阶的上一阶与下一阶，两端回落 null。
     *  适用条件：tierIndex 在 0..4 内；越界回落 null 由调用方判空。 */
    fun neighborOf(tierIndex: Int): Pair<BushelStepTier?, BushelStepTier?> {
        val current = BushelStepTier.byIndex(tierIndex) ?: return null to null
        val prev = BushelStepTier.byIndex(current.index - 1)
        val next = BushelStepTier.byIndex(current.index + 1)
        return prev to next
    }

    /** 同阶判定：两个量值落入同一阶才为 true；任一非法即 false。
     *  适用条件：批量比对刻度档位时使用，避免逐条回查阶位。 */
    fun sameTier(first: Double, second: Double): Boolean {
        val a = classify(first)
        val b = classify(second)
        return a.ok && b.ok && a.tierIndex == b.tierIndex
    }

    /** 阶位描述串：成功落阶返回“阶名(下界~上界)”，非法返回错误说明。
     *  适用条件：注记卡片直接展示，不希望再拼字段。 */
    fun describe(value: Double): String {
        val result = classify(value)
        if (!result.ok) return result.message
        return "${result.tierLabel}[${result.lowerBound}, ${result.upperBound})"
    }

    /** 边界视图清单：转成不可变视图列表，供刻度轴渲染。 */
    fun boundaryViews(): List<BushelStepBoundaryView> {
        return BushelStepTier.ordered().map { BushelStepBoundaryView.from(it) }
    }
}
