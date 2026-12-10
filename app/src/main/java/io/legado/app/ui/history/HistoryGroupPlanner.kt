package io.legado.app.ui.history

/**
 * WB301 · 阅读历史「时间分组与空组省略」纯函数规划器（ui/history 层纯 JVM）。
 *
 * 为什么存在：阅读历史列表要按「今天 / 昨天 / 本周 / 更早」分段回显，无条目的段不占位，
 * 段内最新在前。把这份分组裁决从 ViewModel / 列表适配器抽成无状态纯函数：同一
 * `(entries, currentEpochMs, zoneOffsetMinutes)` 两次调用结论逐字段一致；不联网、不读
 * 系统时钟、不持有可变状态、不做持久化，可在单测里逐分支推演。
 *
 * 〔输入输出口径〕
 * - 输入：条目时间戳表 [entries]（epoch 毫秒，`Long`，顺序不做约定）+ 当前时刻
 *   [currentEpochMs]（毫秒，唯一时间来源）+ 记录地相对 UTC 的偏移分钟数 [zoneOffsetMinutes]；
 * - 输出：[HistoryGroupPlan]——已分组带非空桶列表 / 空历史 / 拒绝带细分原因；
 * - 本件只做时间分桶与排序，不碰检索执行、词条归并、淘汰留痕与视图展现（W22 分域）。
 *
 * 〔裁决顺序，按序执行，命中即落态〕
 * 1. 时区偏移越界：[zoneOffsetMinutes] 落在 [MIN_OFFSET_MINUTES, MAX_OFFSET_MINUTES] 之外，
 *    先于条目校验，落 [HistoryRejectReason.OFFSET_OUT_OF_RANGE]；
 * 2. 空列表：无条目可分，落 [HistoryGroupPlan.Empty]；
 * 3. 负时刻：任一条目时间戳 < 0，落 [HistoryRejectReason.NEGATIVE_TIMESTAMP]；
 * 4. 未来时刻：任一条目晚于 [currentEpochMs]，落 [HistoryRejectReason.FUTURE_TIMESTAMP]；
 * 5. 归桶：按本地自然日序号落今天 / 昨天 / 本周 / 更早；空桶省略；桶内时间戳降序。
 *
 * 〔日界与周界口径〕本地墙钟 = epoch 毫秒 + 偏移毫秒；自然日序号为本地墙钟对 [DAY_MS]
 * 向下取整的天数；自然周以周一为起点（1970-01-01 为周四，周一序号 0 时周四偏移 3）。
 * 边界时刻（恰落 00:00）按自然日序号确定归属，规则固定，不随调用顺序漂移。
 */
object HistoryGroupPlanner {

    /** 一日毫秒数（24 小时 × 60 分 × 60 秒 × 1000）；纯算术日界除数。 */
    const val DAY_MS: Long = 86_400_000L

    /**
     * 合法时区偏移下限：UTC-12:00，对应 -720 分钟。
     *
     * 锚点（W21）：`core/src/main/java/io/legado/app/core/stats/WeeklyReadingAccumulator.kt:152`
     * `MIN_OFFSET_MINUTES = -720`；同层 `app/src/main/java/io/legado/app/ui/readRecord/
     * ReadDurationSplitter.kt:25` 同档取值，口径不双立。
     */
    const val MIN_OFFSET_MINUTES: Int = -720

    /**
     * 合法时区偏移上限：UTC+14:00，对应 +840 分钟。
     *
     * 锚点（W21）：`core/src/main/java/io/legado/app/core/stats/WeeklyReadingAccumulator.kt:155`
     * `MAX_OFFSET_MINUTES = 840`；同层 `app/src/main/java/io/legado/app/ui/readRecord/
     * ReadDurationSplitter.kt:28` 同档取值。
     */
    const val MAX_OFFSET_MINUTES: Int = 840

    /** 每分钟毫秒数；偏移分钟数折偏移毫秒的换算系数。 */
    private const val MILLIS_PER_MINUTE: Long = 60_000L

    /** 拒绝原因：时间戳为负。 */
    private const val REASON_NEGATIVE_TIMESTAMP: String = "时间戳为负，epoch 毫秒口径非法"

    /** 拒绝原因：时间戳晚于当前时刻。 */
    private const val REASON_FUTURE_TIMESTAMP: String = "时间戳晚于当前时刻，时钟未回拨口径下拒绝"

    /** 拒绝原因：时区偏移越界。 */
    private const val REASON_OFFSET_OUT_OF_RANGE: String =
        "时区偏移越界，须落在 [$MIN_OFFSET_MINUTES, $MAX_OFFSET_MINUTES] 分钟内"

    /**
     * 分组入口：纯函数，不修改入参时间戳表，不做持久化。
     *
     * @param entries 条目时间戳表；`Long` 毫秒口径；入参类型非空，调用方不得传 `null` 元素
     * @param currentEpochMs 当前时刻纪元毫秒；唯一时间来源，本件不读系统时钟
     * @param zoneOffsetMinutes 记录地相对 UTC 的偏移分钟数；合法区间
     *        [MIN_OFFSET_MINUTES, MAX_OFFSET_MINUTES]
     * @return [HistoryGroupPlan.Grouped] 携带非空桶列表；空列表落 [HistoryGroupPlan.Empty]；
     *         边界越界落 [HistoryGroupPlan.Rejected]
     */
    fun plan(
        entries: List<Long>,
        currentEpochMs: Long,
        zoneOffsetMinutes: Int,
    ): HistoryGroupPlan {
        if (zoneOffsetMinutes < MIN_OFFSET_MINUTES || zoneOffsetMinutes > MAX_OFFSET_MINUTES) {
            return HistoryGroupPlan.Rejected(
                reason = HistoryRejectReason.OFFSET_OUT_OF_RANGE,
                message = REASON_OFFSET_OUT_OF_RANGE,
            )
        }

        if (entries.isEmpty()) {
            return HistoryGroupPlan.Empty
        }

        for (timestamp in entries) {
            if (timestamp < 0L) {
                return HistoryGroupPlan.Rejected(
                    reason = HistoryRejectReason.NEGATIVE_TIMESTAMP,
                    message = REASON_NEGATIVE_TIMESTAMP,
                )
            }
            if (timestamp > currentEpochMs) {
                return HistoryGroupPlan.Rejected(
                    reason = HistoryRejectReason.FUTURE_TIMESTAMP,
                    message = REASON_FUTURE_TIMESTAMP,
                )
            }
        }

        val offsetMs = zoneOffsetMinutes.toLong() * MILLIS_PER_MINUTE
        val todayDay = floorDiv(currentEpochMs + offsetMs, DAY_MS)
        val weekday = floorMod(todayDay + 3L, 7L)
        val weekStartDay = todayDay - weekday

        val buckets = mutableMapOf<HistoryBucketKind, MutableList<Long>>()
        for (kind in HistoryBucketKind.entries) {
            buckets[kind] = mutableListOf<Long>()
        }
        for (timestamp in entries) {
            val day = floorDiv(timestamp + offsetMs, DAY_MS)
            val kind = bucketOf(day, todayDay, weekStartDay)
            buckets.getValue(kind) += timestamp
        }

        val ordered = HistoryBucketKind.entries.mapNotNull { kind ->
            val list = buckets.getValue(kind)
            if (list.isEmpty()) {
                return@mapNotNull null
            }
            HistoryGroupBucket(
                kind = kind,
                label = labelOf(kind),
                timestamps = list.sortedDescending(),
            )
        }
        return HistoryGroupPlan.Grouped(ordered)
    }

    /**
     * 自然日序号归桶：今天 → 昨天 → 本周 → 更早；边界日序号相等即落对应桶。
     *
     * @param day 条目本地自然日序号
     * @param todayDay 当前时刻本地自然日序号
     * @param weekStartDay 当前自然周周一的自然日序号
     */
    private fun bucketOf(
        day: Long,
        todayDay: Long,
        weekStartDay: Long,
    ): HistoryBucketKind = when {
        day == todayDay -> HistoryBucketKind.TODAY
        day == todayDay - 1L -> HistoryBucketKind.YESTERDAY
        day >= weekStartDay -> HistoryBucketKind.THIS_WEEK
        else -> HistoryBucketKind.OLDER
    }

    /** 桶类别 → 中文标签；标签集中在 [HistoryGroupLabels]，不在分支内散落字面量。 */
    private fun labelOf(kind: HistoryBucketKind): String = when (kind) {
        HistoryBucketKind.TODAY -> HistoryGroupLabels.TODAY
        HistoryBucketKind.YESTERDAY -> HistoryGroupLabels.YESTERDAY
        HistoryBucketKind.THIS_WEEK -> HistoryGroupLabels.THIS_WEEK
        HistoryBucketKind.OLDER -> HistoryGroupLabels.OLDER
    }

    /** 整数向下取整除法：Kotlin `/` 对负数向零取整，日界回推必须向下取整。 */
    private fun floorDiv(value: Long, divisor: Long): Long {
        val quotient = value / divisor
        val remainder = value % divisor
        return if (remainder != 0L && (value < 0L) != (divisor < 0L)) quotient - 1L else quotient
    }

    /** 整数向下取整模：周序号回推与 [floorDiv] 同一套向下取整口径，避免负日序号错位。 */
    private fun floorMod(value: Long, divisor: Long): Long =
        value - floorDiv(value, divisor) * divisor
}
