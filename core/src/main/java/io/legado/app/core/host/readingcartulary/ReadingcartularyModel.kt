package io.legado.app.core.host.readingcartulary

/**
 * 阅读档案室纯数据模型（为什么这样做：把卷宗数与检索索引深折算成调阅效率与是否失序的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 档案室规格（不可变，外部只读）。
 *
 * @property charterCount 卷宗数，钳到 [10, 5000]（判据①）。
 * @property indexDepth 检索索引深，钳到 [1, 6]（判据②）。
 */
data class CartularySpec(
    val charterCount: Int,
    val indexDepth: Int,
)

/**
 * 档案室状态快照（不可变，外部只读）。
 *
 * @property spec 当前档案室规格；未设卷宗时卷宗恒 0、索引深恒 0（判据⑥ Empty 口径）。
 * @property retrieval 调阅效率归一值，钳到 [0, 1]（判据③）。
 * @property disordered 索引深 ≤1 且卷宗 >1000 时判为失序（判据④）。
 */
data class CartularyState(
    val spec: CartularySpec,
    val retrieval: Float,
    val disordered: Boolean,
)

/** 事件封闭集合：阅读档案室发动作，调阅规则收口在 [ReadingcartularyHost]。 */
sealed interface ReadingcartularyEvent {

    /** 设卷宗数；越界钳到 [10, 5000]，连续同卷宗同索引幂等（判据①⑤）。 */
    data class SetCharters(val n: Int) : ReadingcartularyEvent

    /** 设索引深；越界钳到 [1, 6]，连续同索引同卷宗幂等（判据②⑤）。 */
    data class SetIndexDepth(val d: Int) : ReadingcartularyEvent

    /** 复位到未设卷宗态；累计统计不清零。 */
    data object Reset : ReadingcartularyEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 失序 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ReadingcartularyMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 卷宗数或索引深越界被钳回。 */
    CLAMPED,

    /** 索引过浅且卷宗过多，档案判失序。 */
    DISORDERED,

    /** 连续同卷宗同索引，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / disordered）/ Empty（未设卷宗）/ Failed。 */
enum class ReadingcartularyStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
