package io.legado.app.core.host.remindsched

/**
 * 阅读提醒下次触发时刻模型（包 · remindsched）。
 *
 * 解决什么：按每日固定时刻与免打扰区间，纯整数推算下一次合法触发的毫秒时刻；
 * 不挂系统时钟，nowMs 一律由入参传入，便于离线单测边界与跨夜区间。
 * 本件纯 JVM 纯数据，时间换算只用整数除法与取余。
 *
 * 判据对齐：
 * - 时刻分量越界（时 0–23 / 分 0–59）回落默认 09:00 并记 invalid（判据①）；
 * - 固定时刻已过当日则滚到次日，记 rolled（判据②）；
 * - 落入免打扰区间则顺延到区间结束时刻，记 pushedDnd（判据③）；
 * - 跨夜免打扰区间（起点晚于终点）按隔夜口径包裹判定（判据④）；
 * - 推算结果严格大于 nowMs，daysAhead 为相隔整日数（判据⑤）；
 * - 宿主四态 Ready / Degraded / Empty / Failed（判据⑥）。
 */

/** 调度处置标记，供观测打点与单测断言。 */
enum class SchedMark {
    /** 当日时刻未过，当日触发。 */
    PLAIN,

    /** 收到越界时刻分量，已回落默认。 */
    INVALID,

    /** 当日时刻已过，滚到次日。 */
    ROLLED_DAY,

    /** 落入免打扰区间，顺延到区间结束。 */
    PUSHED_DND,

    /** 事件被拒（保留口径对齐）。 */
    REJECTED,
}

/**
 * 调度结果快照（不可变，外部只读）。
 *
 * @property nextMs 下一次合法触发毫秒时刻（epoch 毫秒口径，纯整数）。
 * @property targetHour 裁决后的触发时。
 * @property targetMinute 裁决后的触发分。
 * @property daysAhead 与 nowMs 相隔的整日数（0 当日 / 1 次日）。
 * @property inDnd 未顺延前的固定时刻是否落在免打扰区间。
 * @property configured 是否已完成过一次调度。
 */
data class SchedState(
    val nextMs: Long,
    val targetHour: Int,
    val targetMinute: Int,
    val daysAhead: Int,
    val inDnd: Boolean,
    val configured: Boolean,
) {

    companion object {
        /** 一日毫秒数（整数口径）。 */
        const val DAY_MS: Long = 86_400_000L

        /** 一时毫秒数。 */
        const val HOUR_MS: Long = 3_600_000L

        /** 一分毫秒数。 */
        const val MIN_MS: Long = 60_000L

        /** 非法时刻回落默认时。 */
        const val DEFAULT_HOUR: Int = 9

        /** 非法时刻回落默认分。 */
        const val DEFAULT_MINUTE: Int = 0

        /** 空快照：零时刻、未配置。 */
        val Empty: SchedState = SchedState(
            nextMs = 0L,
            targetHour = DEFAULT_HOUR,
            targetMinute = DEFAULT_MINUTE,
            daysAhead = 0,
            inDnd = false,
            configured = false,
        )
    }
}

/** 调度事件封闭集合：迁移规则收口在 [RemindschedHost]。 */
sealed interface RemindschedEvent {

    /**
     * 推算下一次触发。
     *
     * @param nowMs 当前时刻（epoch 毫秒，入参）。
     * @param hour 每日固定触发时。
     * @param minute 每日固定触发分。
     * @param dndStartHour 免打扰起点时。
     * @param dndStartMin 免打扰起点分。
     * @param dndEndHour 免打扰终点时。
     * @param dndEndMin 免打扰终点分。
     */
    data class Schedule(
        val nowMs: Long,
        val hour: Int,
        val minute: Int,
        val dndStartHour: Int,
        val dndStartMin: Int,
        val dndEndHour: Int,
        val dndEndMin: Int,
    ) : RemindschedEvent

    /** 全量复位：回到空快照；累计统计不清零。 */
    data object Reset : RemindschedEvent
}

/**
 * 宿主显式状态。
 * [Ready] 正常；[Degraded] 出现过 invalid；[Empty] 尚未调度；[Failed] 保留供后续扩展。
 */
enum class RemindschedStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
