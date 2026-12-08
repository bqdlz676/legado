package io.legado.app.core.host.remindpanel

/**
 * 阅读提醒条目装配模型（包 · remindpanel）。
 *
 * 解决什么：把「未读章节数 / 停读天数」收敛为一条纯数据提醒条目，
 * 携带优先级、文案键、建议动作与判定依据；面板只消费快照，不做规则判断。
 * 本件纯 JVM 纯数据，不读系统时钟，nowMs 仅由入参透传留痕，可离线单测。
 *
 * 判据对齐：
 * - unread 钳到 [0, MAX_UNREAD]，负入参归零并记 invalid（判据①）；
 * - idleDays 钳到 [0, MAX_IDLE]，负入参归零并记 invalid（判据②）；
 * - 优先级由未读数与停读天数联合裁决（判据③）；
 * - 文案键与优先级一一对应，动作由未读与优先级派生（判据④）；
 * - bookKey 为空视为非法条目，拒绝装配并记 rejected（判据⑤）；
 * - 宿主四态 Ready / Degraded / Empty / Failed（判据⑥）。
 */

/** 提醒优先级档：高 / 常规 / 低 / 久未读唤回。 */
enum class PanelPriority {
    /** 未读较多或停读已久，优先浮出。 */
    HIGH,

    /** 有少量未读或轻度停读。 */
    NORMAL,

    /** 痕迹很弱的兜底提醒。 */
    LOW,

    /** 长期停读，走唤回口径。 */
    IDLE,
}

/** 建议动作：继续读 / 翻开书 / 逛书架 / 无动作。 */
enum class PanelAction {
    /** 接着上次位置读。 */
    CONTINUE_READ,

    /** 打开书籍详情重新进入。 */
    OPEN_BOOK,

    /** 回书架挑书。 */
    BROWSE_SHELF,

    /** 无建议动作。 */
    NONE,
}

/**
 * 提醒条目快照（不可变，外部只读）。
 *
 * @property bookKey 书籍键；空串表示空条目。
 * @property copyKey 文案键，由优先级派生。
 * @property priority 裁决后的优先级档。
 * @property unread 已钳制的未读章节数。
 * @property idleDays 已钳制的停读天数。
 * @property action 建议动作。
 * @property reason 判定依据文案，供单测断言与面板副标。
 */
data class PanelEntry(
    val bookKey: String,
    val copyKey: String,
    val priority: PanelPriority,
    val unread: Int,
    val idleDays: Int,
    val action: PanelAction,
    val reason: String,
) {

    companion object {
        /** 未读章节数上限，超出按上限展示。 */
        const val MAX_UNREAD: Int = 999

        /** 停读天数上限，超出按上限计。 */
        const val MAX_IDLE: Int = 365

        /** 闲置达此天数判 IDLE。 */
        const val IDLE_DAYS_IDLE: Int = 14

        /** 未读达此数判 HIGH。 */
        const val HIGH_UNREAD: Int = 5

        /** 闲置达此天数判 HIGH。 */
        const val IDLE_DAYS_HIGH: Int = 7

        /** 闲置达此天数判 NORMAL。 */
        const val IDLE_DAYS_NORMAL: Int = 3

        /** 空条目：无书、低优先、无动作。 */
        val Empty: PanelEntry = PanelEntry(
            bookKey = "",
            copyKey = "",
            priority = PanelPriority.LOW,
            unread = 0,
            idleDays = 0,
            action = PanelAction.NONE,
            reason = "",
        )
    }
}

/** 提醒条目事件封闭集合：迁移规则收口在 [RemindpanelHost]。 */
sealed interface RemindpanelEvent {

    /** 装配一条提醒；nowMs 仅留痕，不参与取钟。 */
    data class Assemble(
        val bookKey: String,
        val unread: Int,
        val idleDays: Int,
        val nowMs: Long,
    ) : RemindpanelEvent

    /** 撤回指定书籍条目；其余状态保持。 */
    data class Retire(val bookKey: String) : RemindpanelEvent

    /** 全量复位：回到空条目；累计统计不清零。 */
    data object Reset : RemindpanelEvent
}

/** 最近一次事件的处置标记，供观测打点与单测断言。 */
enum class PanelMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 收到非法数值被钳制。 */
    INVALID,

    /** 数值超上限被钳到上限。 */
    CAPPED,

    /** 条目被撤回。 */
    RETIRED,

    /** 事件被拒（空 bookKey 等）。 */
    REJECTED,
}

/**
 * 宿主显式状态。
 * [Ready] 正常；[Degraded] 出现过 invalid / capped；[Empty] 尚未装配；[Failed] 保留供后续扩展。
 */
enum class RemindpanelStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
