package io.legado.app.core.host.readingporch

/**
 * 阅读外廊纯数据模型（为什么这样做：把柱距与檐挑深折算的遮阳书读光、眩雨判定收口成
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 阅读外廊规格（不可变，外部只读）。
 *
 * @property columnSpanMm 柱距（mm），钳到 [600, 3000]（判据①）。
 * @property eaveOverhangMm 檐挑深（mm），钳到 [200, 1600]（判据②）。
 */
data class PorchSpec(
    val columnSpanMm: Float,
    val eaveOverhangMm: Float,
)

/**
 * 阅读外廊状态快照（不可变，外部只读）。
 *
 * @property spec 当前外廊规格；未设柱距时柱距取下限、檐挑深取下限（判据⑥ Empty）。
 * @property shade 遮阳书读光归一值，钳到 [0, 1]（判据③）。
 * @property rainDrift 是否眩雨；檐挑深 < 400 为 true（判据④）。
 */
data class PorchState(
    val spec: PorchSpec,
    val shade: Float,
    val rainDrift: Boolean,
)

/** 事件封闭集合：排版侧发动作，柱距 / 檐挑深钳制与眩雨判定收口在 [ReadingporchHost]。 */
sealed interface ReadingporchEvent {

    /** 设柱距（mm）；钳到 [600, 3000]，同距同挑幂等（判据①⑤）。 */
    data class SetSpan(val s: Float) : ReadingporchEvent

    /** 设檐挑深（mm）；钳到 [200, 1600]，同距同挑幂等（判据②⑤）。 */
    data class SetOverhang(val o: Float) : ReadingporchEvent

    /** 复位到未设柱距态；累计统计不清零。 */
    data object Reset : ReadingporchEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 眩雨 / 同参幂等 / 拒入 / 非法输入进 Failed。 */
enum class ReadingporchMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 柱距或檐挑深越界被钳回。 */
    CLAMPED,

    /** 檐挑深越过眩雨闸门。 */
    RAIN_DRIFT,

    /** 连续同距同挑，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非法输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / rainDrift）/ Empty（未设柱距）/ Failed。 */
enum class ReadingporchStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
