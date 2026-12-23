package io.legado.app.core.host.scalefield

/**
 * 鳞纹版心装配模型（纯 JVM 纯数据，整数几何；不持有平台事件类型）。
 *
 * 本包独立声明版心铺排结果与事件封闭集合，不引用其他 host 包。
 * 主题：版心宽高与鳞径推出每行鳞数、行数与错位需求；尺寸一律 Int，
 * 时刻 nowMs 由事件入参携带，Host 不取系统钟。
 */

/**
 * 一行鳞片的铺排实况。
 *
 * @property rowIndex 行序，从 0 起。
 * @property scalesInRow 本行实铺鳞数。
 * @property rowRemainder 本行末余宽。
 * @property staggered 本行是否相对上行错位。
 */
data class FieldRow(
    val rowIndex: Int,
    val scalesInRow: Int,
    val rowRemainder: Int,
    val staggered: Boolean,
)

/**
 * 版心铺排结果（不可变，外部只读；全部整数，禁 null）。
 *
 * @property bodyWidth 版心宽（入参原值）。
 * @property bodyHeight 版心高（入参原值）。
 * @property scaleDiameter 鳞径（入参原值）。
 * @property perRow 每行鳞数。
 * @property rows 总行数。
 * @property remainderWidth 行内余宽。
 * @property remainderHeight 纵向余高。
 * @property totalScales 整幅鳞数（每行鳞数 × 行数）。
 * @property staggerNeeded 行内余宽是否大于鳞径一半，需要错位补缝。
 * @property oversize 鳞径是否大到单行或单列放不下整鳞。
 * @property rowBreakdown 逐行实况序列。
 */
data class FieldResult(
    val bodyWidth: Int,
    val bodyHeight: Int,
    val scaleDiameter: Int,
    val perRow: Int,
    val rows: Int,
    val remainderWidth: Int,
    val remainderHeight: Int,
    val totalScales: Int,
    val staggerNeeded: Boolean,
    val oversize: Boolean,
    val rowBreakdown: List<FieldRow>,
)

/** 事件封闭集合：壳层把版心尺寸换算成事件，迁移收口在 [ScalefieldHost]。 */
sealed interface FieldEvent {

    /** 一次版心铺排：版心宽高、鳞径，nowMs 入参代替系统钟。 */
    data class Layout(
        val bodyWidth: Int,
        val bodyHeight: Int,
        val scaleDiameter: Int,
        val nowMs: Long,
    ) : FieldEvent

    /** 复位到空铺排（累计统计不清零）。 */
    data object Reset : FieldEvent
}

/** 最近一条事件处置标记。 */
enum class FieldMark {
    READY,
    STAGGER,
    OVERSIZE,
    DIAM_ZERO,
    BODY_ZERO,
    INVALID,
}

/**
 * 宿主显式四态。
 *
 * - [Ready] 版心可整鳞铺排；
 * - [Degraded] 鳞径过大，单行或单列放不下整鳞；
 * - [Empty] 鳞径或版心尺寸为零；
 * - [Failed] 状态不变量被破坏（非法入参）。
 */
sealed interface FieldStage {

    data object Ready : FieldStage

    data object Degraded : FieldStage

    data object Empty : FieldStage

    data object Failed : FieldStage
}
