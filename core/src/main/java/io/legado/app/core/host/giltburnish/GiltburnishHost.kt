package io.legado.app.core.host.giltburnish

import kotlin.math.min

/**
 * 刷金打磨测算宿主（纯 JVM，可单测；不取系统时钟、不碰平台类型）。
 *
 * 测算口径（全部整数，除法前先判零）：
 * - 反射强度 reflect = 压力 × 光泽度 / 1000（整数除法，除数恒为常数）。
 * - 达标 met = reflect ≥ 阈值 700。
 * - 建议压力：达标沿用当前压力；未达标按阈值反推补足压力，封顶 1000；
 *   光泽度为 0 时反推不可行，直接给封顶压力。
 * - 单位压力反射贡献 avgPerUnit = reflect / 压力；压力为 0 时恒 0，不做除法。
 *
 * 状态迁移：负值进 Failed；压力 0 进 Empty；越界钳制进 Degraded；
 * 反射未达标进 Degraded；其余进 Ready。统计随每次 diagnose 累加，不回滚。
 */
class GiltburnishHost {

    private var stats: GiltburnishStats = GiltburnishStats.Empty

    /**
     * 诊断入口：一次输入产出四态之一；时间戳原样回传，宿主不另取时钟。
     */
    fun diagnose(input: BurnishInput): BurnishResult {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)

        if (input.pressure < 0 || input.gloss < 0) {
            stats = stats.copy(failedCount = stats.failedCount + 1)
            return BurnishResult.Failed(
                code = CODE_NEGATIVE,
                reasonKey = KEY_NEGATIVE,
                suggestionKey = SUG_NEGATIVE,
                nowMs = input.nowMs,
            )
        }
        if (input.pressure == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            return BurnishResult.Empty(
                reasonKey = KEY_IDLE,
                suggestionKey = SUG_START,
                nowMs = input.nowMs,
            )
        }

        val pressure = min(input.pressure, PRESSURE_MAX)
        val gloss = min(input.gloss, GLOSS_MAX)
        val clamped = pressure != input.pressure || gloss != input.gloss

        val reflect = pressure * gloss / SCALE
        val met = reflect >= THRESHOLD
        val suggestedPressure = when {
            met -> pressure
            gloss == 0 -> PRESSURE_MAX
            else -> min(PRESSURE_MAX, ceilDiv(THRESHOLD * SCALE, gloss))
        }
        val avgPerUnit = reflect / pressure
        val snapshot = BurnishSnapshot(
            pressure = pressure,
            gloss = gloss,
            reflect = reflect,
            met = met,
            suggestedPressure = suggestedPressure,
            avgPerUnit = avgPerUnit,
        )

        if (clamped) {
            stats = stats.copy(
                degradedCount = stats.degradedCount + 1,
                clampedCount = stats.clampedCount + 1,
            )
            return BurnishResult.Degraded(
                reasonKey = KEY_CLAMPED,
                suggestionKey = SUG_CHECK_RANGE,
                snapshot = snapshot,
                nowMs = input.nowMs,
            )
        }
        if (!met) {
            stats = stats.copy(
                degradedCount = stats.degradedCount + 1,
                belowCount = stats.belowCount + 1,
            )
            return BurnishResult.Degraded(
                reasonKey = KEY_BELOW,
                suggestionKey = SUG_RAISE_PRESSURE,
                snapshot = snapshot,
                nowMs = input.nowMs,
            )
        }
        stats = stats.copy(readyCount = stats.readyCount + 1)
        return BurnishResult.Ready(snapshot = snapshot, nowMs = input.nowMs)
    }

    /** 结果对应的文案键：四态各取自己的 reason 键，壳层只做翻译。 */
    fun reasonOf(result: BurnishResult): String = when (result) {
        is BurnishResult.Ready -> KEY_OK
        is BurnishResult.Degraded -> result.reasonKey
        is BurnishResult.Empty -> result.reasonKey
        is BurnishResult.Failed -> result.reasonKey
    }

    /** 结果对应的建议键：壳层按此渲染动作按钮，就绪态给 NONE。 */
    fun suggestionOf(result: BurnishResult): String = when (result) {
        is BurnishResult.Ready -> SUG_NONE
        is BurnishResult.Degraded -> result.suggestionKey
        is BurnishResult.Empty -> result.suggestionKey
        is BurnishResult.Failed -> result.suggestionKey
    }

    /** 诊断时间戳回传：口径与入参一致，宿主不另取时钟。 */
    fun snapshotMs(result: BurnishResult): Long = when (result) {
        is BurnishResult.Ready -> result.nowMs
        is BurnishResult.Degraded -> result.nowMs
        is BurnishResult.Empty -> result.nowMs
        is BurnishResult.Failed -> result.nowMs
    }

    /** 只读累计统计，不参与判定。 */
    fun stats(): GiltburnishStats = stats

    /** 向上取整除法：除数已由调用方判过非零，纯整数运算。 */
    private fun ceilDiv(numerator: Int, denominator: Int): Int =
        (numerator + denominator - 1) / denominator

    companion object {
        /** 反射强度归一化除数（同时是压力 / 光泽度上限）。 */
        const val SCALE = 1000

        /** 达标阈值：反射强度 ≥ 700 视为达标。 */
        const val THRESHOLD = 700

        /** 压力上限。 */
        const val PRESSURE_MAX = 1000

        /** 光泽度上限。 */
        const val GLOSS_MAX = 1000

        /** 负值错误码。 */
        const val CODE_NEGATIVE = 1

        const val KEY_NEGATIVE = "gilt.burnish.negative"
        const val KEY_IDLE = "gilt.burnish.idle"
        const val KEY_CLAMPED = "gilt.burnish.clamped"
        const val KEY_BELOW = "gilt.burnish.below"
        const val KEY_OK = "gilt.burnish.ok"

        const val SUG_NEGATIVE = "gilt.burnish.sug_check_input"
        const val SUG_START = "gilt.burnish.sug_start"
        const val SUG_CHECK_RANGE = "gilt.burnish.sug_check_range"
        const val SUG_RAISE_PRESSURE = "gilt.burnish.sug_raise_pressure"
        const val SUG_NONE = "gilt.burnish.sug_none"
    }
}
