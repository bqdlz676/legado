package io.legado.app.core.host.remindblank

/**
 * 阅读提醒空态模型（包 · remindblank）。
 *
 * 解决什么：把「无提醒 / 全部已读 / 通知权限缺失」三种情形收敛为一条空态快照，
 * 给出文案键、建议动作与副标参数；面板只消费快照，不做情形判断。
 * 本件纯 JVM 纯数据，不读系统时钟，nowMs 仅由入参透传留痕。
 *
 * 判据对齐：
 * - 未读数钳到 [0, MAX_UNREAD]，负入参归零记 invalid（判据①）；
 * - 文案键与空态情形一一对应（判据②）；
 * - 建议动作由情形派生：权限缺失去设置、已读去推荐、无提醒逛书架（判据③）；
 * - 情形裁决优先级：权限缺失 > 全部已读 > 无提醒 > 无空态（判据④）；
 * - 已读标记与未读数矛盾时作废已读标记，记 invalid（判据⑤）；
 * - 宿主四态 Ready / Degraded / Empty / Failed（判据⑥）。
 */

/** 空态情形。 */
enum class BlankKind {
    /** 无空态，正常内容。 */
    NONE,

    /** 暂时没有可发的提醒。 */
    NO_REMINDER,

    /** 书架全部已读。 */
    ALL_READ,

    /** 通知权限缺失。 */
    PERMISSION_MISSING,
}

/** 空态建议动作。 */
enum class BlankAction {
    /** 前往系统通知设置开启权限。 */
    OPEN_SETTINGS,

    /** 推荐下一本读。 */
    RECOMMEND_BOOK,

    /** 回书架浏览。 */
    BROWSE_SHELF,

    /** 无建议动作。 */
    NONE,
}

/**
 * 空态快照（不可变，外部只读）。
 *
 * @property kind 裁决后的空态情形。
 * @property copyKey 文案键，由情形派生。
 * @property action 建议动作。
 * @property unread 已钳制的未读章节数。
 * @property detail 副标参数文案，供单测断言。
 * @property configured 是否已完成过一次判定。
 */
data class BlankState(
    val kind: BlankKind,
    val copyKey: String,
    val action: BlankAction,
    val unread: Int,
    val detail: String,
    val configured: Boolean,
) {

    companion object {
        /** 未读数上限，超出按上限展示。 */
        const val MAX_UNREAD: Int = 999

        /** 空快照：无空态、无动作。 */
        val Empty: BlankState = BlankState(
            kind = BlankKind.NONE,
            copyKey = "",
            action = BlankAction.NONE,
            unread = 0,
            detail = "",
            configured = false,
        )
    }
}

/** 空态判定事件封闭集合：迁移规则收口在 [RemindblankHost]。 */
sealed interface RemindblankEvent {

    /**
     * 判定空态。
     *
     * @param noReminder 是否无可发提醒。
     * @param allRead 是否全部已读。
     * @param permGranted 通知权限是否已授予。
     * @param unread 当前未读章节数。
     * @param nowMs 当前时刻入参，仅留痕。
     */
    data class Assess(
        val noReminder: Boolean,
        val allRead: Boolean,
        val permGranted: Boolean,
        val unread: Int,
        val nowMs: Long,
    ) : RemindblankEvent

    /** 全量复位：回到空快照；累计统计不清零。 */
    data object Reset : RemindblankEvent
}

/** 最近一次事件的处置标记，供观测打点与单测断言。 */
enum class BlankMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 收到矛盾 / 非法入参。 */
    INVALID,

    /** 命中权限缺失支路。 */
    PERMISSION,

    /** 无空态。 */
    EMPTY,

    /** 事件被拒（保留口径对齐）。 */
    REJECTED,
}

/**
 * 宿主显式状态。
 * [Ready] 正常；[Degraded] 出现过 invalid 或权限缺失；[Empty] 无空态；[Failed] 保留供后续扩展。
 */
enum class RemindblankStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
