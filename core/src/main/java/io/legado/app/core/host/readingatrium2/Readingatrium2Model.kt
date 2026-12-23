package io.legado.app.core.host.readingatrium2

/**
 * 阅览室中庭纯数据模型（为什么这样做：把楼层数与天窗开度折算成在席人数与日照量快照；
 * 适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 中庭规格（不可变，外部只读）。
 *
 * @property floorLevels 楼层数，构造时校验 ∈ [1, 30]（判据①）。
 * @property skylightLevel 天窗开度归一值，构造时校验 ∈ [0, 1]（判据②）。
 */
data class AtriumSpec(
    val floorLevels: Int,
    val skylightLevel: Float,
) {
    init {
        require(floorLevels in 1..30) { "floorLevels 须在 [1,30]（判据①）" }
        require(skylightLevel in 0f..1f) { "skylightLevel 须在 [0,1]（判据②）" }
    }
}

/**
 * 中庭状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property occupied 在席楼层人数，钳到 [0, floorLevels]（判据③）。
 * @property daylight 当前日照量，随天窗开度钳到 [0, 1]。
 */
data class AtriumState(
    val spec: AtriumSpec,
    val occupied: Int,
    val daylight: Float,
)

/** 事件封闭集合：中庭发动作，登楼 / 下楼 / 天窗 / 封闭规则收口在 [Readingatrium2Host]。 */
sealed class AtriumEvent {

    /** 登楼一层；达到楼层上限不再加（判据③）。 */
    data object Ascend : AtriumEvent()

    /** 下楼一层；落地为 0 不再减（判据③）。 */
    data object Descend : AtriumEvent()

    /** 设天窗开度；越界钳到 [0, 1]，连续同参幂等（判据②⑤）。 */
    data class SetSkylight(val l: Float) : AtriumEvent()

    /** 复位到构造初始规格；累计统计不清零。 */
    data object Reset : AtriumEvent()
}

/** 本包内收口标记：常规接受 / 越界钳制 / 到达顶层 / 同参幂等 / 空态拒入 / 非有限输入进 INVALID。 */
enum class AtriumMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 天窗开度越界被钳回区间。 */
    CLAMPED,

    /** 在席人数达到楼层上限，判为登顶。 */
    TOP,

    /** 连续同参，状态未改。 */
    IDEMPOTENT,

    /** 空态 / 非法下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 INVALID。 */
    INVALID,
}

/** 宿主四态：Ground（落地）/ Ascending（登楼途中）/ Top（登顶）/ Sealed（已封闭复位）。 */
enum class AtriumStage {
    Ground,
    Ascending,
    Top,
    Sealed,
}
