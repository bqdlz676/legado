package io.legado.app.core.render

/**
 * 表格跨页排布状态机模型（纯 JVM、确定性规则；零平台依赖、零绘制）。
 *
 * 〔分工划界〕本件只描述「一张表的若干行，在给定页面可用高内按行高贪心装页：装得下落当前页、
 * 装不下换页并在新页重复表头行、单行高超过整页可用高时拒绝并回报该行、表头行数为 0 /
 * 页面可用高非正 / 行高非正 / 行数超上限 / 页数超上限封闭拒绝」的决策模型与状态 / 事件序列；
 * 不读字形度量、不读皮肤字号、不做列宽分配、不绘边框像素。列宽与单元格换行归
 * [TableLayoutPlanner]，页眉三段分配归 [PageHeaderPlanner]，文本级整表网格（行列解析、
 * 纵向合并、截断标记）归 `core/compute/TableGridLayout.kt`，整章图文混排切页归分页预算件，
 * 本件只在「表格行跨页断行与表头重复」这一专题上出决策数据。
 *
 * 〔单位口径〕格（一字身高 = 1 格），与同域排版件同口径，本件不做 px / dp / sp 换算；
 * 行高由上游度量端口回填，本件只做装页与换页决策。决策数据不可变，换页与拒绝均如实回报
 * 页数与行区间，不静默丢行、不静默降级。无法合法落位走封闭 sealed 分支，禁 `null` 兜底、
 * 禁默认值静默降级、禁空白态。
 *
 * 〔阈值集中〕行数上限、页数上限、浮点容差全部收在 [TablePageThresholds]，分支内不散落
 * 魔法数；取值依据见各常量 KDoc。
 */
object TablePageThresholds {

    /**
     * 行数上限：一张表数据行加表头行超过此行数视为规格越界，须上层拆表或放宽上限，不在
     * 内核里静默裁行。
     *
     * 锚点：规格切片 `docs/落文-规格切片/切片-09-阅读页竖排.md:7` 只给正文列宽与字号 /
     * 行距，无表格行数档；参照既有同域件 `core/src/main/java/io/legado/app/core/compute/
     * TableGridLayout.kt:34` `DEFAULT_MAX_ROWS = 200` 兜底，保持表格族行数上沿一致。
     */
    const val MAX_ROWS: Int = 200

    /**
     * 页数上限：一张表跨页数超过此值视为规格越界，须上层拆表或放宽上限；换页触及此限
     * 封闭拒绝，不在内核里静默并入末页。
     *
     * 兜底理由：`docs/落文-设计规格.md` 与规格切片均无表格跨页页数档；参照同域装订件
     * `core/src/main/java/io/legado/app/core/render/StitchBindingLayout.kt:52`
     * `MAX_QUIRES = 12`（帖 / 组册硬上限口径）取 12 页兜底，一页一条表格带，12 页以上
     * 须上层拆表。
     */
    const val MAX_PAGES: Int = 12

    /** 浮点比较容差：行高累计误差约 1e-6，留此容差避免「恰好装满」被误判为超页；与同域排版件同口径。 */
    const val HEIGHT_EPSILON: Float = 1e-6f
}

/**
 * 单行输入模型：行号、行高与是否表头行（不可变纯数据）。
 *
 * @property rowIndex 行下标，与输入行序一致，从 0 起；小于 0 属行号非法，走拒绝分支。
 * @property heightCells 本行占高（格，上游度量端口回填）；必须 > 0，非正走拒绝分支。
 * @property isHeader 是否表头行：`true` 为表头行，`false` 为数据行；表头行位于序列前段，
 *   换页时在新页按同高重复一遍。
 */
data class TablePageRow(
    val rowIndex: Int,
    val heightCells: Float,
    val isHeader: Boolean,
)

/**
 * 页高模型：页面可用高与当前已占高（不可变）；剩余高由 [remainingCells] 回算。
 *
 * @property availableCells 整页可用高（格）；必须 > 0，非正走拒绝分支。
 * @property occupiedCells 当前页已占高（格，含本页表头占高）；不得超过可用高。
 */
data class PageHeightModel(
    val availableCells: Float,
    val occupiedCells: Float,
) {
    /** 本页剩余可装高 = 可用高 − 已占高；调用方只在剩余高内续装数据行。 */
    val remainingCells: Float get() = availableCells - occupiedCells
}

/**
 * 单页行区间结果（不可变）：页序号、本行在输入行序中的起止下标、是否重复了表头与本页占高。
 *
 * @property pageIndex 页序号，从 0 起；换页依次递增。
 * @property startRowIndex 本页首个数据行下标（含），与输入行序一致；表头行不计入数据区间。
 * @property endRowExclusive 本页末个数据行下标（不含）；与 [startRowIndex] 相等表示本页
 *   只有表头、未落数据行。
 * @property headerRepeated 本页是否重复了表头：首页为原始表头记 `false`，后续换页新页
 *   重复表头记 `true`。
 * @property occupiedCells 本页已占高（格，含表头占高与本页数据行占高）。
 */
data class PageRowInterval(
    val pageIndex: Int,
    val startRowIndex: Int,
    val endRowExclusive: Int,
    val headerRepeated: Boolean,
    val occupiedCells: Float,
)

/** 拒绝原因码：输入几何 / 规模 / 表头结构非法，不补默认行高、不补默认行数、不静默裁行。 */
enum class TablePageRejectReason {
    /** 页面可用高非正（≤ 0）：无版心高可排，属几何非法而非可回退项。 */
    PAGE_HEIGHT_NOT_POSITIVE,

    /** 行号非法：行下标 < 0，序列定位无从推演，须上层回传 0 起连续行号。 */
    ROW_INDEX_INVALID,

    /** 行高非正（≤ 0）：占高测量口径非法，须上层回传 > 0 的行高。 */
    ROW_HEIGHT_NOT_POSITIVE,

    /** 单行（或表头合计）超整页高：任一行高 > 整页可用高，单页容不下，须上层拆行 / 放宽版心。 */
    ROW_TALLER_THAN_PAGE,

    /** 表头行数为 0（或越界）：没有可重复的表头行，须上层先解析出表头行再排。 */
    NO_HEADER_ROWS,

    /** 行数超上限：行数 > [TablePageThresholds.MAX_ROWS]，须上层拆表或放宽行数上限。 */
    ROW_LIMIT_EXCEEDED,

    /** 页数超上限：跨页数 > [TablePageThresholds.MAX_PAGES]，须上层拆表或放宽页数上限。 */
    PAGE_LIMIT_EXCEEDED,
}

/**
 * 表格跨页排布封闭状态集：三态互斥，覆盖「已分页 / 单页 / 拒绝」全部出口。
 */
sealed class TablePageState {

    /**
     * 已分页：装不下发生换页，表头在每页重复；携带页数、每页行区间与表头重复次数。
     *
     * @property pageCount 实际页数（≥ 2）；与 [intervals] 条数一致。
     * @property intervals 每页行区间，按页序排列；区间下标均回指输入行序。
     * @property headerRepeatCount 表头出现次数：首页原始表头 + 各换页新页重复表头，
     *   恒等于 [pageCount]。
     * @property totalRows 输入总行数（表头行 + 数据行，原样带回）。
     */
    data class Paged(
        val pageCount: Int,
        val intervals: List<PageRowInterval>,
        val headerRepeatCount: Int,
        val totalRows: Int,
    ) : TablePageState()

    /**
     * 单页：全部行容入一页，未发生换页；携带行数与本页占高。
     *
     * @property rowCount 本页落位总行数（表头行 + 数据行）。
     * @property rowIndices 本页落位行下标序列，与输入行序一致。
     * @property occupiedCells 本页已占高（格，含表头占高）。
     */
    data class SinglePage(
        val rowCount: Int,
        val rowIndices: List<Int>,
        val occupiedCells: Float,
    ) : TablePageState()

    /**
     * 拒绝：输入非法，携带原因码与实测取值；不补默认行高、不补默认行数、不静默降级。
     *
     * @property reason 拒绝原因（非空，回源到非法维度与实测取值；换页 / 拒绝均回报页数与行区间线索）。
     * @property reasonCode 拒绝原因码。
     */
    data class Rejected(
        val reason: String,
        val reasonCode: TablePageRejectReason,
    ) : TablePageState()
}

/** 状态机事件序列：按装页顺序记录观测与落定节点，供接线层追溯「为什么落这个态」。 */
sealed class TablePageEvent {

    /** 收到一张表的跨页排布请求。 */
    data class RowsReceived(
        val rows: List<TablePageRow>,
        val availableCells: Float,
        val headerRowCount: Int,
    ) : TablePageEvent()

    /** 输入已检视；[valid] 为 false 时随后落拒绝分支，[reason] 带回非法维度说明。 */
    data class ValidityChecked(val valid: Boolean, val reason: String?) : TablePageEvent()

    /** 一页装定：记录页序号、本页数据行区间与已占高。 */
    data class PageFilled(
        val interval: PageRowInterval,
    ) : TablePageEvent()

    /** 发生换页：上一页装不下，下一页起始重复表头；记录换页前后页号与重复表头行数。 */
    data class PageBroke(
        val fromPageIndex: Int,
        val nextPageIndex: Int,
        val repeatedHeaderRows: Int,
    ) : TablePageEvent()

    /** 排布结论落定，携带最终状态。 */
    data class DecisionRecorded(val state: TablePageState) : TablePageEvent()
}
