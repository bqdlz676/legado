package io.legado.app.core.stats.model

/**
 * 一条阅读区间（不可变纯数据；聚合层只读它，不就地改字段）。
 *
 * 为什么不读系统钟：起点 / 终点一律由上层入参注入，本件不调 `System.currentTimeMillis()`、
 * 不引日期库、不持有任何会话状态；同一批输入反复裁决结论恒定，便于回放与单测复现。
 *
 * @param bookId 书籍标识；同书区间才允许合并，不同书不混并。
 * @param startMs 区间起点（epoch 毫秒，由上层给定）。
 * @param endMs 区间终点（epoch 毫秒，由上层给定；早于起点时时长按 0 兜底，不抛负值）。
 * @param chars 本段阅读字数（整数；跨天切片时由聚合层按毫秒比例分摊）。
 */
data class ReadingSpan(
    val bookId: String,
    val startMs: Long,
    val endMs: Long,
    val chars: Int,
) {

    /**
     * 区间时长毫秒。终点早于起点（倒置）时归 0：读数层只丢这条坏区间，不把负时长累加进统计，
     * 也不抛运行时异常；零时长区间同样为 0。
     */
    val durationMs: Long
        get() = if (endMs > startMs) endMs - startMs else 0L

    /**
     * 判断能否与 [other] 合并为一段连续阅读区间。
     *
     * 可并口径：同一本书，且两段之间的空当（或重叠量）不超过 [gapMs]。空当取两段之间的
     * 最近边界差；互相重叠时空当按 0 计。本方法不假设入参有序，双向都比对。
     *
     * @param other 待比对区间；书号不同直接不可并。
     * @param gapMs 允许的最大空当毫秒，默认 60_000L（一分钟内的停顿视为同一段）。
     * @return true = 可合并；false = 须各自独立入表。
     */
    fun mergeable(other: ReadingSpan, gapMs: Long = 60_000L): Boolean {
        if (bookId != other.bookId) return false
        val gap = when {
            other.startMs >= this.endMs -> other.startMs - this.endMs
            this.startMs >= other.endMs -> this.startMs - other.endMs
            else -> 0L // 两段互相重叠
        }
        return gap in 0L..gapMs
    }
}
