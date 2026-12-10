package io.legado.app.core.render

/**
 * 表格列宽分配与单元格换行状态机模型（纯 JVM、确定性规则；零平台依赖、零绘制）。
 *
 * 〔分工划界〕本件只描述「一张表的若干列，在给定可用格宽内按内容宽度权重分配列宽：
 * 可压缩列可压到最小列宽兜底、不可压缩列保留自然宽、最小兜底宽之和仍超可用宽时回报差额
 * 并转横向滚动、单元格按落位列宽回报换行数、非法输入封闭拒绝」的决策模型与状态 / 事件序列；
 * 不读字形度量、不读皮肤字号、不切文本断点、不绘边框像素。文本级整表网格（行列解析、
 * 纵向合并、表头、截断标记）归 `core/compute/TableGridLayout.kt`，列内避头尾与词边界断点
 * 归 `core/compute/LineBreakPolicy.kt`，行内图片占位归 [InlineImagePlacer]，页眉三段分配归
 * [PageHeaderPlanner]，本件只在「列宽预算分配」这一专题上出决策数据。
 *
 * 〔单位口径〕格（一字身宽 = 1 格），与同域排版件同口径，本件不做 px / dp / sp 换算；
 * 内容宽由上游度量端口回填，本件只做权重分配与换行估算。决策数据不可变，压缩与滚动均如实
 * 回报差额，不静默丢宽、不静默降级。无法合法落位走封闭 sealed 分支，禁 `null` 兜底、
 * 禁默认值静默降级、禁空白态。
 *
 * 〔阈值集中〕最小列宽、列数上限、浮点容差全部收在 [TableLayoutThresholds]，分支内不散落
 * 魔法数；取值依据见各常量 KDoc。
 */
object TableLayoutThresholds {

    /**
     * 单列可排最小格宽：可压缩列压到此宽即止，不再往下压；低于此宽文字不可读，整表转横向滚动。
     *
     * 兜底理由：规格切片 `docs/落文-规格切片/切片-09-阅读页竖排.md:7` 只给正文列宽（屏幕宽 ×
     * 0.82）与字号 / 行距，未给表格列宽下沿；参照既有同域件
     * `core/src/main/java/io/legado/app/core/compute/TableGridLayout.kt:40`
     * `MIN_COLUMN_CELLS = 2` 两字身格口径兜底，保持表格族列宽下沿一致。
     */
    const val MIN_COLUMN_CELLS: Int = 2

    /**
     * 列数上限：一张表列数超过此值视为规格越界，须上层拆表或放宽上限，不在内核里静默裁列。
     *
     * 兜底理由：规格切片与 `docs/落文-设计规格.md` 表格条目均未给排版列数档；参照既有同域件
     * `core/src/main/java/io/legado/app/core/compute/TableGridLayout.kt:37`
     * `DEFAULT_MAX_COLUMNS = 20` 兜底，列内换行不降低列数上限。
     */
    const val MAX_COLUMNS: Int = 20

    /** 浮点比较容差：格宽累计误差约 1e-6，留此容差避免「恰好塞下」被误判压缩；与同域排版件同口径。 */
    const val SQUEEZE_EPSILON: Float = 1e-6f
}

/**
 * 单列输入模型：内容自然宽 + 是否可压缩 + 本列各单元格内容宽（供换行数估算）。
 *
 * @property contentWidthCells 本列最宽单元格的自然内容宽（格，上游度量端口回填）；必须 ≥ 0，
 *   负值走拒绝分支。
 * @property compressible 本列是否可压缩：可压缩列在超宽时按权重压到 [TableLayoutThresholds.MIN_COLUMN_CELLS]
 *   以上；不可压缩列始终保留自然宽，不参与压缩。
 * @property cellContentCells 本列各单元格内容宽（格）；为空时按 [contentWidthCells] 出一条换行结果。
 */
data class TableColumn(
    val contentWidthCells: Float,
    val compressible: Boolean,
    val cellContentCells: List<Float> = emptyList(),
)

/**
 * 单列分配结果（不可变）：落位列宽、自然宽与是否被压缩。
 *
 * @property columnIndex 列下标，与输入列序一致，从 0 起。
 * @property naturalCells 压缩前自然内容宽（输入口径，原样带回）。
 * @property allocatedCells 实际分配到的格宽；可压缩列 ≥ [TableLayoutThresholds.MIN_COLUMN_CELLS]，
 *   不可压缩列等于 [naturalCells]。
 * @property compressed 本列是否被压到自然宽以下；`false` 表示按自然宽落位。
 */
data class ColumnAllocation(
    val columnIndex: Int,
    val naturalCells: Float,
    val allocatedCells: Float,
    val compressed: Boolean,
)

/**
 * 单元格换行结果（不可变）：所属列、单元格序号与估算占行数。
 *
 * @property columnIndex 所属列下标，与输入列序一致。
 * @property cellIndex 本列内单元格序号，从 0 起；`cellContentCells` 为空的兜底条目记 0。
 * @property contentCells 本格内容宽（输入口径，原样带回）。
 * @property lineCount 按落位列宽估算的占行数；至少 1 行，内容宽不超列宽时为 1。
 */
data class CellWrapResult(
    val columnIndex: Int,
    val cellIndex: Int,
    val contentCells: Float,
    val lineCount: Int,
)

/** 拒绝原因码：输入几何 / 规模 / 内容宽非法，不补默认列宽、不补默认列数。 */
enum class TableLayoutRejectReason {
    /** 可用宽度非正（≤ 0）：无格位可排，属几何非法而非可回退项。 */
    WIDTH_NOT_POSITIVE,

    /** 列数为 0：没有可分配的列位，须上层先解析出表格列后再排。 */
    NO_COLUMNS,

    /** 列数超上限：列数 > [TableLayoutThresholds.MAX_COLUMNS]，须上层拆表或放宽上限。 */
    COLUMN_LIMIT_EXCEEDED,

    /** 内容宽度为负：自然宽 < 0 属测量口径非法，须上层回传非负内容宽。 */
    NEGATIVE_CONTENT_WIDTH,
}

/**
 * 列宽分配封闭状态集：三态互斥，覆盖「已分配 / 需横向滚动 / 拒绝」全部出口。
 */
sealed class TableLayoutState {

    /**
     * 已分配：各列均有落位列宽，单元格换行数已回报。
     *
     * @property allocations 各列分配结果，顺序与输入列序一致。
     * @property totalOccupiedCells 各列落位宽合计；自然总宽容得下时等于自然总宽，超宽压缩时
     *   等于可用格宽。
     * @property wraps 各单元格换行结果；按列序、列内单元格序排列。
     * @property overWidth 自然总宽是否超可用宽（即发生了压缩 / 列内换行）；`false` 表示直排落位。
     */
    data class Allocated(
        val allocations: List<ColumnAllocation>,
        val totalOccupiedCells: Float,
        val wraps: List<CellWrapResult>,
        val overWidth: Boolean,
    ) : TableLayoutState()

    /**
     * 需横向滚动：兜底宽之和（不可压缩列自然宽 + 可压缩列最小列宽）仍超可用宽，本态不把表排进
     * 版心；上层须走横向滚动 / 折表分支，差额如实回报，禁止静默压缩到最小宽以下。
     *
     * @property minimumTotalCells 兜底宽之和（格）：不可压缩列自然宽 + 可压缩列最小列宽。
     * @property availableCells 可用格宽（输入口径，原样带回）。
     * @property deficitCells 超出可用宽的差额 = [minimumTotalCells] − [availableCells]，> 0。
     * @property reason 滚动成因与涉及口径（中文短句，回源到兜底宽与可用宽实测值）。
     */
    data class NeedsHorizontalScroll(
        val minimumTotalCells: Float,
        val availableCells: Float,
        val deficitCells: Float,
        val reason: String,
    ) : TableLayoutState()

    /**
     * 拒绝：输入非法，携带原因码与实测取值；不补默认列宽、不补默认列数。
     *
     * @property reason 拒绝原因（非空，回源到非法维度与实测取值）。
     * @property reasonCode 拒绝原因码。
     */
    data class Rejected(
        val reason: String,
        val reasonCode: TableLayoutRejectReason,
    ) : TableLayoutState()
}

/** 状态机事件序列：按分配顺序记录观测与落定节点，供接线层追溯「为什么落这个态」。 */
sealed class TableLayoutEvent {

    /** 收到一张表的列宽分配请求。 */
    data class ColumnsReceived(
        val columns: List<TableColumn>,
        val availableCells: Float,
    ) : TableLayoutEvent()

    /** 输入已检视；[valid] 为 false 时随后落拒绝分支，[reason] 带回非法维度说明。 */
    data class ValidityChecked(val valid: Boolean, val reason: String?) : TableLayoutEvent()

    /** 一列完成格宽分配，记录自然宽与落位宽。 */
    data class ColumnAllocated(val allocation: ColumnAllocation) : TableLayoutEvent()

    /** 一个单元格按落位列宽完成换行数估算。 */
    data class WrapComputed(val wrap: CellWrapResult) : TableLayoutEvent()

    /** 兜底宽之和超可用宽，已转横向滚动；记录兜底总宽、可用宽与差额。 */
    data class ScrollRequired(
        val minimumTotalCells: Float,
        val availableCells: Float,
        val deficitCells: Float,
    ) : TableLayoutEvent()

    /** 规划结论落定，携带最终状态。 */
    data class DecisionRecorded(val state: TableLayoutState) : TableLayoutEvent()
}
