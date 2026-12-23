package io.legado.app.core.host.readingcubiculum2

/**
 * 阅览室卧读间纯数据模型（为什么这样做：把榻位数与灯光暖度折算成在卧人数与暗度的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 卧读间规格（不可变，外部只读）。
 *
 * @property cotCount 榻位数，构造时校验 ∈ [1, 20]（判据①）。
 * @property lampWarmth 灯光暖度归一值，构造时校验 ∈ [0, 1]（判据②）。
 */
data class CubiculumSpec(
    val cotCount: Int,
    val lampWarmth: Float,
) {
    init {
        require(cotCount in 1..20) { "cotCount 须在 [1,20]（判据①）" }
        require(lampWarmth in 0f..1f) { "lampWarmth 须在 [0,1]（判据②）" }
    }
}

/**
 * 卧读间状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property sleepers 在卧人数，∈ [0, cotCount]（判据③）。
 * @property dim 暗度，按灯光暖度与在卧人数折算并钳到 [0, 1]。
 * @property stage 宿主显式状态：Vacant / Resting / Full / Closed（判据⑥）。
 */
data class CubiculumState(
    val spec: CubiculumSpec,
    val sleepers: Int,
    val dim: Float,
    val stage: CubiculumStage,
)

/** 事件封闭集合：卧读间发动作，入住 / 离开 / 调光 / 复位规则收口在 [Readingcubiculum2Host]。 */
sealed class CubiculumEvent {

    /** 入住一人；在卧人数 +1 封顶（判据③）。 */
    data object Occupy : CubiculumEvent()

    /** 离开一人；在卧人数 -1 落地 0（判据③）。 */
    data object Leave : CubiculumEvent()

    /** 调灯光暖度；越界钳到 [0, 1]，连续同参幂等（判据②⑤）。 */
    data class Dim(val l: Float) : CubiculumEvent()

    /** 复位到构造初始规格；累计统计不清零。 */
    data object Reset : CubiculumEvent()
}

/** 本包内收口标记：常规接受 / 越界钳制 / 满员达成 / 同参幂等 / 非有限输入进 INVALID。 */
enum class CubiculumMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 灯光暖度越界被钳回区间。 */
    CLAMPED,

    /** 在卧人数达到榻位数，判为满员。 */
    FULL,

    /** 连续同参，状态未改。 */
    IDEMPOTENT,

    /** 非有限浮点输入进 INVALID。 */
    INVALID,
}

/** 宿主四态：Vacant（空房）/ Resting（有人卧读）/ Full（满员）/ Closed（已复位）。 */
enum class CubiculumStage {
    Vacant,
    Resting,
    Full,
    Closed,
}
