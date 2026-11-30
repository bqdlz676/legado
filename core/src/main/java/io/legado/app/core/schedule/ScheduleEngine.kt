package io.legado.app.core.schedule

import io.legado.app.core.port.ClockPort
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * 「今天该读什么」纯函数解析器（归功能侧）。
 *
 * 输入：时间端口 [ClockPort]（不直调系统时钟）、接线层注入的时区 [ZoneId]、排班快照
 * [ScheduleContract.ScheduleState]；输出 [ScheduleContract.ScheduleOutcome]：今日任务、
 * 逾期欠账、跳过单元、忽略记录四个槽位。
 *
 * 〔时区 / 夏令时口径〕本地自然日由 `epoch 毫秒 + ZoneId` 换算；引擎只走自然日轴，
 * 不处理小时级时刻排班（具体钟点提醒归接线层）。夏令时跳变日（23h / 25h）仍按换算后的
 * 本地自然日判定，不存在「丢一天 / 多一天」的人工补偿口径。
 *
 * 〔迭代口径〕逾期扫描按日迭代 [startDate, min(endDate, today-1)]；跨度极长的计划
 * 逐日遍历成本归后续性能片优化，本契约先保规则语义正确。
 */
object ScheduleEngine {

    /**
     * 解析今日排班。任何非法 / 缺失输入都落明确槽位返回，不抛异常、不返 null 空白态。
     *
     * @param clock 时间端口；测试实现返回固定毫秒，生产实现接平台时钟。
     * @param zoneId 时区；由接线层注入，core 不读系统默认时区。
     * @param state 排班快照（单元表 + 完成记录）。
     */
    fun resolveToday(
        clock: ClockPort,
        zoneId: ZoneId,
        state: ScheduleContract.ScheduleState,
    ): ScheduleContract.ScheduleOutcome {
        val nowMillis = clock.nowMillis()
        val today = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate()

        val ignored = mutableListOf<ScheduleContract.IgnoredRecord>()
        val completedByUnit: MutableMap<String, Set<LocalDate>> = HashMap()

        // 记录先校验再归集：未知单元 / 日期早于起始日 / 时刻倒挂三类落忽略槽，不计完成覆盖。
        for (record in state.records) {
            val unit = state.units.firstOrNull { it.id == record.unitId }
            when {
                unit == null -> ignored += ScheduleContract.IgnoredRecord(
                    record.unitId, record.date, ScheduleContract.IgnoreReason.UNKNOWN_UNIT,
                )
                record.date.isBefore(unit.startDate) -> ignored += ScheduleContract.IgnoredRecord(
                    record.unitId, record.date, ScheduleContract.IgnoreReason.BEFORE_START,
                )
                record.completedAt > nowMillis -> ignored += ScheduleContract.IgnoredRecord(
                    record.unitId, record.date, ScheduleContract.IgnoreReason.REVERSED_TIME,
                )
                else -> completedByUnit[record.unitId] =
                    completedByUnit[record.unitId].orEmpty() + record.date
            }
        }

        val todayList = mutableListOf<ScheduleContract.TodayEntry>()
        val overdueList = mutableListOf<ScheduleContract.OverdueEntry>()
        val skipped = mutableListOf<ScheduleContract.SkippedUnit>()

        for (unit in state.units) {
            when {
                !ScheduleContract.Contract.isRangeValid(unit) -> skipped +=
                    ScheduleContract.SkippedUnit(unit.id, unit.title, ScheduleContract.SkipReason.INVALID_RANGE)

                !ScheduleContract.Contract.isValid(unit.rule) -> skipped +=
                    ScheduleContract.SkippedUnit(unit.id, unit.title, ScheduleContract.SkipReason.INVALID_RULE)

                else -> resolveUnit(unit, today, completedByUnit[unit.id].orEmpty(), todayList, overdueList)
            }
        }

        return ScheduleContract.ScheduleOutcome(
            todayDate = today,
            today = todayList,
            overdue = overdueList,
            skipped = skipped,
            ignoredRecords = ignored,
        )
    }

    /** 单单元解析：今日命中与否 + 有效期内早于今日的未完成匹配日归集为逾期。 */
    private fun resolveUnit(
        unit: ScheduleContract.ScheduleUnit,
        today: LocalDate,
        doneDates: Set<LocalDate>,
        todayList: MutableList<ScheduleContract.TodayEntry>,
        overdueList: MutableList<ScheduleContract.OverdueEntry>,
    ) {
        if (ScheduleContract.Contract.inRange(unit, today) &&
            ScheduleContract.Contract.ruleMatches(unit.rule, unit, today)
        ) {
            val status = if (today in doneDates) {
                ScheduleContract.TodayStatus.DONE
            } else {
                ScheduleContract.TodayStatus.PENDING
            }
            todayList += ScheduleContract.TodayEntry(unit.id, unit.title, today, status)
        }

        val missed = collectMissedDates(unit, today, doneDates)
        if (missed.isNotEmpty()) {
            overdueList += ScheduleContract.OverdueEntry(
                unitId = unit.id,
                title = unit.title,
                oldestMissedDate = missed.first(),
                missedCount = missed.size,
            )
        }
    }

    /**
     * 归集有效期内、早于今日的未完成匹配日，按日期升序返回。
     *
     * 上界口径：终止日存在且早于今日时扫到终止日；否则扫到今日前一天。结束日之后
     * 不再新增逾期；起始日晚于今日时区间为空，返回空列表（未来计划不记欠账）。
     */
    private fun collectMissedDates(
        unit: ScheduleContract.ScheduleUnit,
        today: LocalDate,
        doneDates: Set<LocalDate>,
    ): List<LocalDate> {
        val yesterday = today.minusDays(1)
        val upper = unit.endDate?.let { if (it.isBefore(yesterday)) it else yesterday } ?: yesterday
        if (upper.isBefore(unit.startDate)) return emptyList()

        val missed = mutableListOf<LocalDate>()
        var cursor = unit.startDate
        while (!cursor.isAfter(upper)) {
            if (ScheduleContract.Contract.ruleMatches(unit.rule, unit, cursor) && cursor !in doneDates) {
                missed += cursor
            }
            cursor = cursor.plusDays(1)
        }
        return missed
    }
}
