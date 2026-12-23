package io.legado.app.core.host.inkcrest

/**
 * 墨纹冠饰纯数据模型（为什么这样做：把章节层级与标题字数折算的冠饰长度、曲线段数收口成
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 单道冠饰规格（不可变，外部只读）。
 *
 * @property level 章节层级，钳到 [1, 4]，越界计 clamped（判据①）。
 * @property titleLength 标题字数；≤ 0 时冠饰不绘制，计 rejected（判据④）。
 */
data class CrestSpec(
    val level: Int,
    val titleLength: Int,
)

/**
 * 冠饰状态快照（不可变，外部只读）。
 *
 * @property spec 当前冠饰规格。
 * @property arcCount 曲线段数 = level × 2 + 1，恒在 [3, 9]（判据②）。
 * @property wide 标题字数 > 20 为 true，计 wide（判据③）。
 */
data class CrestState(
    val spec: CrestSpec,
    val arcCount: Int,
    val wide: Boolean,
)

/** 事件封闭集合：章节侧发动作，层级钳制与宽幅判定规则收口在 [InkcrestHost]。 */
sealed interface InkcrestEvent {

    /** 设章节层级；钳到 [1, 4]，越界计 clamped（判据①）。 */
    data class SetLevel(val level: Int) : InkcrestEvent

    /** 设标题字数；≤ 0 不绘制计 rejected；> 20 计 wide（判据③④）。 */
    data class SetTitleLength(val length: Int) : InkcrestEvent

    /** 复位到未设标题态；累计统计不清零。 */
    data object Reset : InkcrestEvent
}

/** 本包内收口标记：常规接受 / 层级钳制 / 宽幅 / 空态拒入 / 重复幂等。 */
enum class InkcrestMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 层级越界被钳回 [1, 4]。 */
    CLAMPED,

    /** 标题字数 > 20，冠饰拉宽。 */
    WIDE,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 连续相同层级与字数，重复事件幂等不改状态。 */
    IDEMPOTENT,
}

/** 宿主四态：Ready / Degraded（有 clamped / wide）/ Empty（未设标题）/ Failed。 */
enum class InkcrestStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
