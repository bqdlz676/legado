package io.legado.app.core.host.inkchromegreen4

/**
 * 铬绿（chrome green）配色纯数据模型。
 * 为什么这样做：把氧化份与铬比收口成不可变快照，墨绿调折算与花斑判定由
 * Host 归一后回填；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与
 * core/host 其他子包互不 import。类型名带 4 以避让已占用的 chromegreen 名位。
 */

/**
 * 铬绿规格（不可变，外部只读）。
 *
 * @property oxide 氧化份，钳到 [0, 19]，越界计 clamped（判据①）。
 * @property chromeRatio 铬料比例，钳到 [0, 1]，越界计 clamped（判据②）。
 */
data class Chromegreen4Spec(
    val oxide: Int,
    val chromeRatio: Float,
)

/**
 * 铬绿状态快照（不可变，外部只读）。
 *
 * @property spec 当前氧化份与铬比；未设氧化份时为 Empty（判据⑥）。
 * @property bottle 墨绿调 = min(1, 氧化份/19×0.6 + 铬比×0.4)，钳到 [0,1]（判据③）。
 * @property speckled 是否花斑；铬比严格大于 0.86f 时为 true（判据④）。
 */
data class Chromegreen4State(
    val spec: Chromegreen4Spec,
    val bottle: Float,
    val speckled: Boolean,
)

/** 事件封闭集合：设氧化份 / 设铬比 / 复位；钳制、花斑与幂等规则收口在 [InkChromegreen4Host]。 */
sealed interface Inkchromegreen4Event {

    /** 设氧化份；钳到 [0, 19]，越界计 clamped（判据①）。 */
    data class SetOxide(val n: Int) : Inkchromegreen4Event

    /** 设铬料比例；钳到 [0, 1]，NaN / ±Inf 落 Failed 计 INVALID（判据②）。 */
    data class SetChrome(val v: Float) : Inkchromegreen4Event

    /** 复位到未设氧化份态；累计统计不清零。 */
    data object Reset : Inkchromegreen4Event
}

/** 本包内收口标记：常规接受 / 氧化份或铬比钳制 / 花斑触发 / 连续相同幂等 / 拒入 / 非法输入。 */
enum class InkChromegreen4Mark {

    /** 常规接受并改了状态。 */
    PLAIN,

    /** 氧化份或铬比越界被钳回区间。 */
    CLAMPED,

    /** 铬比严格大于 0.86f，墨绿发花斑。 */
    SPECKLED,

    /** 连续相同 (oxide, chromeRatio)，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / speckled）/ Empty（未设氧化份）/ Failed。 */
enum class InkChromegreen4Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
