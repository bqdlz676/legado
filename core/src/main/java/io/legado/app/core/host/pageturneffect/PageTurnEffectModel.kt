package io.legado.app.core.host.pageturneffect

/**
 * 翻页效果状态机模型。纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立声明自己的
 * 事件、标记与状态枚举，不引用同批另外两包（notepanel / bookshelfedit）。
 *
 * 主线：视觉侧把手势翻译成 [PageTurnEvent]，迁移规则收口在
 * [io.legado.app.core.host.pageturneffect.PageTurnEffectHost]，外部只消费不可变 [TurnState]。
 */

/**
 * 翻页手势效果种类。
 *
 * [CURL] 仿真卷曲仅在横屏（宽高比 ≥ [PageTurnEffectHost.LANDSCAPE_ASPECT]）时可用，
 * 否则回落 [SLIDE] 并计 degraded。
 */
enum class TurnKind {
    /** 仿真卷曲；横屏条件不满足时回落到 SLIDE。 */
    CURL,

    /** 横向滑动（默认形态，也是 CURL 不可用时的回落形态）。 */
    SLIDE,

    /** 淡入淡出。 */
    FADE,
}

/**
 * 翻页交互快照（不可变）。
 *
 * @property kind 当前生效效果种类。
 * @property dragging 是否处于拖拽中。
 * @property dragRatio 拖拽进度，恒钳在 [0,1]，随 x 单调不减。
 * @property settleMs 松手后动画时长（毫秒），钳在 [120,320]；未松手为 0。
 */
data class TurnState(
    val kind: TurnKind,
    val dragging: Boolean,
    val dragRatio: Float,
    val settleMs: Long,
)

/** 事件封闭集合：动作只经此进入 Host，不允许外部就地改 [TurnState]。 */
sealed interface PageTurnEvent {
    /** 按下开始拖拽，记录锚点 x（px）。 */
    data class BeginDrag(val x: Float) : PageTurnEvent

    /** 拖拽移动到 x（px）；ratio 由相对锚点的位移线性映射。 */
    data class Drag(val x: Float) : PageTurnEvent

    /** 松手，携带瞬时速度（px/s，取绝对值比较）。 */
    data class EndDrag(val velocityPx: Float) : PageTurnEvent

    /** 请求切换效果种类；CURL 受横屏条件约束，不满足则回落。 */
    data class SetKind(val kind: TurnKind) : PageTurnEvent

    /** 时钟滴答；nowMs 由事件携带，Host 不取系统时钟。 */
    data class Tick(val nowMs: Long) : PageTurnEvent

    /** 重置回未开始基线。 */
    data object Reset : PageTurnEvent
}

/** 事件处置标记：最近一次事件被 Host 如何收口。 */
enum class TurnMark {
    /** 常规落账。 */
    PLAIN,

    /** 事件被拒绝（未开始拖拽即 Drag/EndDrag 等）。 */
    REJECTED,

    /** 数值越界被钳制到合法区间。 */
    CLAMPED,

    /** 能力回落：CURL 因非横屏回落到 SLIDE。 */
    DEGRADED,

    /** 入参非法（NaN / 无穷），已落 Failed。 */
    INVALID,
}

/** 宿主显式状态：Ready / Degraded（回落或钳制）/ Empty（未开始）/ Failed（不可解释的坏状态）。 */
enum class TurnStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
