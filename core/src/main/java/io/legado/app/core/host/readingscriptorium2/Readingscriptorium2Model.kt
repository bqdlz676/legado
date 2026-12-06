package io.legado.app.core.host.readingscriptorium2

/**
 * 阅览室抄写室纯数据模型（为什么这样做：把抄写行数与笔尖锐度折算的墨流、写满闸门收口成
 * 不可变快照；适用条件：纯 JVM 调度层，不持有案台 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 抄写室规格（不可变，外部只读）。
 *
 * @property lineCap 抄写行数上限，钳到 [1, 200]，越界计 clamped（判据①）。
 * @property quillSharp 笔尖锐度，钳到 [0, 1]，越界计 clamped（判据②）。
 */
data class Scriptorium2Spec(
    val lineCap: Int,
    val quillSharp: Float,
)

/**
 * 抄写室状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property lines 已抄写行数；每次 Write 累加 n（判据③）。
 * @property inkFlow 墨流 = min(1, quillSharp + lines×0.004)，钳到 [0, 1]（判据③）。
 */
data class Scriptorium2State(
    val spec: Scriptorium2Spec,
    val lines: Int,
    val inkFlow: Float,
)

/** 事件封闭集合：抄写发动作，行数累加、锐度钳制与写满 / 装订判定规则收口在 [Readingscriptorium2Host]。 */
sealed interface Readingscriptorium2Event {

    /** 抄写 n 行；lines 累加 n，负行数拒入（判据③⑤）。 */
    data class Write(val n: Int) : Readingscriptorium2Event

    /** 削笔调锐度；钳到 [0, 1]，越界计 clamped（判据②⑤）。 */
    data class Sharpen(val f: Float) : Readingscriptorium2Event

    /** 装订成册：落 Bound 终态，后续抄写 / 削笔拒入。 */
    data object Done : Readingscriptorium2Event

    /** 复位到 Idle；行数与墨流清零，累计统计不清零。 */
    data object Reset : Readingscriptorium2Event
}

/** 本包内收口标记：常规接受 / 越界钳制 / 写满 / 同参幂等 / 终态或非法输入拒入。 */
enum class Scriptorium2Mark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 锐度越界被钳回区间。 */
    CLAMPED,

    /** 行数达到上限，抄写室写满。 */
    CAPREACHED,

    /** 连续同锐度 / 零行抄写，状态未改。 */
    IDEMPOTENT,

    /** 终态动作、负行数或非有限浮点被挡回的动作。 */
    REJECTED,
}

/** 宿主四态：Idle（未动笔）/ Writing（抄写中）/ CapReached（写满）/ Bound（已装订）。 */
enum class Scriptorium2Stage {
    Idle,
    Writing,
    CapReached,
    Bound,
}
