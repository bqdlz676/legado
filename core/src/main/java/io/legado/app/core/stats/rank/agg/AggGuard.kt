package io.legado.app.core.stats.rank.agg

import kotlin.math.min

/**
 * 读数异常防护：单次超上限判异常并留痕、总量封顶。
 *
 * 留痕口径对齐 ReadingHeatmapBinner.DirtyTrace：异常 / 越界条目不静默丢弃，原值原样留存
 * [GuardTrace] 供回查；被拒条目不入累计，封顶条目按上限入累计。防护阈值可由构造注入，
 * 不写死唯一默认；本件纯算术，不读时钟、不打日志、不引随机。
 *
 * @param maxSingleChars 单条字数上限；超过判异常整条拒绝。
 * @param maxSingleMs 单条时长毫秒上限；超过判异常整条拒绝。
 * @param maxTotalChars 单书累计字数封顶。
 * @param maxTotalMs 单书累计时长毫秒封顶。
 */
class AggGuard(
    val maxSingleChars: Int = DEFAULT_MAX_SINGLE_CHARS,
    val maxSingleMs: Long = DEFAULT_MAX_SINGLE_MS,
    val maxTotalChars: Long = DEFAULT_MAX_TOTAL_CHARS,
    val maxTotalMs: Long = DEFAULT_MAX_TOTAL_MS,
) {

    companion object {
        /** 默认单条字数上限。 */
        const val DEFAULT_MAX_SINGLE_CHARS = 100_000

        /** 默认单条时长上限：1 小时。 */
        const val DEFAULT_MAX_SINGLE_MS = 3_600_000L

        /** 默认单书累计字数封顶。 */
        const val DEFAULT_MAX_TOTAL_CHARS = 10_000_000L

        /** 默认单书累计时长封顶：24 小时。 */
        const val DEFAULT_MAX_TOTAL_MS = 86_400_000L

        /** 留痕原因：读数为负。 */
        const val REASON_NEGATIVE = "读数为负"

        /** 留痕原因：读数为零（非正忽略）。 */
        const val REASON_ZERO = "读数为零"

        /** 留痕原因：单次字数超上限。 */
        const val REASON_OVERFLOW_CHARS = "单次字数超上限"

        /** 留痕原因：单次时长超上限。 */
        const val REASON_OVERFLOW_MS = "单次时长超上限"
    }

    private val _traces = mutableListOf<GuardTrace>()

    /** 已留痕异常条目；出口为新列表，内部副本不外露。 */
    val traces: List<GuardTrace> get() = _traces.toList()

    /**
     * 裁决一条记录：合法返回钳制后的可入累计记录；异常返回 null 并留痕。
     * - 字数为负：判异常留痕，整条拒绝。
     * - 字数为零：非正忽略，留痕后拒绝。
     * - 字数 / 时长超单次上限：判异常留痕，整条拒绝。
     */
    fun inspect(record: BookRead): BookRead? {
        when {
            record.chars < 0 -> {
                trace(record, REASON_NEGATIVE, record.chars.toLong())
                return null
            }
            record.chars == 0 -> {
                trace(record, REASON_ZERO, 0L)
                return null
            }
            record.chars > maxSingleChars -> {
                trace(record, REASON_OVERFLOW_CHARS, record.chars.toLong())
                return null
            }
            record.durationMs > maxSingleMs -> {
                trace(record, REASON_OVERFLOW_MS, record.durationMs)
                return null
            }
        }
        return record.copy(
            chars = record.chars.coerceAtLeast(0),
            durationMs = record.durationMs.coerceAtLeast(0L),
        )
    }

    /**
     * 总量封顶：把书维累计钳到单书总上限；负值已由 [BookStat.create] 钳 0，此处不再重复。
     */
    fun cap(stat: BookStat): BookStat = BookStat.create(
        bookId = stat.bookId,
        bookName = stat.bookName,
        totalChars = min(stat.totalChars, maxTotalChars),
        totalMs = min(stat.totalMs, maxTotalMs),
        lastReadMs = stat.lastReadMs,
        progress = stat.progress,
    )

    private fun trace(record: BookRead, reason: String, reported: Long) {
        _traces += GuardTrace(
            bookId = record.bookId,
            bookName = record.bookName,
            reportedValue = reported,
            reason = reason,
            readMs = record.readMs,
        )
    }

    /**
     * 异常留痕载体：原值原样留存，不截断、不钳制。
     *
     * @param bookId 入参书 id。
     * @param bookName 入参书名快照。
     * @param reportedValue 入参原始值（字数或时长毫秒），不截断。
     * @param reason 判定分支一句话说明，取值见本件常量。
     * @param readMs 入参阅读时刻。
     */
    data class GuardTrace(
        val bookId: String,
        val bookName: String,
        val reportedValue: Long,
        val reason: String,
        val readMs: Long,
    )
}
