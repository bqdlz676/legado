package io.legado.app.core.host.inkchromegreen3

/**
 * 铬绿（chrome green）配色纯数据模型。
 * 为什么这样做：把熔块数与铬料比例收口成不可变快照，翠绿调折算与发浊判定由
 * Host 归一后回填；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与
 * core/host 其他子包互不 import。类型名带 3 以避让已占用的 inkchromegreen 名位。
 */

/**
 * 铬绿规格（不可变，外部只读）。
 *
 * @property frit 熔块数，钳到 [0, 18]，越界计 clamped（判据①）。
 * @property chromiumRatio 铬料比例，钳到 [0, 1]，越界计 clamped（判据②）。
 */
data class Chromegreen3Spec(
    val frit: Int,
    val chromiumRatio: Float,
)

/**
 * 铬绿状态快照（不可变，外部只读）。
 *
 * @property spec 当前熔块与铬比；未设熔块时为 Empty（判据⑥）。
 * @property emerald 翠绿调 = min(1, 熔块/18×0.6 + 铬比×0.4)，钳到 [0,1]（判据③）。
 * @property muddy 是否发浊；铬比严格大于 0.88f 时为 true（判据④）。
 */
data class Chromegreen3State(
    val spec: Chromegreen3Spec,
    val emerald: Float,
    val muddy: Boolean,
)

/** 事件封闭集合：设熔块 / 设铬比 / 复位；钳制、发浊与幂等规则收口在 [InkChromegreen3Host]。 */
sealed interface Inkchromegreen3Event {

    /** 设熔块数；钳到 [0, 18]，越界计 clamped（判据①）。 */
    data class SetFrit(val n: Int) : Inkchromegreen3Event

    /** 设铬料比例；钳到 [0, 1]，NaN / ±Inf 落 Failed 计 INVALID（判据②）。 */
    data class SetChromium(val v: Float) : Inkchromegreen3Event

    /** 复位到未设熔块态；累计统计不清零。 */
    data object Reset : Inkchromegreen3Event
}

/** 本包内收口标记：常规接受 / 熔块或铬比钳制 / 发浊触发 / 连续相同幂等 / 拒入 / 非法输入。 */
enum class Inkchromegreen3Mark {

    /** 常规接受并改了状态。 */
    PLAIN,

    /** 熔块数或铬比越界被钳回区间。 */
    CLAMPED,

    /** 铬比严格大于 0.88f，翠绿色发浊。 */
    MUDDY,

    /** 连续相同 (frit, chromiumRatio)，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / muddy）/ Empty（未设熔块）/ Failed。 */
enum class Inkchromegreen3Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
