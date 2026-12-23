package io.legado.app.core.host.shortcutblank

/**
 * 快捷键空态模型。纯 JVM 纯数据，不持有平台类型；
 * 本包独立声明空态分类、状态快照与事件封闭集合，不引用其他 host 包。
 *
 * 两种空态：
 * - 无自定义按键：用户尚未绑定任何动作；
 * - 全部冲突：在册绑定全部落入冲突，需要解绑或恢复默认。
 */

/** 空态分类：非空态 / 无自定义 / 全部冲突。 */
enum class BlankKind {
    /** 非空态：既有自定义且未全部冲突。 */
    NONE,

    /** 无自定义按键。 */
    NO_CUSTOM,

    /** 全部绑定均冲突。 */
    ALL_CONFLICT,
}

/**
 * 空态判定结果的不可变快照（外部只读）。
 *
 * @property kind 空态分类。
 * @property copyKey 文案键；非空态时为空串。
 * @property suggestion 恢复默认 / 解冲突建议键；非空态时为空串。
 * @property customCount 当前在册自定义绑定数。
 * @property conflictedCount 其中落入冲突的绑定数。
 */
data class BlankState(
    val kind: BlankKind,
    val copyKey: String,
    val suggestion: String,
    val customCount: Int,
    val conflictedCount: Int,
)

/** 事件封闭集合：壳层把计数换算成事件，迁移规则收口在 [ShortcutblankHost]。 */
sealed interface BlankEvent {
    /** 评估：自定义绑定数与冲突数；nowMs 入参代替系统钟。 */
    data class Evaluate(val customCount: Int, val conflictedCount: Int, val nowMs: Long) : BlankEvent

    /** 复位到初始快照（累计统计不清零）。 */
    data object Reset : BlankEvent
}

/** 本包内收口标记：最近一条事件的处置结果。 */
enum class BlankMark {
    /** 常规接受并改态。 */
    PLAIN,

    /** 落入无自定义空态。 */
    EMPTY,

    /** 落入全部冲突空态。 */
    CONFLICT,

    /** 非法入参：负计数 / 负时刻。 */
    INVALID,
}

/**
 * 宿主显式状态。
 *
 * - [Ready] 非空态；
 * - [Degraded] 全部冲突；
 * - [Empty] 无自定义按键；
 * - [Failed] 状态不变量被破坏（非法入参）。
 */
enum class BlankStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
