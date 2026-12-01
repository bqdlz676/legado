package io.legado.app.core.stats

import java.time.LocalDate
import java.time.temporal.WeekFields
import kotlin.math.floorDiv
import kotlin.math.floorMod

/**
 * 一条阅读计时记录的纯 JVM 数据载体。
 *
 * 为什么独立成 data class：计时落库层、进度环层都要复用同一组字段；把时刻 / 时长 / 时区偏移
 * 捆在一起传入，避免调用侧把「UTC 时刻」和「本地墙钟」混传造成归周错位。
 *
 * @param id 记录唯一标识；同一自然周内 id 重复会进入重复留痕分支
 * @param recordedAtEpochMs 记录发生时刻的纪元毫秒（UTC epoch），禁止为负
 * @param durationMs 该次阅读时长（毫秒）；合法区间为开下界、闭上界 (0, [MAX_DURATION_MS])
 * @param zoneOffsetMinutes 记录发生地相对 UTC 的偏移分钟数；合法区间 [MIN_OFFSET_MINUTES, MAX_OFFSET_MINUTES]
 */
data class ReadRecord(
    val id: String,
    val recordedAtEpochMs: Long,
    val durationMs: Long,
    val zoneOffsetMinutes: Int,
)

/**
 * 单条被剔除记录的留痕载体。
 *
 * 为什么剔除也要留痕：时长异常 / 越界记录不允许静默丢弃；上游需要凭这份痕迹回查脏数据来源。
 */
data class AbnormalTrace(
    /** 被剔除记录的 id；入参非法分支里可能为空。 */
    val recordId: String,
    /** 被剔除记录的发生时刻纪元毫秒，便于回源定位。 */
    val recordedAtEpochMs: Long,
    /** 被剔除记录上报的时长（毫秒），原样留存不截断。 */
    val durationMs: Long,
    /** 剔除原因的一句话说明，取值来自本模块常量对应的判定分支。 */
    val reason: String,
)

/**
 * 同一自然周内重复记录的去重留痕载体。
 *
 * 为什么必须显式留痕：去重策略是「保留时长较大者」，被丢弃的一条不能无声消失，
 * 否则时长对账时累计值与原始记录对不上。
 */
data class DuplicateTrace(
    /** 重复出现的记录 id。 */
    val recordId: String,
    /** 两条记录归属的自然周键，形如 `2026-W49`。 */
    val weekKey: String,
    /** 最终保留记录的时长（毫秒）。 */
    val keptDurationMs: Long,
    /** 被丢弃记录的时长（毫秒）；与保留值相等时说明打平，按首现优先保留。 */
    val droppedDurationMs: Long,
)

/**
 * 落在调用方给定周区间之外的记录留痕载体。
 *
 * 为什么单列痕迹：区间之外的周不进累计输出，但记录本身不能被静默吞掉；
 * 上游可凭此判断是否需要扩区间或修正取数口径。
 */
data class OutOfRangeTrace(
    /** 区间之外记录的 id。 */
    val recordId: String,
    /** 该记录归属的自然周键。 */
    val weekKey: String,
    /** 该记录上报的时长（毫秒）。 */
    val durationMs: Long,
)

/**
 * 单个自然周的累计结果。
 *
 * 为什么周累计与「是否补零」绑在同一类型里：调用方渲染进度环时必须能区分
 * 「本周真的读过书」和「本周无记录按区间补 0」，二者不能共用一个裸数字。
 */
data class WeekSummary(
    /** 自然周键，ISO 口径，形如 `2026-W49`；跨年周以周一所在的 ISO 周归属年为准。 */
    val weekKey: String,
    /** 该周周一 00:00（本地墙钟）对应的纪元毫秒。 */
    val weekStartEpochMs: Long,
    /** 本周合法记录时长之和（毫秒）；补零周恒为 0。 */
    val totalDurationMs: Long,
    /** 计入本周累计的记录 id，按字典序排列以保证输出确定性。 */
    val sourceRecordIds: List<String>,
    /** true = 本周在调用方区间内无任何合法记录，按区间补 0；false = 由真实记录累计得到。 */
    val isBackfilled: Boolean,
)

/**
 * 周累计流程的封闭结果集合。
 *
 * 为什么用 sealed 而不是抛异常 / 返回 null：空数据、脏入参、区间倒置、重复记录各自是一条
 * 显式分支；调用侧 `when` 穷尽检查后才允许渲染，杜绝空白态与静默降级。
 */
sealed interface WeeklyAccumulation {

    /** 无记录态：调用方传入的记录列表为空，不产出任何周汇总。 */
    data object NoRecords : WeeklyAccumulation

    /** 入参非法态：时刻为负或时区偏移越界；整批中止，不做累计。 */
    data class InvalidInput(
        /** 非法原因一句话说明。 */
        val reason: String,
        /** 触发非法判定的记录 id；结构级入参缺失时为 null。 */
        val recordId: String?,
    ) : WeeklyAccumulation

    /** 区间非法态：周区间起止倒置；整批中止，不做累计。 */
    data class InvalidRange(
        /** 调用方给的区间起点（纪元毫秒，归一前原值）。 */
        val requestedStartEpochMs: Long,
        /** 调用方给的区间终点（纪元毫秒，归一前原值）。 */
        val requestedEndEpochMs: Long,
    ) : WeeklyAccumulation

    /**
     * 累计成功态：区间内每一周都有一行汇总，缺记录周显式补零；
     * 异常记录、重复记录、区间外记录分别留痕，不并入本周累计。
     */
    data class Accumulated(
        /** 按周起点升序排列的周汇总；区间内无记录的周以补零行出现。 */
        val weeks: List<WeekSummary>,
        /** 时长异常被剔除的记录留痕，保持入参出现顺序。 */
        val abnormalRecords: List<AbnormalTrace>,
        /** 同周重复记录的去重留痕，保持首现顺序。 */
        val duplicates: List<DuplicateTrace>,
        /** 落在周区间之外的记录留痕，保持入参出现顺序。 */
        val outOfRangeRecords: List<OutOfRangeTrace>,
    ) : WeeklyAccumulation
}

/**
 * 阅读周累计纯函数内核：按自然周（周一 00:00 — 周日 23:59:59，非滚动 7 天）把阅读时长
 * 归到周，产出周累计、跨年周标签与缺记录补零。
 *
 * 为什么是纯对象：不读系统时钟、不读默认时区、不持有可变状态；同一份输入两次调用结果完全一致，
 * 计时落库层与进度环层可在任意 JVM 环境复用。口径出处：规矩总纲 P-19
 * 「阅读计时按自然周（周一—周日）。`ReadRecord` 加 `week_start`；进度环取本周累计。」
 */
object WeeklyReadingAccumulator {

    /** 一日毫秒数；集中定义避免周推算处散落魔法数。 */
    const val DAY_MS: Long = 86_400_000L

    /** 一周毫秒数（自然周 7 天）。 */
    const val WEEK_MS: Long = 7 * DAY_MS

    /** 合法时区偏移下限：UTC-12:00，对应 -720 分钟。 */
    const val MIN_OFFSET_MINUTES: Int = -720

    /** 合法时区偏移上限：UTC+14:00，对应 +840 分钟。 */
    const val MAX_OFFSET_MINUTES: Int = 840

    /** 单条时长上限：24 小时，即 86_400_000 毫秒；超过即判时长异常。 */
    const val MAX_DURATION_MS: Long = DAY_MS

    /** 入参非法：记录时刻为负。 */
    const val REASON_NEGATIVE_TIME: String = "记录时刻为负"

    /** 入参非法：时区偏移分钟数越界。 */
    const val REASON_OFFSET_OUT_OF_RANGE: String = "时区偏移超出 [$MIN_OFFSET_MINUTES, $MAX_OFFSET_MINUTES]"

    /** 时长异常：时长小于等于 0。 */
    const val REASON_DURATION_NON_POSITIVE: String = "时长小于等于 0"

    /** 时长异常：时长超过 24 小时。 */
    const val REASON_DURATION_OVERFLOW: String = "时长超过 24 小时"

    /**
     * 由记录时刻与时区偏移推算该记录所属自然周的周键。
     *
     * 为什么对外公开：周键是落库层 `week_start` 字段与进度环取数共用的口径，
     * 落库写记录时需要先用同一套口径生成周键，避免两处各算各的。
     *
     * @param recordedAtEpochMs 记录时刻纪元毫秒
     * @param zoneOffsetMinutes 记录地相对 UTC 的偏移分钟数
     * @return ISO 周键，形如 `2026-W49`；跨年周以周一所在的 ISO 周归属年为准
     */
    fun weekKeyFor(recordedAtEpochMs: Long, zoneOffsetMinutes: Int): String {
        val mondayDayIndex = mondayDayIndex(recordedAtEpochMs, zoneOffsetMinutes)
        val mondayDate = LocalDate.ofEpochDay(mondayDayIndex)
        val fields = WeekFields.ISO
        val weekBasedYear = mondayDate.get(fields.weekBasedYear())
        val weekOfYear = mondayDate.get(fields.weekOfWeekBasedYear())
        return "%04d-W%02d".format(weekBasedYear, weekOfYear)
    }

    /**
     * 由记录时刻与时区偏移推算该记录所属自然周周一 00:00 的纪元毫秒。
     *
     * 为什么对外公开：落库层写 `week_start` 字段需要同一个周一锚点；
     * 与 [weekKeyFor] 共用同一套本地墙钟平移算法，保证周键与周起点成对一致。
     */
    fun weekStartFor(recordedAtEpochMs: Long, zoneOffsetMinutes: Int): Long {
        val mondayDayIndex = mondayDayIndex(recordedAtEpochMs, zoneOffsetMinutes)
        return mondayDayIndex * DAY_MS - zoneOffsetMinutes * 60_000L
    }

    /**
     * 把一批阅读记录归并到调用方给定的自然周区间，产出周累计结果。
     *
     * 为什么区间由调用方显式传入：内核不读系统时钟，「取最近几周」这类边界属于外层业务决策；
     * 区间内缺记录的周一律补 0 并标 [WeekSummary.isBackfilled]，不允许静默少行。
     *
     * @param records 阅读记录列表；空列表返回 [WeeklyAccumulation.NoRecords]
     * @param rangeStartEpochMs 区间起点（纪元毫秒），内部归一到所在自然周周一
     * @param rangeEndEpochMs 区间终点（纪元毫秒），内部归一到所在自然周周一；早于起点返回 [WeeklyAccumulation.InvalidRange]
     */
    fun accumulate(
        records: List<ReadRecord>,
        rangeStartEpochMs: Long,
        rangeEndEpochMs: Long,
    ): WeeklyAccumulation {
        val startMonday = normalizeToMonday(rangeStartEpochMs)
        val endMonday = normalizeToMonday(rangeEndEpochMs)
        if (startMonday > endMonday) {
            return WeeklyAccumulation.InvalidRange(rangeStartEpochMs, rangeEndEpochMs)
        }
        if (records.isEmpty()) {
            return WeeklyAccumulation.NoRecords
        }

        for (record in records) {
            if (record.recordedAtEpochMs < 0) {
                return WeeklyAccumulation.InvalidInput(REASON_NEGATIVE_TIME, record.id)
            }
            if (record.zoneOffsetMinutes < MIN_OFFSET_MINUTES ||
                record.zoneOffsetMinutes > MAX_OFFSET_MINUTES
            ) {
                return WeeklyAccumulation.InvalidInput(REASON_OFFSET_OUT_OF_RANGE, record.id)
            }
        }

        val abnormalRecords = mutableListOf<AbnormalTrace>()
        val validRecords = mutableListOf<ReadRecord>()
        for (record in records) {
            val reason = when {
                record.durationMs <= 0 -> REASON_DURATION_NON_POSITIVE
                record.durationMs > MAX_DURATION_MS -> REASON_DURATION_OVERFLOW
                else -> null
            }
            if (reason != null) {
                abnormalRecords += AbnormalTrace(
                    recordId = record.id,
                    recordedAtEpochMs = record.recordedAtEpochMs,
                    durationMs = record.durationMs,
                    reason = reason,
                )
            } else {
                validRecords += record
            }
        }

        val grouped = LinkedHashMap<String, MutableList<ReadRecord>>()
        val duplicates = mutableListOf<DuplicateTrace>()
        for (record in validRecords) {
            val weekKey = weekKeyFor(record.recordedAtEpochMs, record.zoneOffsetMinutes)
            val bucket = grouped.getOrPut(weekKey) { mutableListOf() }
            val existing = bucket.firstOrNull { it.id == record.id }
            if (existing == null) {
                bucket += record
            } else {
                // 去重策略显式化：保留时长较大者；打平时保留首现那条，后到的进留痕。
                val kept: ReadRecord
                val dropped: ReadRecord
                if (record.durationMs > existing.durationMs) {
                    kept = record
                    dropped = existing
                    bucket.remove(existing)
                    bucket += kept
                } else {
                    kept = existing
                    dropped = record
                }
                duplicates += DuplicateTrace(
                    recordId = record.id,
                    weekKey = weekKey,
                    keptDurationMs = kept.durationMs,
                    droppedDurationMs = dropped.durationMs,
                )
            }
        }

        val weeks = mutableListOf<WeekSummary>()
        var cursor = startMonday
        while (cursor <= endMonday) {
            val weekKey = weekKeyFor(cursor, 0)
            val bucket = grouped.remove(weekKey)
            if (bucket == null) {
                weeks += WeekSummary(
                    weekKey = weekKey,
                    weekStartEpochMs = cursor,
                    totalDurationMs = 0L,
                    sourceRecordIds = emptyList(),
                    isBackfilled = true,
                )
            } else {
                weeks += WeekSummary(
                    weekKey = weekKey,
                    weekStartEpochMs = weekStartFor(bucket.first().recordedAtEpochMs, bucket.first().zoneOffsetMinutes),
                    totalDurationMs = bucket.sumOf { it.durationMs },
                    sourceRecordIds = bucket.map { it.id }.sorted(),
                    isBackfilled = false,
                )
            }
            cursor += WEEK_MS
        }

        val outOfRangeRecords = grouped.values.flatten().map { record ->
            OutOfRangeTrace(
                recordId = record.id,
                weekKey = weekKeyFor(record.recordedAtEpochMs, record.zoneOffsetMinutes),
                durationMs = record.durationMs,
            )
        }

        return WeeklyAccumulation.Accumulated(
            weeks = weeks,
            abnormalRecords = abnormalRecords,
            duplicates = duplicates,
            outOfRangeRecords = outOfRangeRecords,
        )
    }

    /**
     * 把纪元毫秒平移到本地墙钟后，算出所在自然周周一的本地日期序号（自 1970-01-01 起的天数）。
     *
     * 为什么按天数推周一：直接在毫秒上做星期回退会被跨日边界的余数卡住；先归整日序再回退到
     * 周一，正负 epoch 都由 floorDiv / floorMod 兜住，不依赖 JVM 默认时区。
     */
    private fun mondayDayIndex(recordedAtEpochMs: Long, zoneOffsetMinutes: Int): Long {
        val localEpochMs = recordedAtEpochMs + zoneOffsetMinutes * 60_000L
        val localDayIndex = floorDiv(localEpochMs, DAY_MS)
        val weekday = floorMod(localDayIndex + 3, 7) // 1970-01-01 为周四，Monday=0 时周四序号为 3
        return localDayIndex - weekday
    }

    /**
     * 把任意纪元毫秒归一到其所在自然周周一 00:00（UTC 口径）。
     *
     * 为什么区间归一单独走 UTC：调用方给的周区间是一对周起点锚点，不带记录地偏移；
     * 归一保证区间错位传入（如落在周中某一天）也能对齐到整周。
     */
    private fun normalizeToMonday(epochMs: Long): Long {
        val dayIndex = floorDiv(epochMs, DAY_MS)
        val weekday = floorMod(dayIndex + 3, 7)
        return (dayIndex - weekday) * DAY_MS
    }
}
