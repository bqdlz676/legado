package io.legado.app.core.host.overlaystack

/**
 * 浮层栈状态机模型。纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立声明自己的
 * 枚举与状态，不引用 sfxqueue / hapticplan 两包（siblingFree）。
 */

/** 浮层种类；[TOAST] 为非阻断提示，不入栈。 */
enum class OverlayKind {
    SHEET,
    DIALOG,
    TOAST,
    MENU,
}

/**
 * 一个浮层。
 *
 * @property id 浮层唯一标识；同 id 重复 Push 只置顶不新增。
 * @property kind 浮层种类。
 * @property dismissible 是否可由返回键 / 遮罩点按关闭。
 * @property scrim 是否带遮罩；遮罩点按只对带遮罩且可关闭的栈顶生效。
 */
data class Overlay(
    val id: String,
    val kind: OverlayKind,
    val dismissible: Boolean,
    val scrim: Boolean,
)

/**
 * 栈快照（不可变，外部只读）。下标 0 为栈底，末位为栈顶。
 */
data class StackState(
    val stack: List<Overlay>,
)

/** 事件封闭集合：上层发动作，迁移规则收口在 [OverlayStackHost]。 */
sealed interface StackEvent {
    /** 推入一个浮层；TOAST 直接旁路，不占栈位。 */
    data class Push(val overlay: Overlay) : StackEvent

    /** 程序式弹出栈顶；不经过可关闭性裁决。 */
    data object Pop : StackEvent

    /** 关闭指定层之上的所有可关闭层；遇不可关闭层停止。 */
    data class PopTo(val id: String) : StackEvent

    /** 返回键：只关栈顶且可关闭的浮层。 */
    data object BackPressed : StackEvent

    /** 遮罩点按：只对栈顶、带遮罩且可关闭的浮层生效。 */
    data class ScrimTap(val id: String) : StackEvent

    /** 清空全部浮层。 */
    data object DismissAll : StackEvent

    /** 数据源显式报错，携带原因，落 Failed。 */
    data class DataMissing(val reason: String) : StackEvent
}

/** 最近一次事件的处置标记。 */
enum class StackMark {
    /** 常规推入 / 弹出。 */
    PLAIN,

    /** 同 id 重复推入，仅置顶。 */
    REORDERED,

    /** TOAST 旁路，未入栈。 */
    BYPASSED,

    /** 达栈深上限被拒。 */
    REJECTED,

    /** 被按键 / 遮罩消费并关闭。 */
    CONSUMED,

    /** 被不可关闭层挡住，未消费。 */
    BLOCKED,

    /** 目标不存在 / 空态不动作。 */
    INVALID,
}

/** 宿主四态：Ready / Empty（栈空）/ Degraded（栈顶不可关闭，返回键退不出）/ Failed（携带 reason）。 */
enum class StackStage {
    Ready,
    Empty,
    Degraded,
    Failed,
}
