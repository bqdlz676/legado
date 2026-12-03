package io.legado.app.core.render

/**
 * 表格列宽分配状态机模型（纯 JVM、确定性规则；零平台依赖、零绘制）。
 *
 * 〔分工划界〕本件只描述「一张表的若干列，在给定可用格宽内按各列内容字符数比例分配列宽：
 * 比例份额跌破最小列宽下限时回退等分总宽、最小列宽总和仍超总宽时回报差额并落确定序 sealed 态、
 * 非法输入封闭拒绝」的决策模型与状态 / 事件序列；不读字形度量、不切文本断点、不做跨页断行、
 * 不绘边框像素。
 *
 * 〔分域对照（W22）〕
 *  - [TablePageState] / [TablePageSplitter]：管表格行跨页断行与表头重复，不做列宽分配；
 *  - `core/compute/ColumnFlowBalance`：管多列块归属与列高拉平，不管表格列宽；
 *  - [PageResidualMeasurer]：管分页剩余高度与尾页判定，不分配列宽；
 *  - 既有 [TableLayoutState] / [TableLayoutPlanner]：度量宽（Float）+ 可压缩性口径的列宽规划，
 *    超总宽回退为横向滚动；本件为字符数（Int）原始比例口径、超下限回退等分。两套口径并存，
 *    接线取舍待 B 段 / 调度层裁决，见交付报告冲突矩阵。
 *
 * 〔单位口径〕格（一字身宽 = 1 格），与同域排版件同口径，本件不做 px / dp / sp 换算；
 * 字符数由上游解析回填，本件只做比例分配与回退判决。决策数据不可变，差额与残差如实回报，
 * 不静默丢宽、不静默降级。无法合法落位走封闭 sealed 分支，禁 `null` 兜底、禁默认值静默降级、
 * 禁空白态。
 *
 * 〔阈值集中〕最小列宽、列数上限、浮点容差全部收在 [TableColumnWidthThresholds]，分支内不散落
 * 魔法数；取值依据见各常量 KDoc。
 */
object TableColumnWidthThresholds {

    /**
     * 单列可排最小格宽：比例份额跌破此宽即触发等分回退；Insufficient 态之外任何落位列宽不得
     * 低于此值。
     *
     * 锚点：既有同域件 `core/src/main/java/io/legado/app/core/render/TableLayoutState.kt:32`
     * `MIN_COLUMN_CELLS = 2`（两字身格口径），表格族列宽下沿保持一致。
     */
    const val MIN_COLUMN_CELLS: Int = 2

    /**
     * 列数上限：一张表列数超过此值视为规格越界，须上层拆表或放宽上限，不在内核里静默裁列。
     *
     * 锚点：既有同域件 `core/src/main/java/io/legado/app/core/render/TableLayoutState.kt:41`
     * `MAX_COLUMNS = 20`；`TablePageState.kt:32` 仅有行数上限 `MAX_ROWS = 200`、
     * `TablePageState.kt:43` 仅有页数上限 `MAX_PAGES = 12`，均无列数档，故引表格族列宽上限。
     */
    const val MAX_COLUMNS: Int = 20

    /**
     * 浮点比较容差：格宽累计误差约 1e-6，留此容差避免「恰好塞下」被误判超宽；与同域排版件
     * 同口径。
     *
     * 锚点：既有同域件 `core/src/main/java/io/legado/app/core/render/TableLayoutState.kt:44`
     * `SQUEEZE_EPSILON = 1e-6f`。
     */
    const val RESIDUAL_EPSILON: Float = 1e-6f

    /**
     * 占屏比例常数：本件为纯算术分配内核，不引入占屏比例阈值；若接线层后续需要拖拽 / 收起类
     * 占屏判据，锚点 `core/src/main/java/io/legado/app/core/host/SheetHostContract.kt:94`
     * `DISMISS_THRESHOLD = 0.15f`，不在本件自拟第二套比例。
     */
    const val ANCHORED_SHEET_DISMISS_FRACTION: Float = 0.15f
}

/**
 * 单列输入模型：本列最宽单元格的内容字符数（不可变纯数据）。
 *
 * @property contentCharCount 本列最宽单元格字符数（整数口径，上游解析回填）；必须 > 0，
 *   负值走 [TableColumnWidthRejectReason.NEGATIVE_CONTENT_LENGTH]，零走
 *   [TableColumnWidthRejectReason.EMPTY_CONTENT_LENGTH]。
 */
data class TableColumnWidthInput(
    val contentCharCount: Int,
)

/** 分配口径：比例分配或等分回退。 */
enum class TableColumnWidthMode {
    /** 按各列字符数占总字符数的原始比例分配总宽。 */
    PROPORTIONAL,

    /** 比例份额跌破最小列宽下限，回退为各列等分总宽。 */
    EQUAL_SPLIT,
}

/**
 * 单列分配结果（不可变）：落位列宽、输入字符数与分配口径。
 *
 * @property columnIndex 列下标，与输入列序一致，从 0 起。
 * @property contentCharCount 输入口径字符数，原样带回。
 * @property allocatedCells 实际分配到的格宽；Insufficient 态之外 ≥
 *   [TableColumnWidthThresholds.MIN_COLUMN_CELLS]。
 * @property mode 本列落位所走口径（比例 / 等分）；同一批分配各列口径一致。
 */
data class TableColumnWidthAllocation(
    val columnIndex: Int,
    val contentCharCount: Int,
    val allocatedCells: Float,
    val mode: TableColumnWidthMode,
)

/** 拒绝原因码：输入几何 / 规模 / 内容长度非法，不补默认列宽、不补默认列数。 */
enum class TableColumnWidthRejectReason {
    /** 总宽非正（≤ 0）：无格位可排，属几何非法而非可回退项。 */
    WIDTH_NOT_POSITIVE,

    /** 列数为 0：没有可分配的列位，须上层先解析出表格列后再排。 */
    NO_COLUMNS,

    /** 列数超上限：列数 > [TableColumnWidthThresholds.MAX_COLUMNS]，须上层拆表或放宽上限。 */
    COLUMN_LIMIT_EXCEEDED,

    /** 内容长度为负：字符数 < 0 属解析口径非法，须上层回传非负字符数。 */
    NEGATIVE_CONTENT_LENGTH,

    /** 内容长度为零：该列无可见内容，不按最小宽硬占格位，须上层回传非空列或先裁空列。 */
    EMPTY_CONTENT_LENGTH,
}

/**
 * 列宽分配封闭状态集：三态互斥，覆盖「已分配 / 最小宽超总宽 / 拒绝」全部出口。
 */
sealed class TableColumnWidthState {

    /**
     * 已分配：各列均有落位列宽，总占用宽与分配残差已回报。
     *
     * @property allocations 各列分配结果，顺序与输入列序一致。
     * @property totalOccupiedCells 各列落位宽合计；等于可用格宽（末列吸收舍入残差后）。
     * @property residualCells 分配残差 = 可用格宽 − 总占用宽；末列吸余后绝对值 ≤
     *   [TableColumnWidthThresholds.RESIDUAL_EPSILON]；残差为负由末列确定性吸收，不静默砍宽。
     * @property mode 本批分配口径：比例分配或等分回退。
     */
    data class Allocated(
        val allocations: List<TableColumnWidthAllocation>,
        val totalOccupiedCells: Float,
        val residualCells: Float,
        val mode: TableColumnWidthMode,
    ) : TableColumnWidthState()

    /**
     * 最小宽超总宽（确定序 sealed 态，非拒绝）：各列最小列宽之和仍超可用格宽，本态不把表排进
     * 版心；上层须走横向滚动 / 折表 / 放宽最小宽分支，差额如实回报，禁止静默压到最小宽以下。
     *
     * @property minimumTotalCells 最小宽总和（格）= 列数 × 最小列宽。
     * @property availableCells 可用格宽（输入口径，原样带回）。
     * @property deficitCells 超出可用宽的差额 = [minimumTotalCells] − [availableCells]，> 0。
     * @property reason 超宽成因与涉及口径（中文短句，回源到最小宽总和与可用宽实测值）。
     */
    data class InsufficientMinimumWidth(
        val minimumTotalCells: Float,
        val availableCells: Float,
        val deficitCells: Float,
        val reason: String,
    ) : TableColumnWidthState()

    /**
     * 拒绝：输入非法，携带原因码与实测取值；不补默认列宽、不补默认列数。
     *
     * @property reason 拒绝原因（非空，回源到非法维度与实测取值）。
     * @property reasonCode 拒绝原因码。
     */
    data class Rejected(
        val reason: String,
        val reasonCode: TableColumnWidthRejectReason,
    ) : TableColumnWidthState()
}

/** 状态机事件序列：按分配顺序记录观测与落定节点，供接线层追溯「为什么落这个态」。 */
sealed class TableColumnWidthEvent {

    /** 收到一张表的列宽分配请求。 */
    data class RequestReceived(
        val columns: List<TableColumnWidthInput>,
        val availableCells: Float,
    ) : TableColumnWidthEvent()

    /** 输入已检视；[valid] 为 false 时随后落拒绝分支，[reason] 带回非法维度说明。 */
    data class ValidityChecked(val valid: Boolean, val reason: String?) : TableColumnWidthEvent()

    /** 一列完成格宽分配，记录落位宽与口径。 */
    data class ColumnAllocated(val allocation: TableColumnWidthAllocation) : TableColumnWidthEvent()

    /** 比例份额跌破最小列宽下限，已回退等分总宽；记录回退成因。 */
    data class EqualSplitFallback(val reason: String) : TableColumnWidthEvent()

    /** 规划结论落定，携带最终状态。 */
    data class DecisionRecorded(val state: TableColumnWidthState) : TableColumnWidthEvent()
}
