package io.legado.app.core.quote

import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset

/**
 * 摘录时刻相对化纯函数内核：把 [QuoteTimeInput] 折算成六档相对文案与分组键，
 * 非法输入落封闭 [QuoteTimeState] 分支。
 *
 * 为什么存在：状态模型只固定结构与阈值，本件承担「校验顺序 → 流逝秒数 → 档位归类 →
 * 文案拼装」的纯计算；不读系统时钟、不起线程、不写文件系统，纯 JVM 可被单测；
 * 接线层只消费 [QuoteTimeState.Formatted] 快照贴到卡片或清单层。
 *
 * 〔口径冻结〕
 * - 校验顺序固定：时区偏移越界 → 参考时刻非法 → 摘录时刻负值 → 未来超容差；首个失败即返回，
 *   保证同输入两次折算走同一分支、结果确定。
 * - 档位判定顺序固定：刚刚 → 分钟前 → 今天 → 昨天 → 同年 → 更早年份；档位与分组键同表。
 * - 时分两位补零（`HH:mm`），月 / 日不补零（`M月d日` / `yyyy年M月d日`）；文案不依赖
 *   字段枚举序或哈希遍历序，同一输入两次调用逐字一致。
 */
object QuoteTimeFormatter {

    /** 单秒毫秒数；集中一处，分支内不散落 1_000 魔法数。 */
    private const val MILLIS_PER_SECOND: Long = 1_000

    /** 一分钟秒数；分钟档文案换算用。 */
    private const val SECONDS_PER_MINUTE: Long = 60

    /**
     * 按输入折算相对文案与分组键；返回封闭状态族，永不抛异常、永不返回 `null`。
     *
     * @param input 摘录时刻 / 参考时刻 / 时区偏移；时刻口径见 [QuoteTimeInput]
     * @return [QuoteTimeState.Formatted] 成品，或 [QuoteTimeState.InvalidMoment] / [QuoteTimeState.Rejected] 封闭分支
     */
    fun format(input: QuoteTimeInput): QuoteTimeState {
        val offsetCheck = checkOffset(input.offsetMinutes)
        if (offsetCheck != null) return offsetCheck

        val referenceCheck = checkReference(input.referenceMillis)
        if (referenceCheck != null) return referenceCheck

        if (input.momentMillis < 0) {
            return QuoteTimeState.InvalidMoment(
                reasonCode = InvalidMomentReason.NEGATIVE_MOMENT,
                reason = "摘录时刻 ${input.momentMillis} 为负，时间口径非法",
                momentMillis = input.momentMillis,
            )
        }

        val deltaMillis = input.referenceMillis - input.momentMillis
        val futureOverTolerance = deltaMillis < -FUTURE_TOLERANCE_SECONDS * MILLIS_PER_SECOND
        if (futureOverTolerance) {
            val leadSeconds = -deltaMillis / MILLIS_PER_SECOND
            return QuoteTimeState.InvalidMoment(
                reasonCode = InvalidMomentReason.FUTURE_OVER_TOLERANCE,
                reason = "摘录时刻领先参考时刻 $leadSeconds 秒，超过未来容差 $FUTURE_TOLERANCE_SECONDS 秒",
                momentMillis = input.momentMillis,
            )
        }

        val elapsedSeconds = (deltaMillis / MILLIS_PER_SECOND).coerceAtLeast(0)
        val zone = ZoneOffset.ofTotalSeconds(input.offsetMinutes * 60)
        val momentTime = LocalDateTime.ofInstant(
            Instant.ofEpochMilli(input.momentMillis),
            zone,
        )
        val referenceTime = LocalDateTime.ofInstant(
            Instant.ofEpochMilli(input.referenceMillis),
            zone,
        )
        val tier = tierOf(elapsedSeconds, momentTime, referenceTime)
        val text = textOf(tier, elapsedSeconds, momentTime)
        return QuoteTimeState.Formatted(
            text = text,
            tier = tier,
            groupKey = tier.groupKey,
        )
    }

    /** 校验时区偏移是否在 [MIN_OFFSET_MINUTES]..[MAX_OFFSET_MINUTES] 内；越界返回拒绝分支。 */
    private fun checkOffset(offsetMinutes: Int): QuoteTimeState.Rejected? {
        if (offsetMinutes in MIN_OFFSET_MINUTES..MAX_OFFSET_MINUTES) return null
        return QuoteTimeState.Rejected(
            reasonCode = QuoteTimeRejectReason.OFFSET_OUT_OF_RANGE,
            reason = "时区偏移 $offsetMinutes 分钟越界（允许 $MIN_OFFSET_MINUTES..$MAX_OFFSET_MINUTES）",
        )
    }

    /** 校验参考时刻是否为正毫秒时间戳；零或负值返回拒绝分支。 */
    private fun checkReference(referenceMillis: Long): QuoteTimeState.Rejected? {
        if (referenceMillis > 0) return null
        return QuoteTimeState.Rejected(
            reasonCode = QuoteTimeRejectReason.REFERENCE_MOMENT_INVALID,
            reason = "参考时刻 $referenceMillis 非法（须为正毫秒时间戳）",
        )
    }

    /**
     * 按流逝秒数与本地日历归类档位；同一天 / 前一天 / 同年 / 更早年份依次判定。
     *
     * 日历比较基于输入偏移构造的本地日期，不读系统默认时区，保证跨偏移口径确定。
     */
    private fun tierOf(
        elapsedSeconds: Long,
        momentTime: LocalDateTime,
        referenceTime: LocalDateTime,
    ): TimeTier {
        if (elapsedSeconds < JUST_THRESHOLD_SECONDS) return TimeTier.JUST
        if (elapsedSeconds < MINUTE_LIMIT_SECONDS) return TimeTier.MINUTES_AGO
        val momentDate = momentTime.toLocalDate()
        val referenceDate = referenceTime.toLocalDate()
        return when {
            momentDate == referenceDate -> TimeTier.TODAY
            momentDate == referenceDate.minusDays(1) -> TimeTier.YESTERDAY
            momentTime.year == referenceTime.year -> TimeTier.SAME_YEAR
            else -> TimeTier.EARLIER_YEAR
        }
    }

    /** 按档位拼装最终文案；分钟数取整向下，时分两位补零，月 / 日不补零。 */
    private fun textOf(
        tier: TimeTier,
        elapsedSeconds: Long,
        momentTime: LocalDateTime,
    ): String = when (tier) {
        TimeTier.JUST -> "刚刚"
        TimeTier.MINUTES_AGO -> "${elapsedSeconds / SECONDS_PER_MINUTE} 分钟前"
        TimeTier.TODAY -> "今天 ${pad2(momentTime.hour)}:${pad2(momentTime.minute)}"
        TimeTier.YESTERDAY -> "昨天 ${pad2(momentTime.hour)}:${pad2(momentTime.minute)}"
        TimeTier.SAME_YEAR -> "${momentTime.monthValue}月${momentTime.dayOfMonth}日"
        TimeTier.EARLIER_YEAR -> "${momentTime.year}年${momentTime.monthValue}月${momentTime.dayOfMonth}日"
    }

    /** 两位补零：个位数前补 `0`，用于时分；月 / 日走 [LocalDateTime] 原始值不补零。 */
    private fun pad2(value: Int): String = if (value < 10) "0$value" else value.toString()
}
