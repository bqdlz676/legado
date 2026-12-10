package io.legado.app.core.a2.provider2

/**
 * 源优先级排队辅助件：按分值排队，失效源降级到队尾，是能力判定的第二支路门面。
 *
 * 为什么独立成件：[SourceCapability] 回答「这个源能不能用」，本件回答「一批源先排谁、
 * 谁该降级」；判定口径与排队口径分件，源列表改动不会牵动能力位公式。本件不持有
 * 会话状态，排队依据由调用方注入。
 */
object SourceQueue {

    /** 排队条目：源标识、分值与存活标记。 */
    data class RankEntry(
        val sourceId: String,
        val score: Double,
        val alive: Boolean,
    )

    /** 排队回执三态。 */
    sealed interface QueueOutcome {

        /** 排队成功：按分值降序的条目表。 */
        data class Assumed(val order: List<RankEntry>) : QueueOutcome

        /** 有失效源被降级到队尾，回执带上降级条数与剩余顺序。 */
        data class Clamped(
            val order: List<RankEntry>,
            val degradedCount: Int,
        ) : QueueOutcome

        /** 整批输入非法：返回空表兜底，不抛异常、不返 null。 */
        data class Invalid(
            val field: String,
            val rawValue: String,
            val fallback: List<RankEntry>,
        ) : QueueOutcome
    }

    /**
     * 对一批源排队：存活源按分值降序在前，失效源统一降到队尾。
     *
     * 纯函数：空表判 Invalid；至少一条存活时正常出队，存在失效源时回执标 Clamped。
     */
    fun prioritize(entries: List<RankEntry>): QueueOutcome {
        if (entries.isEmpty()) {
            return QueueOutcome.Invalid(
                field = "entries",
                rawValue = "",
                fallback = emptyList(),
            )
        }
        val alive = entries.filter { it.alive }.sortedWith(
            compareByDescending<RankEntry> { it.score }.thenBy { it.sourceId },
        )
        val dead = entries.filter { !it.alive }
        val order = alive + dead
        val degraded = dead.size
        return if (degraded > 0) {
            QueueOutcome.Clamped(order = order, degradedCount = degraded)
        } else {
            QueueOutcome.Assumed(order = order)
        }
    }

    /**
     * 把失效源标记为降级档：返回同标识、分值不变的降级副本，不改原条目。
     */
    fun degrade(entry: RankEntry): RankEntry {
        return entry.copy(alive = false)
    }

    /**
     * 取排队首位；空表返回 null 由调用方兜底，本件不猜源。
     */
    fun pickBest(entries: List<RankEntry>): RankEntry? {
        if (entries.isEmpty()) return null
        return prioritize(entries).let { outcome ->
            when (outcome) {
                is QueueOutcome.Assumed -> outcome.order.firstOrNull()
                is QueueOutcome.Clamped -> outcome.order.firstOrNull()
                is QueueOutcome.Invalid -> null
            }
        }
    }

    /** 队列总分：存活源分值之和；空表返回 0，失效源不计入。 */
    fun aliveScoreTotal(entries: List<RankEntry>): Double {
        if (entries.isEmpty()) return 0.0
        return entries.filter { it.alive }.sumOf { it.score }
    }

    /** 条目是否可入队：标识非空且分值非负；脏条目不进排队表。 */
    fun isValidEntry(entry: RankEntry): Boolean {
        if (entry.sourceId.isBlank()) return false
        if (entry.score.isNaN() || entry.score < 0.0) return false
        return true
    }
}
