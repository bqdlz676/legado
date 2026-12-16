package io.legado.app.core.text.layout.plate

/**
 * 版框版式记账：四类标记次数、末次版心内空宽高、末次界行条数、末次留白余量。
 *
 * 〔记账口径〕invalid 来自比例非法回落与鱼尾高度非法；clamped 来自版框线宽钳制、
 * 界行条数 / 线宽钳制、鱼尾偏移钳制；collapsed 来自版框内空塌陷；crowded 来自界行
 * 总宽超内空。计数器只在本类内部累加，对外只暴露只读快照，回执不得就地改计数。
 *
 * 〔末次口径〕内空宽高、界行条数、留白余量取末次记录值；它们是尺寸状态而非累计量，
 * 多次记录以最后一次为准，上层对账只看快照不翻本类内部。
 */
class PlateStats {

    private var _invalid = 0
    private var _clamped = 0
    private var _collapsed = 0
    private var _crowded = 0
    private var _innerWidth = 0.0
    private var _innerHeight = 0.0
    private var _columnCount = 0
    private var _remainderPx = 0

    /** 记录一笔留白：比例非法记 invalid；回写取整余量。 */
    fun recordMargin(ratio: MarginRatio, margins: PlateMargins) {
        if (ratio.invalid) _invalid += 1
        _remainderPx = margins.remainderPx
    }

    /** 记录一个版框：塌陷记 collapsed；回写内空宽高。 */
    fun recordFrame(frame: PlateFrame) {
        if (frame.collapsed) _collapsed += 1
        _innerWidth = frame.innerWidth
        _innerHeight = frame.innerHeight
    }

    /** 记录一组界行：钳制记 clamped，拥挤记 crowded；回写界行条数。 */
    fun recordRules(result: ColumnRulesResult) {
        if (result.clamped) _clamped += 1
        if (result.crowded) _crowded += 1
        _columnCount = result.count
    }

    /** 记录一对鱼尾：高度非法记 invalid，偏移钳制记 clamped。 */
    fun recordTails(result: FishTailsResult) {
        if (result.invalid) _invalid += 1
        if (result.clamped) _clamped += 1
    }

    /** 只读快照，各口径逐项对齐本类计数。 */
    fun snapshot(): PlateStatsSnapshot =
        PlateStatsSnapshot(
            invalid = _invalid,
            clamped = _clamped,
            collapsed = _collapsed,
            crowded = _crowded,
            innerWidth = _innerWidth,
            innerHeight = _innerHeight,
            columnCount = _columnCount,
            remainderPx = _remainderPx,
        )

    companion object {

        /** 空统计：四类次数归零，尺寸与余量为 0。 */
        val Empty: PlateStatsSnapshot =
            PlateStatsSnapshot(
                invalid = 0,
                clamped = 0,
                collapsed = 0,
                crowded = 0,
                innerWidth = 0.0,
                innerHeight = 0.0,
                columnCount = 0,
                remainderPx = 0,
            )
    }
}

/**
 * 只读统计快照：口径与 [PlateStats] 一一对应。
 *
 * @property invalid 比例非法 / 鱼尾高度非法次数
 * @property clamped 线宽 / 界行参数 / 鱼尾偏移被钳制次数
 * @property collapsed 版框内空塌陷次数
 * @property crowded 界行总宽超内空次数
 * @property innerWidth 末次版心内空宽（px）
 * @property innerHeight 末次版心内空高（px）
 * @property columnCount 末次界行条数
 * @property remainderPx 末次留白取整余量（px）
 */
data class PlateStatsSnapshot(
    val invalid: Int,
    val clamped: Int,
    val collapsed: Int,
    val crowded: Int,
    val innerWidth: Double,
    val innerHeight: Double,
    val columnCount: Int,
    val remainderPx: Int,
)
