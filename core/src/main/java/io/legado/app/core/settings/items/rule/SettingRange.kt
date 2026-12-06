package io.legado.app.core.settings.items.rule

/**
 * 越界策略：夹取或拒绝，二选一，在构造期定死；运行期不再摇摆（纯 JVM）。
 *
 * 为什么必须确定：同一批设置项若有的夹取有的拒绝，UI 无法预判写入是否生效；策略随区间
 * 一起声明，校验层按同一口径收口，避免「这次夹了、下次拒了」的不确定行为。
 */
enum class BoundPolicy {
    /** 越界值夹回最近的合法边界，再按步进对齐网格。 */
    CLAMP,

    /** 越界值直接判非法，不替用户改值。 */
    REJECT,
}

/**
 * 数值区间与步进约束：上下界 + 步长 + 越界策略。
 *
 * @param min 下界（含）。
 * @param max 上界（含）；必须不小于 [min]。
 * @param step 步长；必须大于 0。界内值对齐到 `min + n·step` 网格。
 * @param policy 越界策略；构造期定死，[resolve] 不另选。
 */
data class SettingRange(
    val min: Double,
    val max: Double,
    val step: Double,
    val policy: BoundPolicy,
) {
    init {
        require(min <= max) { "区间下界不能大于上界: min=$min, max=$max" }
        require(step > 0.0) { "步进必须大于 0: step=$step" }
    }

    /** 区间判定封闭结果族；不抛异常，越界走具体分支带回原因。 */
    sealed interface RangeResult {
        /** 界内（已按步进对齐），值可直接采用。 */
        data class Accepted(val value: Double) : RangeResult

        /** CLAMP 策略下越界被夹回边界并对齐；[reason] 说明被夹向哪一侧。 */
        data class Clamped(val value: Double, val reason: String) : RangeResult

        /** REJECT 策略下越界被判非法；调用方回落默认或留提示，不采用该值。 */
        data class Rejected(val reason: String) : RangeResult
    }

    /**
     * 解析一个待写入值：先判越界，再按策略收口，最后步进对齐。
     * 纯函数：同输入两次结果一致；不读时钟、不碰存储。
     */
    fun resolve(value: Double): RangeResult {
        if (value < min) {
            return when (policy) {
                BoundPolicy.CLAMP -> RangeResult.Clamped(snap(min), "低于下界 $min，夹取下界")
                BoundPolicy.REJECT -> RangeResult.Rejected("低于下界 $min: $value")
            }
        }
        if (value > max) {
            return when (policy) {
                BoundPolicy.CLAMP -> RangeResult.Clamped(snap(max), "高于上界 $max，夹取上界")
                BoundPolicy.REJECT -> RangeResult.Rejected("高于上界 $max: $value")
            }
        }
        return RangeResult.Accepted(snap(value))
    }

    /** 对齐到步进网格：就近取整，对齐后再夹回边界，防止浮点误差顶出界外。 */
    private fun snap(value: Double): Double {
        val n = Math.round((value - min) / step)
        val aligned = min + n * step
        return aligned.coerceIn(min, max)
    }
}
