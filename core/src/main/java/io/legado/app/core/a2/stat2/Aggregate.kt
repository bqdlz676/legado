package io.legado.app.core.a2.stat2

/**
 * 聚合粒度：按日 / 按周 / 按月。
 *
 * 三粒度收口在枚举里：上层只传粒度，不自己拼桶键；否则周桶与月桶的归并
 * 口径会在不同页面漂移（比如一处周一起始、一处周日起始）。
 */
enum class Granularity {
    /** 按自然日归桶。 */
    DAY,

    /** 按 7 日一周归桶；周起点为 epoch 对齐周，不绑定星期几显示。 */
    WEEK,

    /** 按自然月归桶。 */
    MONTH,
}

/**
 * 聚合桶：键 + 可读标签 + 累计时长 + 会话数。
 *
 * @param key 桶排序键：日为 epoch 日序号，周为周序号，月为 year*12+monthIndex
 * @param label 展示标签：日/周为日期，月为 yyyy-MM
 * @param durationMillis 桶内净时长合计
 * @param sessionCount 桶内会话条数
 */
data class Bucket(
    val key: Long,
    val label: String,
    val durationMillis: Long,
    val sessionCount: Long,
)

/**
 * 聚合结果：桶清单（按键升序）+ 两项边界标记。
 *
 * @param buckets 归并后的桶；空区间时为空表
 * @param emptyRange 区间为空（起点晚于终点）或无会话时为 true
 * @param clamped 区间跨度超出最大跨度被钳制时为 true
 */
data class AggregateResult(
    val buckets: List<Bucket>,
    val emptyRange: Boolean,
    val clamped: Boolean,
)

/** 会话聚合器：只做归桶与跨度闸，不持久化、不排序页面。 */
object SessionAggregate {

    /**
     * 把一批会话按粒度归桶到 [fromMillis, toMillis) 区间。
     *
     * 口径：
     * 1. 起点晚于终点，或会话清单为空 → [AggregateResult.emptyRange] 返空表；
     * 2. 跨度大于 [maxSpanMillis]（>0 时生效）→ 终点钳到起点 + 最大跨度，标 clamped；
     * 3. invalid 会话不计时长也不入桶；
     * 4. 会话按开始时刻落桶，桶内时长累加，桶清单按键升序输出。
     */
    fun aggregate(
        sessions: List<Session>,
        fromMillis: Long,
        toMillis: Long,
        granularity: Granularity,
        maxSpanMillis: Long,
    ): AggregateResult {
        if (fromMillis > toMillis || sessions.isEmpty()) {
            return AggregateResult(emptyList(), emptyRange = true, clamped = false)
        }

        var effectiveTo = toMillis
        var clamped = false
        val span = toMillis - fromMillis
        if (maxSpanMillis > 0L && span > maxSpanMillis) {
            effectiveTo = fromMillis + maxSpanMillis
            clamped = true
        }

        val buckets = LinkedHashMap<Long, MutableBucket>()
        for (session in sessions) {
            if (session.invalid) continue
            if (session.startMillis < fromMillis || session.startMillis >= effectiveTo) continue
            val key = bucketKey(session.startMillis, granularity)
            val bucket = buckets.getOrPut(key) { MutableBucket(key, bucketLabel(key, granularity)) }
            bucket.durationMillis += session.durationMillis
            bucket.sessionCount++
        }

        val frozen = buckets.values.sortedBy { it.key }.map {
            Bucket(it.key, it.label, it.durationMillis, it.sessionCount)
        }
        return AggregateResult(frozen, emptyRange = false, clamped = clamped)
    }

    private fun bucketKey(millis: Long, granularity: Granularity): Long {
        val day = Session.epochDay(millis)
        return when (granularity) {
            Granularity.DAY -> day
            Granularity.WEEK -> floorDiv(day, 7)
            Granularity.MONTH -> {
                val (year, month, _) = civil(day)
                year * 12L + (month - 1)
            }
        }
    }

    private fun bucketLabel(key: Long, granularity: Granularity): String {
        return when (granularity) {
            Granularity.DAY -> labelDay(key)
            Granularity.WEEK -> labelDay(key * 7)
            Granularity.MONTH -> {
                val year = (key / 12).toInt()
                val month = (key % 12).toInt() + 1
                "$year-${pad2(month)}"
            }
        }
    }

    /** 可变桶内累加器：归并完成后一次性冻结成 [Bucket]，外层不碰可变状态。 */
    private class MutableBucket(
        val key: Long,
        val label: String,
        var durationMillis: Long = 0L,
        var sessionCount: Long = 0L,
    )

    private fun floorDiv(a: Long, b: Long): Long {
        val q = a / b
        val r = a % b
        return if (r != 0L && ((a < 0L) xor (b < 0L))) q - 1 else q
    }

    /** epoch 日序号 -> 公历年月日；手工换算避免引入日历库，保持纯 JVM 内核。 */
    private fun civil(day: Long): Triple<Int, Int, Int> {
        val z = day + 719468
        val era = floorDiv(z, 146097)
        val doe = z - era * 146097
        val yoe = (doe - doe / 1460 + doe / 36524 - doe / 146096) / 365
        val year = yoe + era * 400
        val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
        val mp = (5 * doy + 2) / 153
        val d = doy - (153 * mp + 2) / 5 + 1
        val m = if (mp < 10) mp + 3 else mp - 9
        val resolvedYear = if (m <= 2) year + 1 else year
        return Triple(resolvedYear.toInt(), m.toInt(), d.toInt())
    }

    private fun labelDay(day: Long): String {
        val (year, month, d) = civil(day)
        return "$year-${pad2(month)}-${pad2(d)}"
    }

    private fun pad2(value: Int): String = if (value < 10) "0$value" else value.toString()
}
