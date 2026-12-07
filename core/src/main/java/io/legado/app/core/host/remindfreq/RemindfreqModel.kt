package io.legado.app.core.host.remindfreq

/**
 * 阅读频率建议模型（包 · remindfreq）。
 *
 * 解决什么：按最近 7 天打开时刻序列，裁决建议提醒频率档（每日 / 每三日 / 每周），
 * 并给出活跃天数、打开次数与平均间隔作为依据；纯整数分桶，不读系统时钟。
 * 本件纯 JVM 纯数据，nowMs 一律由入参传入，可离线单测。
 *
 * 判据对齐：
 * - 晚于 nowMs 的时刻判为未来值剔除，记 invalid（判据①）；
 * - 早于 0 的时刻判为非法剔除，记 invalid（判据②）；
 * - 按日分桶统计活跃天数，同日内多次打开只计一个活跃日（判据③）；
 * - 频率档：活跃 ≥5 每日、2–4 每三日、1 每周、0 未知（判据④）；
 * - 平均间隔按首尾日跨度除以（活跃日 -1）向下取整（判据⑤）；
 * - 宿主四态 Ready / Degraded / Empty / Failed（判据⑥）。
 */

/** 建议频率档。 */
enum class FreqBand {
    /** 每日提醒。 */
    DAILY,

    /** 每三日提醒。 */
    EVERY_THIRD_DAY,

    /** 每周提醒。 */
    WEEKLY,

    /** 无样本，档位未知。 */
    UNKNOWN,
}

/**
 * 频率建议快照（不可变，外部只读）。
 *
 * @property band 裁决后的频率档。
 * @property activeDays 最近 7 天活跃日数。
 * @property openCount 被保留的打开时刻条数。
 * @property gapDays 活跃日之间的平均间隔（向下取整）。
 * @property basis 判定依据文案，供面板副标与单测断言。
 * @property configured 是否已完成过一次评估。
 */
data class FreqState(
    val band: FreqBand,
    val activeDays: Int,
    val openCount: Int,
    val gapDays: Int,
    val basis: String,
    val configured: Boolean,
) {

    companion object {
        /** 回看窗口天数。 */
        const val WINDOW_DAYS: Int = 7

        /** 一日毫秒数（整数口径）。 */
        const val DAY_MS: Long = 86_400_000L

        /** 空快照：未知档、全零。 */
        val Empty: FreqState = FreqState(
            band = FreqBand.UNKNOWN,
            activeDays = 0,
            openCount = 0,
            gapDays = 0,
            basis = "",
            configured = false,
        )
    }
}

/** 频率评估事件封闭集合：迁移规则收口在 [RemindfreqHost]。 */
sealed interface RemindfreqEvent {

    /** 评估最近 7 天打开时刻序列；nowMs 为当前时刻入参。 */
    data class Evaluate(val nowMs: Long, val opens: List<Long>) : RemindfreqEvent

    /** 全量复位：回到空快照；累计统计不清零。 */
    data object Reset : RemindfreqEvent
}

/** 最近一次事件的处置标记，供观测打点与单测断言。 */
enum class FreqMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 收到非法 / 未来时刻。 */
    INVALID,

    /** 无有效样本。 */
    EMPTY,

    /** 事件被拒（保留口径对齐）。 */
    REJECTED,
}

/**
 * 宿主显式状态。
 * [Ready] 正常；[Degraded] 出现过 invalid；[Empty] 无样本；[Failed] 保留供后续扩展。
 */
enum class RemindfreqStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
