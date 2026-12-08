package io.legado.app.core.host.wanstep

/**
 * 万字不到头纹铺排模型：单元数与单元边长推横纵单元数、总宽高与是否需错位补边，纯 JVM 纯整数。
 *
 * 为什么取方格外包：单元数先凑最接近的方阵列数，行数列数同为整型商与进位商，避免斜排换算小数。
 */

/** 铺排归因：READY 排满成方；ROW_INCOMPLETE 末行未满需错位补边；CELL_ZERO 单元为零；SIDE_ZERO 边长为零；INVALID 入参非法。 */
enum class StepReason {
    READY,
    ROW_INCOMPLETE,
    CELL_ZERO,
    SIDE_ZERO,
    INVALID,
}

/**
 * 铺排结论（全部整数，禁 null 兜底）。
 *
 * @property reason 铺排归因。
 * @property messageKey 文案键，供壳层取提示语。
 * @property adviceKey 建议键，供壳层取处置建议。
 * @property resolved 是否可正常成纹。
 * @property cells 单元数（入参原值）。
 * @property side 单元边长（入参原值）。
 * @property cols 横向单元数（方阵外包列数，最小 k 使 k*k ≥ cells）。
 * @property rows 纵向单元数 = ceil(cells / cols)。
 * @property totalWidth 总宽 = cols * side。
 * @property totalHeight 总高 = rows * side。
 * @property needOffset 末行未满（cells % cols != 0）是否需错位补边。
 */
data class StepResolution(
    val reason: StepReason,
    val messageKey: String,
    val adviceKey: String,
    val resolved: Boolean,
    val cells: Int,
    val side: Int,
    val cols: Int,
    val rows: Int,
    val totalWidth: Int,
    val totalHeight: Int,
    val needOffset: Boolean,
)

/** 事件封闭集合：壳层发动作，铺排规则收口在 [WanstepHost]。 */
sealed interface StepEvent {

    /** 按单元数、边长铺排；负值落 Failed，单元为零/边长为零落对应 Empty，末行未落 Degraded。 */
    data class Inspect(
        val cells: Int,
        val side: Int,
        val nowMs: Long,
    ) : StepEvent

    /** 复位：清空铺排结论（累计统计不清零）。 */
    data object Reset : StepEvent
}

/** 收口标记：READY 排满；ROW_INCOMPLETE 末行未满；CELL_ZERO 单元为零；SIDE_ZERO 边长为零；INVALID 入参非法。 */
enum class StepMark {
    READY,
    ROW_INCOMPLETE,
    CELL_ZERO,
    SIDE_ZERO,
    INVALID,
}

/** 宿主显式四态：Ready 排满成方；Degraded 需错位补边；Empty 命中零值；Failed 入参非法。 */
sealed interface StepStage {

    data object Ready : StepStage

    data object Degraded : StepStage

    data object Empty : StepStage

    data object Failed : StepStage
}
