package io.legado.app.core.host.notifybadge

/**
 * 通知角标状态机模型（包 C · notifybadge）。
 *
 * 解决什么：书架 / 入口的红点、计数角标、更新提示统一收口为纯数据状态；
 * 角标可见性与内容更新解耦——隐藏期间内容仍照常缓存，恢复可见时无需重算。
 * 本件纯 JVM 纯数据，不读系统时钟，可离线单测。
 *
 * 判据对齐：
 * - count 钳到 [0, cap]（cap 默认 99），超 cap 显示「99+」并计 capped（判据①）；
 * - count=0 且 kind=COUNT 时自动回落 NONE，计 autoNone（判据②）；
 * - kind 未知值回落 NONE，计 invalid（判据③）；
 * - [NotifyBadgeEvent.Clear] 清 count 与 kind，visible 保持（判据④）；
 * - visible=false 时所有 SetXxx 仍更新状态但不显示，不计拒绝（判据⑤）；
 * - 宿主四态 Ready / Degraded(有 capped/autoNone/invalid) / Empty(未设置) / Failed（判据⑥）。
 */

/** 角标形态：无 / 红点 / 计数 / 更新提示。 */
enum class BadgeKind {
    /** 不显示角标。 */
    NONE,

    /** 圆点提示。 */
    DOT,

    /** 数字计数角标。 */
    COUNT,

    /** 有更新提示。 */
    NEW,
}

/**
 * 角标快照（不可变，外部只读）。
 *
 * @property kind 当前角标形态。
 * @property count 当前计数（已钳到 [0, cap]）。
 * @property cap 计数上限；超过后文案按「cap+」展示。
 * @property visible 当前是否对外可见；隐藏期间内容仍照常更新（判据⑤）。
 */
data class BadgeState(
    val kind: BadgeKind,
    val count: Int,
    val cap: Int,
    val visible: Boolean,
) {

    /** 展示文案：COUNT 超上限出「cap+」（默认 cap=99 即「99+」）；其余形态取对应字形。 */
    val label: String
        get() = when (kind) {
            BadgeKind.NONE -> ""
            BadgeKind.DOT -> "•"
            BadgeKind.NEW -> "NEW"
            BadgeKind.COUNT -> if (count >= cap) "$cap+" else count.toString()
        }

    companion object {
        /** 默认计数上限：对齐常见角标 99+ 口径。 */
        const val DEFAULT_CAP: Int = 99

        /** 空快照：无角标、零计数、不可见。 */
        val Empty: BadgeState = BadgeState(
            kind = BadgeKind.NONE,
            count = 0,
            cap = DEFAULT_CAP,
            visible = false,
        )
    }
}

/** 通知角标事件封闭集合：迁移规则收口在 [NotifyBadgeHost]。 */
sealed interface NotifyBadgeEvent {

    /** 设置计数；越界双向钳制，超 cap 计 capped（判据①）。 */
    data class SetCount(val n: Int) : NotifyBadgeEvent

    /** 设置角标形态；null 视为未知值，回落 NONE 计 invalid（判据③）。 */
    data class SetKind(val kind: BadgeKind?) : NotifyBadgeEvent

    /** 清计数与形态；visible 保持不变（判据④）。 */
    data object Clear : NotifyBadgeEvent

    /** 切换可见性；隐藏不拒绝内容更新（判据⑤）。 */
    data class SetVisible(val on: Boolean) : NotifyBadgeEvent

    /** 全量复位：回到空快照；统计累计值不清零。 */
    data object Reset : NotifyBadgeEvent
}

/** 最近一次事件的处置标记，供观测打点与单测断言。 */
enum class NotifyBadgeMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 计数超上限被钳到 cap。 */
    CAPPED,

    /** 计数归零时 COUNT 自动回落 NONE。 */
    AUTO_NONE,

    /** 收到未知 / 非法形态。 */
    INVALID,

    /** 事件被拒（本包当前无拒绝支路，保留口径对齐）。 */
    REJECTED,
}

/**
 * 宿主显式状态。
 * [Ready] 正常；[Degraded] 出现过 capped / autoNone / invalid；[Empty] 尚未设置；[Failed] 保留供后续扩展。
 */
enum class NotifyBadgeStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
