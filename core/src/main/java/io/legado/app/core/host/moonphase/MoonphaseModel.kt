package io.legado.app.core.host.moonphase

/**
 * 月相纯数据模型：夜间阅读模式状态栏月相，按日期索引算月龄、盈亏与可见度。
 * 为什么这样做：归一状态与事件收口在本包，Host 只做纯函数迁移，不持有 UI / 平台类型；
 * 适用条件：三包互不 import，本包独立声明事件、角色标记与阶段枚举，不引用其他 host 包。
 */

/**
 * 日期索引规格（不可变快照，外部只读）。
 *
 * @property dayIndex 相对朔望月周期的日索引（≥0）；由事件携带，Host 不取系统时钟。
 */
data class MoonSpec(val dayIndex: Long)

/**
 * 月相状态快照。
 *
 * @property spec 当前日期索引规格。
 * @property ageDays 月龄（天），归一到 [0, 29]。
 * @property waxing 是否盈（ageDays < 15 为盈）。
 * @property visible 是否可见；新月不可见，满月及其他月相可见。
 */
data class MoonState(
    val spec: MoonSpec,
    val ageDays: Int,
    val waxing: Boolean,
    val visible: Boolean,
)

/** 事件封闭集合：日期侧发动作，迁移规则收口在 [MoonphaseHost]。 */
sealed interface MoonphaseEvent {
    /** 设日期索引；<0 被拒，同一索引重复下发幂等（判据①⑤）。 */
    data class SetDay(val dayIndex: Long) : MoonphaseEvent

    /** 复位到未设日空态。 */
    data object Reset : MoonphaseEvent
}

/** 本包内收口标记：常规接受 / 输入被拒 / 新月 / 满月 / 幂等无新状态。 */
enum class MoonphaseRole {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 非法输入被挡回（dayIndex < 0）。 */
    REJECTED,

    /** 新月（ageDays 0 或 29），不可见。 */
    NEW_MOON,

    /** 满月（ageDays 14 或 15），可见。 */
    FULL_MOON,

    /** 与当前日期索引相同，未下发新快照。 */
    IDEMPOTENT,
}

/** 宿主四态：Ready / Degraded（有 newMoon / fullMoon）/ Empty（未设日）/ Failed（携带 reason）。 */
enum class MoonphaseStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
