package io.legado.app.core.host.inkchromeoxide

/**
 * 铬绿（chrome oxide）纯数据模型（为什么这样做：把绿份、碱比与折算出的鲜绿饱和 / 是否发暗收口成
 * 不可变快照；适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 铬绿规格（不可变，外部只读）。
 *
 * @property greenParts 绿份，钳到 [0, 14]，越界计 clamped（判据①）。
 * @property alkaliRatio 碱比，钳到 [0, 1]；非有限浮点落 Failed（判据②）。
 */
data class ChromeoxideSpec(
    val greenParts: Int,
    val alkaliRatio: Float,
)

/**
 * 铬绿状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property vividness 鲜绿饱和 = 绿份/14×0.7 + (1 − 碱比)×0.3，取 min(1) 后钳 [0,1]（判据③）。
 * @property dull 是否发暗；碱比 > 0.7 时 dull=true，计 dull（判据④）。
 */
data class ChromeoxideState(
    val spec: ChromeoxideSpec,
    val vividness: Float,
    val dull: Boolean,
)

/** 事件封闭集合：铬绿侧发动作，钳制、发暗与幂等校验规则收口在 [InkchromeoxideHost]。 */
sealed interface InkchromeoxideEvent {

    /** 设绿份；钳到 [0, 14]，越界计 clamped（判据①）。 */
    data class SetGreen(val n: Int) : InkchromeoxideEvent

    /** 设碱比；钳到 [0, 1]，非有限浮点落 Failed（判据②）。 */
    data class SetAlkali(val v: Float) : InkchromeoxideEvent

    /** 复位到未设绿份态；累计统计不清零。 */
    data object Reset : InkchromeoxideEvent
}

/** 本包内收口标记：常规接受 / 双向钳制 / 发暗 / 同值幂等 / 被拒 / 非法输入。 */
enum class InkchromeoxideMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 绿份或碱比越界被钳回区间。 */
    CLAMPED,

    /** 碱比 > 0.7，鲜绿被碱闷头发暗。 */
    DULL,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 未设绿份 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / dull）/ Empty（未设绿份）/ Failed。 */
enum class InkchromeoxideStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
