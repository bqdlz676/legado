package io.legado.app.core.host.shelfanthemion3

/**
 * 花叶饰纯数据模型（为什么这样做：把瓣数、卷度与折算出的繁茂度 / 是否僵直收口成
 * 不可变快照；适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 花叶饰规格（不可变，外部只读）。
 *
 * @property petals 瓣数，钳到 [2, 16]，越界计 clamped（判据①）。
 * @property curlMm 卷度毫米，钳到 [5, 80]，越界计 clamped（判据②）。
 */
data class Anthemion3Spec(
    val petals: Int,
    val curlMm: Int,
)

/**
 * 花叶饰状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property flourish 繁茂度 = 瓣数/16×0.6 + 卷度/80×0.4，取 min(1) 后钳到 [0,1]（判据③）。
 * @property stiff 是否僵直；卷度 < 15 时 stiff=true，计 stiff（判据④）。
 */
data class Anthemion3State(
    val spec: Anthemion3Spec,
    val flourish: Float,
    val stiff: Boolean,
)

/** 事件封闭集合：花叶饰侧发动作，钳制、僵直与幂等校验规则收口在 [Shelfanthemion3Host]。 */
sealed interface Shelfanthemion3Event {

    /** 设瓣数；钳到 [2, 16]，越界计 clamped（判据①）。 */
    data class SetPetals(val n: Int) : Shelfanthemion3Event

    /** 设卷度毫米；钳到 [5, 80]，越界计 clamped（判据②）。 */
    data class SetCurl(val mm: Int) : Shelfanthemion3Event

    /** 复位到未设瓣数态；累计统计不清零。 */
    data object Reset : Shelfanthemion3Event
}

/** 本包内收口标记：常规接受 / 双向钳制 / 僵直 / 同值幂等 / 被拒 / 非法输入。 */
enum class Shelfanthemion3Mark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 瓣数或卷度越界被钳回区间。 */
    CLAMPED,

    /** 卷度 < 15，花叶绷直无韵。 */
    STIFF,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 未设瓣数 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed（本包入参为 Int，该分支不可达，枚举保留对齐契约）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / stiff）/ Empty（未设瓣数）/ Failed。 */
enum class Shelfanthemion3Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
