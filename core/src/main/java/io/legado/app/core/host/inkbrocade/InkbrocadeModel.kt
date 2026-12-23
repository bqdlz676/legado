package io.legado.app.core.host.inkbrocade

/**
 * 墨锦状态契约（东方美学：封面如织锦托底，纹样重复单元数随书名长度排布，
 * 纯 JVM 内核，不持有 UI / 平台类型）。
 *
 * 本包与其他 host 子目录互不 import：规格、状态快照、事件封闭集合、处置标记、
 * 阶段枚举与四态枚举各自在此声明。
 */

/**
 * 织锦规格（不可变，外部只读）。
 *
 * @property weave 锦种：云锦 / 宋锦 / 蜀锦 / 素织，未知锦种回落素织（判据①）。
 * @property unitCount 重复单元数，钳到 [1, 24]（判据③）。
 */
data class BrocadeSpec(
    val weave: String,
    val unitCount: Int,
)

/**
 * 墨锦状态快照（不可变，外部只读）。
 *
 * @property spec 归一化之后的规格。
 * @property repeatDensity 纹样重复密度 = unitCount / 24，恒在 [0,1]（判据④）。
 */
data class InkbrocadeState(
    val spec: BrocadeSpec,
    val repeatDensity: Float,
)

/** 事件封闭集合：换锦种、按书名长度排单元、复位；迁移规则收口在 [InkbrocadeHost]。 */
sealed interface InkbrocadeEvent {
    /** 设定锦种；保留既有重复单元数（判据⑤）。 */
    data class SetWeave(val kind: String) : InkbrocadeEvent

    /** 按书名长度推算重复单元数（判据②③）。 */
    data class SetTitleLength(val n: Int) : InkbrocadeEvent

    /** 复位到未设锦种态。 */
    data object Reset : InkbrocadeEvent
}

/** 处置标记：常规接受 / 锦种非法 / 单元越界钳制 / 换锦保留单元 / 拒入。 */
enum class InkbrocadeMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 锦种不在白名单，回落素织（判据①）。 */
    INVALID,

    /** 单元数越界被钳回（判据③）。 */
    CLAMPED,

    /** 换锦种时保留了既有单元数（判据⑤）。 */
    KEPT,

    /** 书名长度 ≤0，单元数恒 0（判据②）。 */
    REJECTED,
}

/** 宿主四态：Ready / Degraded(有 invalid/clamped) / Empty(未设锦种) / Failed(携带 reason)。 */
enum class InkbrocadeStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
