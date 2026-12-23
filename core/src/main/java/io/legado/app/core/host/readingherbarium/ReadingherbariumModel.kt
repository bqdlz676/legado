package io.legado.app.core.host.readingherbarium

/**
 * 阅读标本室纯数据模型（为什么这样做：把标本册数与干湿度折算成保存年限与是否虫蛀的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有展柜 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 标本室规格（不可变，外部只读）。
 *
 * @property specimenBookCount 标本册数，钳到 [1, 200]（判据①）。
 * @property drynessRatio 干湿度比，钳到 [0, 1]（判据②）。
 */
data class HerbariumSpec(
    val specimenBookCount: Int,
    val drynessRatio: Float,
)

/**
 * 标本室状态快照（不可变，外部只读）。
 *
 * @property spec 当前标本室规格；未设册数时册数恒 1、干湿度比恒 0（判据⑥ Empty 口径）。
 * @property preservation 保存年限归一值，按判据③折算并钳到 [0, 1]。
 * @property infested 干湿度比严格小于 0.3 时判为虫蛀（判据④）。
 */
data class HerbariumState(
    val spec: HerbariumSpec,
    val preservation: Float,
    val infested: Boolean,
)

/** 事件封闭集合：标本室发动作，册数 / 干湿度规则收口在 [ReadingherbariumHost]。 */
sealed interface ReadingherbariumEvent {

    /** 设标本册数；越界钳到 [1, 200]，连续同册同干幂等（判据①⑤）。 */
    data class SetBooks(val n: Int) : ReadingherbariumEvent

    /** 设干湿度比；越界钳到 [0, 1]，连续同干同册幂等（判据②⑤）。 */
    data class SetDryness(val r: Float) : ReadingherbariumEvent

    /** 复位到未设册数态；累计统计不清零。 */
    data object Reset : ReadingherbariumEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 虫蛀 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ReadingherbariumMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 册数或干湿度比越界被钳回区间。 */
    CLAMPED,

    /** 干湿度比 < 0.3，判为虫蛀。 */
    INFESTED,

    /** 连续同册同干，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / infested）/ Empty（未设册数）/ Failed。 */
enum class ReadingherbariumStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
