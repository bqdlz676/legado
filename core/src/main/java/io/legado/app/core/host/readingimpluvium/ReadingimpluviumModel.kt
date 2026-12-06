package io.legado.app.core.host.readingimpluvium

/**
 * 阅读天井蓄水池纯数据模型（为什么这样做：把池面积与檐口挑出折算成采光反射度与是否溢水的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有盆池 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 天井蓄水池规格（不可变，外部只读）。
 *
 * @property poolAreaM2 池面积（平方米），钳到 [1, 30]（判据①）。
 * @property eaveOverhangMm 檐口挑出（毫米），钳到 [200, 2500]（判据②）。
 */
data class ImpluviumSpec(
    val poolAreaM2: Float,
    val eaveOverhangMm: Int,
)

/**
 * 天井蓄水池状态快照（不可变，外部只读）。
 *
 * @property spec 当前蓄水池规格；未设池面积时面积恒下限、挑出恒下限（判据⑥ Empty 口径）。
 * @property reflection 采光反射度归一值，按判据③折算并钳到 [0, 1]。
 * @property overflowing 檐口挑出严格小于 500mm 时判为溢水（判据④）。
 */
data class ImpluviumState(
    val spec: ImpluviumSpec,
    val reflection: Float,
    val overflowing: Boolean,
)

/** 事件封闭集合：蓄水池发动作，池面积 / 挑出规则收口在 [ReadingimpluviumHost]。 */
sealed interface ReadingimpluviumEvent {

    /** 设池面积（平方米）；越界钳到 [1, 30]，连续同面积同挑出幂等（判据①⑤）。 */
    data class SetArea(val v: Float) : ReadingimpluviumEvent

    /** 设檐口挑出（毫米）；越界钳到 [200, 2500]，连续同挑出同面积幂等（判据②⑤）。 */
    data class SetOverhang(val n: Int) : ReadingimpluviumEvent

    /** 复位到未设池面积态；累计统计不清零。 */
    data object Reset : ReadingimpluviumEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 溢水 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ReadingimpluviumMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 池面积或挑出越界被钳回区间。 */
    CLAMPED,

    /** 挑出 < 500mm，判为溢水。 */
    OVERFLOWING,

    /** 连续同面积同挑出，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / overflowing）/ Empty（未设池面积）/ Failed。 */
enum class ReadingimpluviumStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
