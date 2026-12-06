package io.legado.app.core.host.statsheet.agg

/**
 * 一笔阅读增量（不可变纯数据）：字数 / 净时长 / 翻页次数三度量。
 *
 * 为什么三度量同装一件——折叠、守恒校验、视图行都要同时取这三项，拆开容易出现
 * 字数与时长口径错位；字段一次算死，外部改不动内部值。
 *
 * @param chars 前进字数（非负由折叠侧保证；回读不计入正向）。
 * @param durationMs 净阅读时长（毫秒，非负）。
 * @param pageTurns 翻页次数（非负）。
 */
data class ReadingDelta(
    val chars: Int,
    val durationMs: Long,
    val pageTurns: Int,
) {

    /** 三度量全为 0 即零增量。 */
    fun isZero(): Boolean = chars == 0 && durationMs == 0L && pageTurns == 0

    /** 叠加另一笔增量，返回新实例；本实例不变。 */
    operator fun plus(other: ReadingDelta): ReadingDelta = ReadingDelta(
        chars = chars + other.chars,
        durationMs = durationMs + other.durationMs,
        pageTurns = pageTurns + other.pageTurns,
    )

    companion object {
        /** 全局共享零增量实例；不可变，调用方拿不到可改的内部状态。 */
        val ZERO: ReadingDelta = ReadingDelta(0, 0L, 0)

        /** 零增量工厂，等价 [ZERO]；命名与折叠口径对齐。 */
        fun zero(): ReadingDelta = ZERO
    }
}
