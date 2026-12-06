package io.legado.app.core.host.shelfpalmette

/**
 * 书架棕叶饰纯数据模型（为什么这样做：把叶瓣数与展开角折算成放射层次与是否折瓣的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 棕叶饰规格（不可变，外部只读）。
 *
 * @property leafCount 叶瓣数，钳到 [3, 15]（判据①）。
 * @property spreadDeg 展开角（度），钳到 [30, 180]（判据②）。
 */
data class PalmetteSpec(
    val leafCount: Int,
    val spreadDeg: Float,
)

/**
 * 棕叶饰状态快照（不可变，外部只读）。
 *
 * @property spec 当前棕叶饰规格；未设叶瓣数时叶瓣取下限 3、展开角取下限 30（判据⑥ Empty 口径）。
 * @property radiance 放射层次归一值，钳到 [0, 1]（判据③）。
 * @property folded 叶瓣数严格小于 5 时判为折瓣（判据④）。
 */
data class PalmetteState(
    val spec: PalmetteSpec,
    val radiance: Float,
    val folded: Boolean,
)

/** 事件封闭集合：棕叶饰发动作，放射层次规则收口在 [ShelfpalmetteHost]。 */
sealed interface ShelfpalmetteEvent {

    /** 设叶瓣数；越界钳到 [3, 15]，连续同叶瓣同展开角幂等（判据①⑤）。 */
    data class SetLeaves(val n: Int) : ShelfpalmetteEvent

    /** 设展开角；越界钳到 [30, 180]，连续同展开角同叶瓣幂等（判据②⑤）。 */
    data class SetSpread(val a: Float) : ShelfpalmetteEvent

    /** 复位到未设叶瓣数态；累计统计不清零。 */
    data object Reset : ShelfpalmetteEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 折瓣 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ShelfpalmetteMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 叶瓣数或展开角越界被钳回。 */
    CLAMPED,

    /** 叶瓣数过少，棕叶饰判折瓣。 */
    FOLDED,

    /** 连续同叶瓣同展开角，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / folded）/ Empty（未设叶瓣）/ Failed。 */
enum class ShelfpalmetteStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
