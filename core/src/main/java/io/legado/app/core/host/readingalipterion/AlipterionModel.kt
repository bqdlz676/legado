package io.legado.app.core.host.readingalipterion

/**
 * 油浴室（alipterion）纯数据模型。
 * 为什么这样做：把油膏量与室温收口成不可变快照，舒展度（ease）与黏滞判定由
 * Host 归一后回填；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与
 * core/host 其他子包互不 import。
 */

/**
 * 油浴室规格（不可变，外部只读）。
 *
 * @property unguentG 油膏量（g），钳到 [0, 200]，越界计 clamped（判据①）。
 * @property roomTempC 室温（℃），钳到 [10, 40]，越界计 clamped（判据②）。
 */
data class AlipterionSpec(
    val unguentG: Int,
    val roomTempC: Int,
)

/**
 * 油浴室状态快照（不可变，外部只读）。
 *
 * @property spec 当前油膏量与室温；未设油膏量时为 Empty（判据⑥）。
 * @property ease 舒展度 = min(1, 油膏/200×0.5 + (室温−10)/30×0.5)，钳到 [0,1]（判据③）。
 * @property sticky 是否黏滞；室温 > 32 时为 true（判据④）。
 */
data class AlipterionState(
    val spec: AlipterionSpec,
    val ease: Float,
    val sticky: Boolean,
)

/** 事件封闭集合：设油膏 / 设室温 / 复位；钳制、黏滞与幂等规则收口在 [ReadingalipterionHost]。 */
sealed interface ReadingalipterionEvent {

    /** 设油膏量（g）；越界钳到 [0, 200]，计 clamped（判据①）。 */
    data class SetUnguent(val g: Int) : ReadingalipterionEvent

    /** 设室温（℃）；越界钳到 [10, 40]，计 clamped（判据②）。 */
    data class SetTemp(val c: Int) : ReadingalipterionEvent

    /** 复位到未设油膏量态；累计统计不清零。 */
    data object Reset : ReadingalipterionEvent
}

/** 本包内收口标记：常规接受 / 油膏或室温钳制 / 黏滞触发 / 连续相同幂等 / 拒入 / 非法输入。 */
enum class ReadingalipterionMark {

    /** 常规接受并改了状态。 */
    PLAIN,

    /** 油膏或室温越界被钳回。 */
    CLAMPED,

    /** 触发黏滞判定（室温 > 32）。 */
    STICKY,

    /** 连续相同 (油膏, 室温)，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 输入非法，状态机进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / sticky）/ Empty（未设油膏量）/ Failed。 */
enum class ReadingalipterionStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
