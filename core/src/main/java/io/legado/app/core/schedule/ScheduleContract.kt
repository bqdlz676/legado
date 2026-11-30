package io.legado.app.core.schedule

import io.legado.app.core.port.ClockPort
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/**
 * D20 阅读排班引擎契约（功能侧冻结项，纯 JVM 内核）。
 *
 * 边界口径同 [io.legado.app.core.host.ReadingHost]：本契约只声明排班快照 [ScheduleState]、
 * 封闭动作集合 [ScheduleAction]、周期规则 [ScheduleRule] 与今日 / 逾期解析口径
 * [ScheduleEngine]；排班卡片样式、提醒手感、日历视图归视觉侧，core 不持有任何外观类型，
 * 零 `android.*` / `androidx.*` / `io.legado.app.ui.*` import（纯度闸
 * `data_scripts/check-core-purity.py` 机械判红）。
 *
 * 〔时间源口径〕当前时刻只从 [ClockPort] 取（`nowMillis()`），core 不直调
 * `System.currentTimeMillis()`；本地自然日由接线层注入的 [ZoneId] 换算，core 不读
 * `ZoneId.systemDefault()`。测试实现走固定时钟 + 固定时区，可逐例钉住日期口径。
 *
 * 〔缺口背景〕仓内既有 `app/src/main/java/io/legado/app/utils/CronSchedule.kt` 是 cron
 * 表达式触发解析（分钟 / 小时粒度），不是阅读计划排班；本契约承接「一次阅读计划 / 一个
 * 时段」的按天 / 按周 / 按间隔天数排期与今日 / 逾期判定，两套规则不互相调用。
 *
 * 〔无数据口径·冻结〕排班表为空、规则非法、记录缺失或时间倒挂，全部落到明确的空列表 /
 * 跳过 / 忽略槽位返回，不许抛异常、不许留空白态（口径同
 * `core/src/main/java/io/legado/app/core/campaign/EraTimelineContract.kt:17-19`）。
 */
interface ScheduleContract {

    /**
     * 周几（ISO-8601 口径：周一 = 1 … 周日 = 7）。
     *
     * 为什么用 ISO 编号而不是 0..6：与 `LocalDate.dayOfWeek.value` 一一对应，
     * 周日不单独归 0，避免周首 / 周日两套换算在接线层分叉。
     */
    enum class Weekday(val isoValue: Int) {
        MONDAY(1), TUESDAY(2), WEDNESDAY(3), THURSDAY(4), FRIDAY(5), SATURDAY(6), SUNDAY(7);

        companion object {
            /** 按 ISO 值反查；越界值回 null（非法输入不抛，交上层标记）。 */
            fun fromIso(value: Int): Weekday? = entries.firstOrNull { it.isoValue == value }
        }
    }

    /**
     * 周期规则封闭集合：阅读计划只支持三种排期轴，其余粒度（小时 / 月份 / cron 表达式）
     * 不归本契约。
     */
    sealed interface ScheduleRule {

        /** 每日一次：起始日之后每个自然日都排。为什么不再挂周几集合：每日计划是基础口径，不引入星期轴。 */
        data object Daily : ScheduleRule

        /**
         * 按周：命中 [weekdays] 集合里的周几才排。
         *
         * 为什么集合非空才算合法：空集合永远不命中，等于静默空计划；非法规则由解析侧
         * 跳过并标记 [SkipReason.INVALID_RULE]，不抛异常。
         */
        data class Weekly(val weekdays: Set<Weekday>) : ScheduleRule

        /**
         * 按间隔天数：自起始日起每 [days] 天排一次（含首日）。
         *
         * [days] 必须 ≥ 1；0 / 负数没有数学定义，判非法规则，解析侧跳过并标记。
         * 为什么含首日：计划建立当天即排首期，符合阅读计划直觉；首日之后按天数整除推进。
         */
        data class Interval(val days: Int) : ScheduleRule
    }

    /**
     * 排班单元：一次阅读计划 / 一个时段。
     *
     * @param id 单元稳定标识；完成记录按此 id 关联，接线层不得用标题当关联键（标题可改）。
     * @param title 计划标题（展示文案归视觉侧，core 只透传）。
     * @param startDate 起始自然日（含）；早于它不排任务、也不计逾期。
     * @param endDate 终止自然日（含）；null = 无终止，长期有效。
     * @param rule 周期规则；合法性由 [Contract.isValid] 判定。
     */
    data class ScheduleUnit(
        val id: String,
        val title: String,
        val startDate: LocalDate,
        val endDate: LocalDate?,
        val rule: ScheduleRule,
    )

    /**
     * 完成记录：某单元在某自然日的完成回执。
     *
     * @param completedAt 完成时刻 epoch 毫秒；用于倒挂判定（晚于解析时刻视为无效记录）。
     *   为什么保留时刻而不只记日期：回填 / 改库可能出现「完成日期在将来」的倒挂数据，
     *   单凭日期识别不出来，必须带时刻回查。
     */
    data class CompletionRecord(
        val unitId: String,
        val date: LocalDate,
        val completedAt: Long,
    )

    /** 今日任务状态：已完成 / 待办。记录缺失按待办处理，不单独立「无记录」态。 */
    enum class TodayStatus { DONE, PENDING }

    /** 今日一条排班任务。 */
    data class TodayEntry(
        val unitId: String,
        val title: String,
        val date: LocalDate,
        val status: TodayStatus,
    )

    /** 逾期一条欠账：某单元在今日之前有未完成的匹配日。 */
    data class OverdueEntry(
        val unitId: String,
        val title: String,
        val oldestMissedDate: LocalDate,
        val missedCount: Int,
    )

    /** 被跳过的单元原因：规则非法 / 区间倒置。 */
    enum class SkipReason { INVALID_RULE, INVALID_RANGE }

    /** 被跳过的单元：不出现在今日 / 逾期结果里，但必须留痕，不许静默吞掉。 */
    data class SkippedUnit(val unitId: String, val title: String, val reason: SkipReason)

    /** 被忽略的完成记录原因：指向不存在单元 / 时刻倒挂 / 记录日期早于起始日。 */
    enum class IgnoreReason { UNKNOWN_UNIT, REVERSED_TIME, BEFORE_START }

    /** 被忽略的记录：留痕在 [ScheduleOutcome.ignoredRecords]，不参与完成覆盖判定。 */
    data class IgnoredRecord(val unitId: String, val date: LocalDate, val reason: IgnoreReason)

    /**
     * 解析结果：今日任务 / 逾期欠账 / 跳过单元 / 忽略记录。
     *
     * 任一槽位缺数据都落空列表，不返 null、不留空白态；[todayDate] 恒为解析当下的本地
     * 自然日（由 [ClockPort] + [ZoneId] 换算），空表也返回该日期，供视觉侧挂「今日」头。
     */
    data class ScheduleOutcome(
        val todayDate: LocalDate,
        val today: List<TodayEntry>,
        val overdue: List<OverdueEntry>,
        val skipped: List<SkippedUnit>,
        val ignoredRecords: List<IgnoredRecord>,
    )

    /**
     * 排班状态快照（不可变）：排班单元表 + 完成记录集合。
     *
     * 口径对齐 `core/src/main/java/io/legado/app/core/shelf/ShelfState.kt:78`：
     * 视觉侧只读本快照呈现，不得就地改状态；一切迁移只走 [ScheduleReducer] 纯函数。
     */
    data class ScheduleState(
        val units: List<ScheduleUnit>,
        val records: List<CompletionRecord>,
    ) {
        companion object {
            /** 空表首帧：无单元、无记录；解析侧仍给出今日日期与空任务 / 欠账列表，不空白。 */
            fun empty(): ScheduleState = ScheduleState(emptyList(), emptyList())
        }
    }

    /** 用户输入被视觉侧 / 接入层翻译出的动作；迁移器只认这一封闭集合。 */
    sealed interface ScheduleAction {
        /** 新增单元；同 id 已存在时按 upsert 替换（见 [ScheduleReducer]）。 */
        data class AddUnit(val unit: ScheduleUnit) : ScheduleAction

        /** 更新单元；id 找不到时动作被忽略（幂等），不抛。 */
        data class UpdateUnit(val unit: ScheduleUnit) : ScheduleAction

        /** 删除单元；该单元的完成记录连带清除（记录依附单元存在，不留孤儿记录）。 */
        data class RemoveUnit(val id: String) : ScheduleAction

        /** 标记某单元某日完成；同单元同日重复完成覆盖旧记录，不堆叠重复回执。 */
        data class MarkDone(val unitId: String, val date: LocalDate, val completedAt: Long) : ScheduleAction

        /** 撤销某日完成；该日记录不存在时原样返回（幂等）。 */
        data class MarkUndone(val unitId: String, val date: LocalDate) : ScheduleAction

        /** 外部数据回流：整体替换单元表与记录集合。 */
        data class Refresh(val units: List<ScheduleUnit>, val records: List<CompletionRecord>) : ScheduleAction
    }

    /** 迁移 / 解析规则口径（纯函数，规则常量单一来源，供单测逐例核对）。 */
    object Contract {

        /**
         * 规则合法性判定。
         *
         * 为什么把合法性收口成一条纯函数：reducer 收录与引擎跳过两侧都要同一份口径，
         * 各写一份会出现「收录时合法、解析时又判非法」的漂移。
         */
        fun isValid(rule: ScheduleRule): Boolean = when (rule) {
            is ScheduleRule.Daily -> true
            is ScheduleRule.Weekly -> rule.weekdays.isNotEmpty()
            is ScheduleRule.Interval -> rule.days >= 1
        }

        /** 单元区间合法：终止日为 null，或不早于起始日。倒置区间无排期语义，判跳过。 */
        fun isRangeValid(unit: ScheduleUnit): Boolean =
            unit.endDate == null || !unit.endDate.isBefore(unit.startDate)

        /**
         * 某自然日是否落在单元有效期内（闭区间，含首尾）。
         *
         * 为什么闭区间：起始日当天即排首期；终止日当天仍算最后一期，结束日之后不再
         * 新增任务与欠账。
         */
        fun inRange(unit: ScheduleUnit, date: LocalDate): Boolean =
            !date.isBefore(unit.startDate) && (unit.endDate == null || !date.isAfter(unit.endDate))

        /**
         * 规则在 [date] 是否命中（不判区间，区间由 [inRange] 收口，两轴分开便于单测逐例钉）。
         *
         * - [ScheduleRule.Daily]：恒命中；
         * - [ScheduleRule.Weekly]：按 ISO 周几匹配；
         * - [ScheduleRule.Interval]：自起始日起经过天数能被间隔整除（首日余数 0 命中）。
         */
        fun ruleMatches(rule: ScheduleRule, unit: ScheduleUnit, date: LocalDate): Boolean = when (rule) {
            is ScheduleRule.Daily -> true
            is ScheduleRule.Weekly -> Weekday.fromIso(date.dayOfWeek.value) in rule.weekdays
            is ScheduleRule.Interval -> {
                val elapsed = ChronoUnit.DAYS.between(unit.startDate, date)
                // ChronoUnit.DAYS.between 返回 Long；rule.days 是 Int，取余后仍是 Long，
                // 右操作数必须写 0L —— Kotlin 不允许 Long == Int（CI run 46443591525 的 ScheduleContract.kt:224 编译错）。
                elapsed >= 0 && elapsed % rule.days == 0L
            }
        }
    }
}
