package io.legado.app.core.host.exportname

/**
 * 文件名生成统计只读快照（不可变，外部只读；快照与累计计数分离，避免壳层观测读到中途态）。
 *
 * @property eventTotal Host 收到的事件条数。
 * @property composed 落成文件名的条数。
 * @property sanitized 发生非法字符替换的条数。
 * @property truncated 书名段被截断的条数。
 * @property fallbackUsed 启用兜底书名的条数。
 */
data class NameStatsSnapshot(
    val eventTotal: Int,
    val composed: Int,
    val sanitized: Int,
    val truncated: Int,
    val fallbackUsed: Int,
)

/**
 * 文件名生成统计计数（计数型 monoid；累计计数与状态判定分离，
 * 壳层接线观测只消费 [snapshot]，不参与判定）。
 *
 * 合并规则（[merge]）：逐字段整数相加，零元为 [Empty]，满足结合律且与顺序无关。
 */
data class ExportnameStats(
    val eventTotal: Int = 0,
    val composed: Int = 0,
    val sanitized: Int = 0,
    val truncated: Int = 0,
    val fallbackUsed: Int = 0,
) {

    /** 事件计数步进；[n] 为本轮事件条数。 */
    fun bumpEvent(n: Int = 1): ExportnameStats = copy(eventTotal = eventTotal + n)

    /** 成名计数步进；[n] 为本轮落成名条数。 */
    fun bumpComposed(n: Int = 1): ExportnameStats = copy(composed = composed + n)

    /** 清洗计数步进；[n] 为本轮替换非法字符条数。 */
    fun bumpSanitized(n: Int = 1): ExportnameStats = copy(sanitized = sanitized + n)

    /** 截断计数步进；[n] 为本轮截断条数。 */
    fun bumpTruncated(n: Int = 1): ExportnameStats = copy(truncated = truncated + n)

    /** 兜底计数步进；[n] 为本轮启用兜底书名条数。 */
    fun bumpFallback(n: Int = 1): ExportnameStats = copy(fallbackUsed = fallbackUsed + n)

    /** 合并另一组统计：逐字段相加；[Empty] 为零元。 */
    fun merge(other: ExportnameStats): ExportnameStats = ExportnameStats(
        eventTotal = eventTotal + other.eventTotal,
        composed = composed + other.composed,
        sanitized = sanitized + other.sanitized,
        truncated = truncated + other.truncated,
        fallbackUsed = fallbackUsed + other.fallbackUsed,
    )

    /** 只读快照：字段固定，供后续接线观测打点。 */
    fun snapshot(): NameStatsSnapshot = NameStatsSnapshot(
        eventTotal = eventTotal,
        composed = composed,
        sanitized = sanitized,
        truncated = truncated,
        fallbackUsed = fallbackUsed,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ExportnameStats = ExportnameStats()
    }
}
