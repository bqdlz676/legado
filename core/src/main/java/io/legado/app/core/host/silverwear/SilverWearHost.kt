package io.legado.app.core.host.silverwear

/**
 * 烫银边线·磨耗压痕宿主（纯 JVM，可单测；不取系统时钟、不碰平台类型）。
 *
 * 折算口径（全部整数）：
 * - 原始磨耗 raw = 摩擦次数 × 摩擦权重 + 压痕深 × 压痕权重。
 * - 磨耗 wear = raw 钳制到 0–1000；权重与阈值均为整数，不引入浮点。
 * - 露底 exposedBase = wear > 露底阈值；建议补烫 = 露底或达到补烫线。
 *
 * 状态迁移：负值进 Failed；次数与压痕均为 0 进 Empty；
 * 需补烫进 Degraded；其余进 Ready。统计随每次 diagnose 累加，不回滚。
 */
class SilverWearHost {

    private var stats: SilverWearStats = SilverWearStats.Empty

    /**
     * 诊断入口：一次输入产出四态之一；时间戳原样回传，宿主不另取时钟。
     */
    fun diagnose(input: WearInput): WearResult {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)

        if (input.frictionCount < 0 || input.indentDepth < 0) {
            stats = stats.copy(failedCount = stats.failedCount + 1)
            return WearResult.Failed(
                code = CODE_NEGATIVE,
                reasonKey = KEY_NEGATIVE,
                suggestionKey = SUG_NEGATIVE,
                nowMs = input.nowMs,
            )
        }
        if (input.frictionCount == 0 && input.indentDepth == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            return WearResult.Empty(
                reasonKey = KEY_NONE,
                suggestionKey = SUG_KEEP,
                nowMs = input.nowMs,
            )
        }

        val raw = input.frictionCount * FRICTION_WEIGHT + input.indentDepth * DEPTH_WEIGHT
        val wear = when {
            raw > WEAR_MAX -> WEAR_MAX
            raw < 0 -> 0
            else -> raw
        }
        val exposedBase = wear > EXPOSED_AT
        val needTouchUp = exposedBase || wear >= TOUCH_UP_AT
        val snapshot = WearSnapshot(
            frictionCount = input.frictionCount,
            indentDepth = input.indentDepth,
            wear = wear,
            exposedBase = exposedBase,
            needTouchUp = needTouchUp,
        )

        if (exposedBase) {
            stats = stats.copy(
                degradedCount = stats.degradedCount + 1,
                exposedCount = stats.exposedCount + 1,
                touchUpCount = stats.touchUpCount + 1,
            )
            return WearResult.Degraded(
                reasonKey = KEY_EXPOSED,
                suggestionKey = SUG_REGILD,
                snapshot = snapshot,
                nowMs = input.nowMs,
            )
        }
        if (needTouchUp) {
            stats = stats.copy(
                degradedCount = stats.degradedCount + 1,
                touchUpCount = stats.touchUpCount + 1,
            )
            return WearResult.Degraded(
                reasonKey = KEY_TOUCHUP,
                suggestionKey = SUG_REGILD,
                snapshot = snapshot,
                nowMs = input.nowMs,
            )
        }
        stats = stats.copy(readyCount = stats.readyCount + 1)
        return WearResult.Ready(snapshot = snapshot, nowMs = input.nowMs)
    }

    /** 结果对应的文案键：四态各取自己的 reason 键，壳层只做翻译。 */
    fun reasonOf(result: WearResult): String = when (result) {
        is WearResult.Ready -> KEY_OK
        is WearResult.Degraded -> result.reasonKey
        is WearResult.Empty -> result.reasonKey
        is WearResult.Failed -> result.reasonKey
    }

    /** 结果对应的建议键：壳层按此渲染动作按钮，就绪态给 NONE。 */
    fun suggestionOf(result: WearResult): String = when (result) {
        is WearResult.Ready -> SUG_NONE
        is WearResult.Degraded -> result.suggestionKey
        is WearResult.Empty -> result.suggestionKey
        is WearResult.Failed -> result.suggestionKey
    }

    /** 诊断时间戳回传：口径与入参一致，宿主不另取时钟。 */
    fun snapshotMs(result: WearResult): Long = when (result) {
        is WearResult.Ready -> result.nowMs
        is WearResult.Degraded -> result.nowMs
        is WearResult.Empty -> result.nowMs
        is WearResult.Failed -> result.nowMs
    }

    /** 只读累计统计，不参与判定。 */
    fun stats(): SilverWearStats = stats

    companion object {
        /** 磨耗上限，超出钳回。 */
        const val WEAR_MAX = 1000

        /** 露底阈值：磨耗严格大于该值判为露底。 */
        const val EXPOSED_AT = 820

        /** 补烫线：磨耗达到该值即建议补烫。 */
        const val TOUCH_UP_AT = 700

        /** 摩擦次数权重（整数）。 */
        const val FRICTION_WEIGHT = 2

        /** 压痕深权重（整数）。 */
        const val DEPTH_WEIGHT = 3

        /** 负值错误码。 */
        const val CODE_NEGATIVE = 1

        const val KEY_NEGATIVE = "silver.wear.negative"
        const val KEY_NONE = "silver.wear.none"
        const val KEY_EXPOSED = "silver.wear.exposed"
        const val KEY_TOUCHUP = "silver.wear.touchup"
        const val KEY_OK = "silver.wear.ok"

        const val SUG_NEGATIVE = "silver.wear.sug_check_input"
        const val SUG_KEEP = "silver.wear.sug_keep"
        const val SUG_REGILD = "silver.wear.sug_regild"
        const val SUG_NONE = "silver.wear.sug_none"
    }
}
