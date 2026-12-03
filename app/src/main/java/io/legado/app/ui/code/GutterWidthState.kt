package io.legado.app.ui.code

/**
 * 行号栏宽度与折行对齐状态机：纯 Kotlin 离线状态定义，不接 Compose 度量、不引平台控件。
 *
 * 为什么存在：编辑器接线层需要一份与平台文本引擎、绘制度量解耦的纯口径内核——先按总行数
 * 位数算出行号栏位宽，再乘以单行号字符单元宽度得到栏宽布局单位，最后给出折行续行文本的
 * 对齐起点；本件只定义请求模型、sealed 状态、事件与阈值口径，宽度与对齐计算在
 * [GutterWidthResolver]，边界状态全部进 sealed 分支，禁止 `null`、禁止默认值兜底、
 * 禁止静默降级。
 *
 * 语义边界（六类，逐条进类型系统）：
 * - 总行数为零：合法空态 [GutterWidthState.Empty]，位宽取配置地板，不出拒绝分支；负行数才拒绝。
 * - 字符宽非正（≤ 0）：[GutterWidthRejectReason.INVALID_CHAR_WIDTH]，栏宽与偏移无定义。
 * - 位数超上限：原始位数超过配置上限时**夹取**到上限位数，并在结果上标记 `digitsClamped`，
 *   原始位数 `rawDigits` 保留可追溯；不拒绝、不丢行。
 * - 折行续行缩进为负：[GutterWidthRejectReason.NEGATIVE_CONTINUATION_INDENT]。
 * - 列宽小于字符宽：[GutterWidthRejectReason.COLUMN_WIDTH_SMALLER_THAN_CHAR]，一个行号
 *   字符都放不下，整段退回；列宽恰等于字符宽放行。
 * - 行号与折行同时超界：同一视觉行行号越界且折行序号非法，落
 *   [GutterWidthRejectReason.ROW_AND_WRAP_OUT_OF_BOUNDS]；只越其一走各自单支。
 *
 * 与同包既有件分工（W22 域区别）：[CodeGutterPlanner] / [CodeGutterState] 管折行后视觉行
 * 归属与标记按行聚合，本件只算栏宽与续行对齐，不管折叠区间、不管制表位列映射、不管折后文本。
 */

/**
 * 行号栏宽度阈值配置：位宽地板与位数上限集中一处，散落在解析器里的魔法数一律视为缺陷。
 *
 * @property minDigits 位宽地板（十进制位数）：总行数位数不足此值时按此值取宽。
 * @property maxDigits 位数上限：原始位数超过此值时夹取到上限，不拒绝、不裁剪行号。
 */
data class GutterWidthConfig(
    val minDigits: Int,
    val maxDigits: Int,
) {

    companion object {

        /**
         * 最小位宽兜底值：三位数。
         *
         * 锚定（W21）：`app/src/main/java/io/legado/app/ui/code/CodeGutterState.kt:29`
         * （`DEFAULT_MIN_GUTTER_DIGITS = 3`），同一代码域行号槽地板口径，避免出现两套位数地板。
         */
        const val DEFAULT_MIN_DIGITS: Int = 3

        /**
         * 位数上限兜底值：六位，覆盖到 999_999 行。
         *
         * 锚定（W21）：`app/src/main/java/io/legado/app/ui/code/CodeWrapState.kt:38-46`
         * （`maxGutterDigits = 6`），同一代码域行号位宽上限口径；本件超限策略为夹取而非拒绝，
         * 上限数值沿用既有件。
         */
        const val DEFAULT_MAX_DIGITS: Int = 6

        /** 默认配置：地板三位、上限六位。 */
        val default: GutterWidthConfig = GutterWidthConfig(
            minDigits = DEFAULT_MIN_DIGITS,
            maxDigits = DEFAULT_MAX_DIGITS,
        )
    }
}

/**
 * 一条待对齐校验的视觉行：行号栏宽度解析只校验行号归属与折行序号合法性，不重排行序列。
 *
 * @property lineNumber 归属逻辑行号（1 起算）；越界由解析器显式拒绝，不在本模型内裁剪。
 * @property isContinuation 是否为软折行产生的续行（首行为 false，续行为 true）。
 * @property wrapIndex 折行序号：逻辑行首行为 0，续行从 1 递增；非法序号由解析器显式拒绝。
 */
data class GutterWidthRow(
    val lineNumber: Int,
    val isContinuation: Boolean,
    val wrapIndex: Int,
)

/**
 * 行号栏宽度解析请求：所有度量输入按同一抽象布局单位传入，本件不假定单位是 px / sp / 列。
 *
 * @property totalLines 逻辑总行数（0 为合法空态，负数落拒绝分支）。
 * @property charWidth 单行号字符的单元宽度（与列宽同一布局单位）；必须 > 0。
 * @property gutterColumnWidth 行号栏可用列宽（同一布局单位）；必须 ≥ [charWidth]。
 * @property continuationIndent 折行续行缩进列数；必须 ≥ 0，续行文本从栏宽边缘再退进此缩进。
 * @property rows 视觉行序列；行号归属与折行序号合法性由解析器校验，行序稳定升序不在本件职责内。
 * @property config 位宽阈值配置，缺省取 [GutterWidthConfig.default]。
 */
data class GutterWidthRequest(
    val totalLines: Int,
    val charWidth: Int,
    val gutterColumnWidth: Int,
    val continuationIndent: Int,
    val rows: List<GutterWidthRow>,
    val config: GutterWidthConfig = GutterWidthConfig.default,
)

/**
 * 行号栏宽度拒绝原因枚举：解析器遇到非法 / 越界输入时显式落分支，禁止把非正字符宽、负缩进、
 * 栏宽不足、双重越界静默吞成普通结果。
 */
enum class GutterWidthRejectReason {

    /** 总行数非法：逻辑总行数为负；0 行属合法空态，不在此分支。 */
    NEGATIVE_LINE_COUNT,

    /** 字符宽非正：[GutterWidthRequest.charWidth] ≤ 0，栏宽与对齐偏移无定义。 */
    INVALID_CHAR_WIDTH,

    /** 续行缩进为负：[GutterWidthRequest.continuationIndent] < 0。 */
    NEGATIVE_CONTINUATION_INDENT,

    /** 栏宽不足：[GutterWidthRequest.gutterColumnWidth] < [GutterWidthRequest.charWidth]，一个行号字符都放不下。 */
    COLUMN_WIDTH_SMALLER_THAN_CHAR,

    /** 行号越界：视觉行归属行号 < 1 或大于总行数；折行序号本身合法。 */
    ROW_OUT_OF_BOUNDS,

    /** 折行序号非法：首行序号 ≠ 0、续行序号 < 1，或续行前缺少同一逻辑行首行；行号本身合法。 */
    ILLEGAL_WRAP_INDEX,

    /** 行号与折行同时超界：同一视觉行既行号越界又折行序号非法，细节里同时带两类数值。 */
    ROW_AND_WRAP_OUT_OF_BOUNDS,

    /** 阈值配置非法：位宽地板 < 1，或上限小于地板。 */
    INVALID_CONFIG,
}

/**
 * 行号栏宽度结果 sealed 接口：已解析 / 空态 / 拒绝，三态互斥。
 *
 * 为什么用 sealed：边界状态必须进类型系统，调用方不能拿到 `null` 或默认空栏宽兜底；每个分支
 * 都携带可读原因，便于接线层定位是哪一类输入被退回。
 */
sealed interface GutterWidthState {

    /**
     * 已解析：输入全部通过边界校验，栏宽与续行对齐起点已按固定口径算出。
     *
     * @property totalLines 逻辑总行数。
     * @property rows 视觉行序列（原样回传，不重排）。
     * @property rawDigits 总行数的原始十进制位数（未经地板 / 上限夹取），供追溯位宽为何被夹取。
     * @property digits 落地位宽（位数）：先抬到 [GutterWidthConfig.minDigits] 地板，再压到
     *   [GutterWidthConfig.maxDigits] 上限。
     * @property digitsClamped 原始位数是否曾被上限夹取；`rawDigits > maxDigits` 时为 true。
     * @property charWidth 本次解析使用的单行号字符单元宽度。
     * @property gutterWidthUnits 行号栏宽度布局单位 = `digits * charWidth`。
     * @property continuationIndent 本次解析使用的续行缩进列数。
     * @property continuationOffsetUnits 续行文本对齐起点 = `gutterWidthUnits + continuationIndent * charWidth`。
     * @property config 本次解析使用的阈值配置。
     */
    data class Resolved(
        val totalLines: Int,
        val rows: List<GutterWidthRow>,
        val rawDigits: Int,
        val digits: Int,
        val digitsClamped: Boolean,
        val charWidth: Int,
        val gutterWidthUnits: Int,
        val continuationIndent: Int,
        val continuationOffsetUnits: Int,
        val config: GutterWidthConfig,
    ) : GutterWidthState

    /**
     * 空态：总行数为 0，无视觉行可排布；位宽仍取配置地板，栏宽按地板位数 × 字符宽给出。
     *
     * @property totalLines 恒为 0。
     * @property digits 位宽（位数），取配置地板。
     * @property charWidth 本次空态校验通过的字符单元宽度。
     * @property gutterWidthUnits 空态栏宽 = `digits * charWidth`；续行偏移在空态无意义，不携带。
     * @property config 本次解析使用的阈值配置。
     */
    data class Empty(
        val totalLines: Int,
        val digits: Int,
        val charWidth: Int,
        val gutterWidthUnits: Int,
        val config: GutterWidthConfig,
    ) : GutterWidthState

    /**
     * 拒绝：六类非法输入之一；不排布、不降级，交接线层报错。
     *
     * @property reason 拒绝类别，供 `when` 穷尽判定。
     * @property detail 可读细节（触发位置或数值），供接线层展示核对。
     * @property offendingLine 触发拒绝的逻辑行号（1 起算）；无行定位时为 null。
     */
    data class Rejected(
        val reason: GutterWidthRejectReason,
        val detail: String,
        val offendingLine: Int? = null,
    ) : GutterWidthState
}

/**
 * 行号栏宽度状态机事件：驱动 [GutterWidthMachine] 在 [GutterWidthState] 之间迁移。
 */
sealed interface GutterWidthEvent {

    /**
     * 请求解析：携带完整请求；机器按纯函数口径产出下一状态。
     *
     * @property request 行号栏宽度与对齐请求。
     */
    data class Resolve(val request: GutterWidthRequest) : GutterWidthEvent

    /** 复位：回到空态，清空上一轮解析结果。 */
    object Reset : GutterWidthEvent
}

/**
 * 行号栏宽度状态机：纯函数迁移，不持有可变平台状态。
 *
 * 为什么存在：接线层（ViewModel / 编辑器壳）只发事件、收 sealed 状态，不需要知道位数换算与
 * 栏宽对齐细节；迁移规则固定为「复位 → 空态」「解析请求 → [GutterWidthResolver] 计算结果」。
 */
object GutterWidthMachine {

    /** 初始状态：空态，位宽取默认配置地板，栏宽与字符宽留零占位。 */
    fun initial(): GutterWidthState = GutterWidthState.Empty(
        totalLines = 0,
        digits = GutterWidthConfig.default.minDigits,
        charWidth = 0,
        gutterWidthUnits = 0,
        config = GutterWidthConfig.default,
    )

    /**
     * 按事件迁移到下一状态；纯函数，不修改入参状态。
     *
     * @param state 当前状态（不被修改）。
     * @param event 触发事件。
     * @return 下一状态；[GutterWidthEvent.Reset] 恒回到空态。
     */
    fun reduce(state: GutterWidthState, event: GutterWidthEvent): GutterWidthState = when (event) {
        is GutterWidthEvent.Reset -> initial()
        is GutterWidthEvent.Resolve -> GutterWidthResolver.resolve(event.request)
    }
}
