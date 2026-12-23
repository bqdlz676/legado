package io.legado.app.core.host.inkbistre

/**
 * 焦茶墨纯数据模型（为什么这样做：把茶汤浓度与烘焙温折算成褐润度与是否焦苦的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有茶器 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 焦茶墨规格（不可变，外部只读）。
 *
 * @property teaLiquorRatio 茶汤浓度（茶汤 / 茶体），钳到 [0, 1]（判据①）。
 * @property roastTempC 烘焙温（摄氏度），钳到 [60, 200]（判据②）。
 */
data class BistreSpec(
    val teaLiquorRatio: Float,
    val roastTempC: Float,
)

/**
 * 焦茶墨状态快照（不可变，外部只读）。
 *
 * @property spec 当前焦茶墨规格；未设茶汤时浓度恒 0、烘焙温恒下限 60（判据⑥ Empty 口径）。
 * @property mellowness 褐润度，按判据③折算并钳到 [0, 1]。
 * @property bitter 烘焙温 > 180 判为焦苦（判据④）。
 */
data class BistreState(
    val spec: BistreSpec,
    val mellowness: Float,
    val bitter: Boolean,
)

/** 事件封闭集合：焦茶墨发动作，茶汤 / 烘焙温规则收口在 [InkbistreHost]。 */
sealed interface InkbistreEvent {

    /** 设茶汤浓度；越界钳到 [0, 1]，连续同浓度同温幂等（判据①⑤）。 */
    data class SetLiquor(val r: Float) : InkbistreEvent

    /** 设烘焙温（摄氏度）；越界钳到 [60, 200]，连续同温同浓度幂等（判据②⑤）。 */
    data class SetTemp(val t: Float) : InkbistreEvent

    /** 复位到未设茶汤态；累计统计不清零。 */
    data object Reset : InkbistreEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 焦苦 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class InkbistreMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 茶汤浓度或烘焙温越界被钳回区间。 */
    CLAMPED,

    /** 烘焙温 > 180，判为焦苦。 */
    BITTER,

    /** 连续同浓度同温，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / bitter）/ Empty（未设茶汤）/ Failed。 */
enum class InkbistreStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
