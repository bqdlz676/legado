package io.legado.app.core.host.readingstatschart

/**
 * 阅读时长统计图模型（包 A）。
 *
 * 解决什么：把读者的单日阅读分钟数按周 / 月 / 年三档归桶成图，输出不可变快照供视觉侧
 * 贴绢帛辉光样式的柱图。本件不读系统时钟，所有记录序号由外部事件携带，纯 JVM 纯数据，
 * 可离线单测。
 *
 * 口径（对齐派单判据）：
 * - 桶数由档位决定：WEEK 7 / MONTH 30 / YEAR 12，聚合后点数恒等于桶数，缺桶补 0（判据①）；
 * - minutes 为负按 0 计并记 invalid（判据②）；
 * - maxMinutes 取聚合后最大值，全 0 时置 1 防除零并记 guard（判据③）；
 * - 同 dayIndex 重复点先求和再入桶，记 merged（判据④）；
 * - 空数据进 Empty 态，但仍输出全 0 桶，图上不留空白（判据⑤）；
 * - 宿主四态：Ready / Degraded(有 invalid 或 padded) / Empty / Failed（判据⑥）。
 */

/** 统计范围档位：周 / 月 / 年。 */
enum class RangeKind {
    WEEK,
    MONTH,
    YEAR,
}

/**
 * 单日阅读记录。
 *
 * @property dayIndex 范围起点内的序号（周 0..6 / 月 0..29 / 年 0..365）。
 * @property minutes 当日阅读分钟数；负值由 Host 按 0 计并记 invalid。
 */
data class DayReading(
    val dayIndex: Int,
    val minutes: Int,
)

/**
 * 图表快照（不可变，外部只读）。
 *
 * @property range 当前档位。
 * @property points 聚合后的桶序列，长度恒等于 [bucketCount]，不足的桶补 0。
 * @property maxMinutes 聚合后最大值；全 0 时置 1 防止绘图侧除零。
 * @property bucketCount 桶数：WEEK 7 / MONTH 30 / YEAR 12。
 */
data class ChartState(
    val range: RangeKind,
    val points: List<DayReading>,
    val maxMinutes: Int,
    val bucketCount: Int,
) {

    companion object {
        /** 空快照：周档、空序列、防除零值 1、7 桶。 */
        val Empty: ChartState = ChartState(
            range = RangeKind.WEEK,
            points = emptyList(),
            maxMinutes = 1,
            bucketCount = 7,
        )
    }
}

/** 图表事件封闭集合：迁移规则收口在 [ReadingStatsChartHost]。 */
sealed interface ChartEvent {

    /** 新到一批单日记录；空表进 Empty 态并补全 0 桶。 */
    data class DataReady(val points: List<DayReading>) : ChartEvent

    /** 数据源缺失；落 Failed，保留既有桶序列不清空。 */
    data class DataMissing(val reason: String) : ChartEvent

    /** 切换统计档位；按既有日序记录重新归桶。 */
    data class SetRange(val range: RangeKind) : ChartEvent

    /** 回到初始空快照；累计统计不清零。 */
    data object Reset : ChartEvent
}

/** 宿主显式状态：Ready / Degraded(有 invalid 或 padded) / Empty / Failed。 */
enum class ChartStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}

/** 最近一次事件的处置标记，供观测打点与单测断言。 */
enum class ChartMark {
    PLAIN,
    INVALID,
    PADDED,
    GUARD,
    MERGED,
    REJECTED,
    FAILED,
}
