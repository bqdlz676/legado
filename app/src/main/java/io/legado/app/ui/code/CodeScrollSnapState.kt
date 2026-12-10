package io.legado.app.ui.code

/**
 * 代码块横向滚动吸附字符列位状态机：纯 Kotlin 离线状态定义，不接 View / Canvas / 绘制度量。
 *
 * 为什么存在：编辑器壳需要一个与平台文本引擎解耦的纯口径内核——给定当前横向滚动偏移、未缩放
 * 单列字符宽、缩放百分比与内容总宽，先按缩放因子重算有效列宽，再把偏移吸附到最近的整列边界；
 * 本件只定义配置、请求模型、sealed 状态、事件与阈值口径，吸附与夹取计算在
 * [CodeScrollSnapResolver]，边界状态全部进 sealed 分支，禁止 `null`、禁止默认值兜底、
 * 禁止静默降级。
 *
 * 语义边界（六类，逐条进类型系统）：
 * - 列宽为零或负：[CodeScrollSnapRejectReason.INVALID_COLUMN_WIDTH]，列宽方向无定义。
 * - 缩放因子为零（负值同支）：[CodeScrollSnapRejectReason.INVALID_ZOOM_PERCENT]，
 *   缩放后列宽无定义，拒绝而非钳成 100%。
 * - 偏移为负：[CodeScrollSnapRejectReason.NEGATIVE_OFFSET]，滚动方向无定义。
 * - 偏移超内容宽：不拒绝，按确定序夹取到内容宽边缘，结果上打
 *   [CodeScrollSnapState.Resolved.offsetClamped] 标记，原始偏移 [rawOffset] 保留可追溯。
 * - 内容宽为零（负值同支）：[CodeScrollSnapRejectReason.EMPTY_CONTENT_WIDTH]，无列可吸附。
 * - 吸附后越过末列：不拒绝，按确定序夹取到末列边界，结果上打
 *   [CodeScrollSnapState.Resolved.beyondLastColumn] 标记，原始列位 [rawIndex] 保留。
 *
 * 纯度口径：列宽、偏移、内容宽全部由入参传入；本件不读 `View`、不读 `Canvas`、不调用
 * `paint.measureText`；真实字形宽度由接线层度量端口回填（参照同包
 * `app/src/main/java/io/legado/app/ui/widget/code/CodeView.kt:387-391` 的外部度量注入口径）。
 *
 * 与既有件分工（W22 域区别）：
 * - 同包 `GutterWidthResolver` / `GutterWidthState`：按总行数位数 × 字符宽算行号栏宽与续行
 *   对齐起点；本件只算文本横向滚动偏移的列位吸附，不排行号栏、不算续行缩进。
 * - 同包 `TabStopConverter` / `TabStopState`：缩进层级正算行首制表位列位；本件方向相反——
 *   滚动偏移已是输入，只吸附到最近字符列，不反推行首层级、不识别前缀空白。
 * - `core/render/TableColumnWidthAllocator`：把总宽按各列字符数比例切分成一组列宽集；本件
 *   不分配列宽，只把既有列宽下的偏移映射到列序号，二者方向相反、互不引用。
 * - `ui/highlight/HighlightBlendCalculator`：图层透明度乘性叠算与色阶归并；与列位几何
 *   无关，本件不碰颜色与不透明度。
 */

/**
 * 横向吸附阈值配置：吸附容差占有效列宽的百分比集中一处，散落在解析器里的魔法数视为缺陷。
 *
 * @property tolerancePercent 吸附容差占有效列宽的百分比（0..100）：偏移与最近列边界距离
 *   不超过该比例时 [CodeScrollSnapState.Resolved.withinTolerance] 为 true；超出范围落
 *   [CodeScrollSnapRejectReason.INVALID_TOLERANCE_PERCENT]。
 */
data class CodeScrollSnapConfig(
    val tolerancePercent: Int,
) {

    companion object {

        /**
         * 默认缩放百分比兜底值：100（即因子 1.0，不缩放）。
         *
         * 兜底理由（W21）：已 grep 代码包与规格切片，无既有编辑器缩放因子常量可锚；100% 是
         * 恒等缩放的数学默认值，接线层拿到实际缩放档位后作为入参覆盖，本件不读取任何全局
         * 缩放状态。规格后续给出编辑器缩放档位时同步本默认值。
         */
        const val DEFAULT_ZOOM_PERCENT: Int = 100

        /**
         * 默认吸附容差兜底值：有效列宽的 25%。
         *
         * 兜底理由（W21）：规格切片只登记「松手吸附到最近离散刻度」的交互语义
         * （`docs/落文-规格切片/切片-27-国学宇宙观层.md:205`），未给代码编辑器吸附容差数值；
         * 最近列判定的中点边界是半列（50%），取 25% 预留回弹余量、不越过中点引入双档歧义。
         * 规格后续给出吸附容差口径时同步本默认值。
         */
        const val DEFAULT_TOLERANCE_PERCENT: Int = 25

        /** 默认配置：容差 25% 列宽。 */
        val default: CodeScrollSnapConfig = CodeScrollSnapConfig(
            tolerancePercent = DEFAULT_TOLERANCE_PERCENT,
        )
    }
}

/**
 * 一次横向吸附判定的输入：所有度量按同一抽象布局单位传入，本件不假定单位是 px / sp / 列。
 *
 * @property baseColumnWidth 未缩放单列字符宽度（布局单位）；必须 > 0。
 * @property zoomPercent 缩放百分比，100 = 不缩放；必须 > 0，0 与负值落拒绝分支。
 * @property scrollOffset 当前横向滚动偏移（布局单位）；必须 ≥ 0，超内容宽按确定序夹取。
 * @property contentWidth 内容总宽（布局单位）；必须 > 0，0 与负值落拒绝分支。
 * @property config 吸附阈值配置，缺省取 [CodeScrollSnapConfig.default]。
 */
data class CodeScrollSnapRequest(
    val baseColumnWidth: Int,
    val zoomPercent: Int,
    val scrollOffset: Int,
    val contentWidth: Int,
    val config: CodeScrollSnapConfig = CodeScrollSnapConfig.default,
)

/**
 * 横向吸附拒绝原因枚举：列宽非正、缩放因子非正、偏移为负、内容宽非正、容差越界、缩放后有效
 * 列宽仍非正六类边界显式落分支，禁止静默置零、补默认列宽或降级成普通吸附结果。
 *
 * 为什么用枚举：拒绝类别必须进类型系统，接线层按类别分别提示或剔除；类别供 `when` 穷尽
 * 判定，可读细节走 [CodeScrollSnapState.Rejected.detail]。
 */
enum class CodeScrollSnapRejectReason {

    /** 列宽非正：[CodeScrollSnapRequest.baseColumnWidth] ≤ 0；列宽方向无定义。 */
    INVALID_COLUMN_WIDTH,

    /** 缩放因子非正：[CodeScrollSnapRequest.zoomPercent] ≤ 0；零因子与负因子同支拒绝。 */
    INVALID_ZOOM_PERCENT,

    /** 偏移为负：[CodeScrollSnapRequest.scrollOffset] < 0；滚动方向无定义。 */
    NEGATIVE_OFFSET,

    /** 内容宽非正：[CodeScrollSnapRequest.contentWidth] ≤ 0；无列可吸附，拒绝而非钳成 0。 */
    EMPTY_CONTENT_WIDTH,

    /** 容差越界：[CodeScrollSnapConfig.tolerancePercent] < 0 或 > 100。 */
    INVALID_TOLERANCE_PERCENT,

    /** 缩放后有效列宽非正：基准列宽与缩放因子均为正，但整数折算后有效列宽 ≤ 0，属于派生守卫。 */
    EFFECTIVE_WIDTH_NON_POSITIVE,
}

/**
 * 横向吸附结果 sealed 接口：已解析 / 拒绝，两族互斥。
 *
 * 为什么用 sealed：边界状态必须进类型系统，调用方拿不到 `null` 或默认偏移兜底；非法输入各走
 * 对应 [Rejected] 分支并带原因与取值细节，已解析族显式回报原始偏移、原始列位、夹取后列位与
 * 夹取标记，不静默把夹取伪装成未越界。
 */
sealed interface CodeScrollSnapState {

    /**
     * 已解析：输入通过全部边界校验，有效列宽、吸附列位与落点偏移已按固定口径算出。
     *
     * @property baseColumnWidth 本次解析使用的未缩放基准列宽。
     * @property zoomPercent 本次解析使用的缩放百分比。
     * @property effColumnWidth 缩放后有效列宽 = `baseColumnWidth × zoomPercent ÷ 100`（向下取整）。
     * @property rawOffset 未夹取输入偏移；超内容宽时保留原值供对账。
     * @property offsetClamped 输入偏移是否曾被内容宽夹取；`true` 时参与吸附的偏移等于
     *   内容宽边缘，[rawOffset] 仍为未夹取原值。
     * @property contentWidth 本次解析使用的内容总宽。
     * @property lastColumn 末列序号（0 起）= `contentWidth ÷ effColumnWidth`（向下取整）。
     * @property rawIndex 未夹取吸附列序号：最近整列的四舍五入结果，超末列时保留原值。
     * @property columnIndex 落位列序号：[rawIndex] 未超 [lastColumn] 时等于 `rawIndex`；
     *   超限时按确定序夹取到 `lastColumn`。
     * @property beyondLastColumn 吸附列位是否曾越过末列；`true` 时 [columnIndex] ==
     *   [lastColumn]，[rawIndex] 仍为未夹取原值。
     * @property snappedOffset 吸附落点偏移 = `columnIndex × effColumnWidth`。
     * @property distanceToBoundary 吸附前偏移到落点边界的距离（布局单位，非负）。
     * @property withinTolerance 距离是否落在容差内；`true` 表示偏移已贴近列边界。
     * @property tolerancePercent 本次解析使用的容差百分比。
     */
    data class Resolved(
        val baseColumnWidth: Int,
        val zoomPercent: Int,
        val effColumnWidth: Int,
        val rawOffset: Int,
        val offsetClamped: Boolean,
        val contentWidth: Int,
        val lastColumn: Int,
        val rawIndex: Int,
        val columnIndex: Int,
        val beyondLastColumn: Boolean,
        val snappedOffset: Int,
        val distanceToBoundary: Int,
        val withinTolerance: Boolean,
        val tolerancePercent: Int,
    ) : CodeScrollSnapState

    /**
     * 拒绝：六类非法输入之一；不吸附、不降级，交接线层报错或剔除。
     *
     * @property reason 拒绝类别，供 `when` 穷尽判定。
     * @property detail 可读细节（实际取值 / 成因），供接线层展示核对。
     * @property offendingValue 触发拒绝的输入数值；无单值定位时为 -1。
     */
    data class Rejected(
        val reason: CodeScrollSnapRejectReason,
        val detail: String,
        val offendingValue: Int = -1,
    ) : CodeScrollSnapState
}

/**
 * 横向吸附状态机事件：驱动 [CodeScrollSnapMachine] 在 [CodeScrollSnapState] 之间迁移。
 *
 * 为什么用事件 sealed：接线层只发事件、收 sealed 状态，不需要知道列宽重算、列位吸附与夹取
 * 细节；事件类型穷尽后，机器迁移分支可被编译器检查覆盖。
 */
sealed interface CodeScrollSnapEvent {

    /**
     * 请求吸附判定：携带完整请求；机器按纯函数口径产出已解析列位或拒绝分支。
     *
     * @property request 横向吸附请求。
     */
    data class Resolve(val request: CodeScrollSnapRequest) : CodeScrollSnapEvent

    /** 复位：回到初始空态，清空上一轮解析结果。 */
    object Reset : CodeScrollSnapEvent
}

/**
 * 横向吸附状态机：纯函数迁移，不持有可变平台状态。
 *
 * 为什么存在：接线层（ViewModel / 编辑器壳）只发事件、收 sealed 状态，不需要知道列宽重算与
 * 吸附夹取细节；迁移规则固定为「复位 → 初始空态」「解析请求 → [CodeScrollSnapResolver]
 * 计算结果」。
 */
object CodeScrollSnapMachine {

    /** 初始状态：偏移 0、列位 0、落点 0、有效列宽 0，夹取标记全 false，容差取默认值。 */
    fun initial(): CodeScrollSnapState = CodeScrollSnapState.Resolved(
        baseColumnWidth = 0,
        zoomPercent = CodeScrollSnapConfig.DEFAULT_ZOOM_PERCENT,
        effColumnWidth = 0,
        rawOffset = 0,
        offsetClamped = false,
        contentWidth = 0,
        lastColumn = 0,
        rawIndex = 0,
        columnIndex = 0,
        beyondLastColumn = false,
        snappedOffset = 0,
        distanceToBoundary = 0,
        withinTolerance = false,
        tolerancePercent = CodeScrollSnapConfig.DEFAULT_TOLERANCE_PERCENT,
    )

    /**
     * 按事件迁移到下一状态；纯函数，不修改入参状态。
     *
     * @param state 当前状态（不被修改）。
     * @param event 触发事件。
     * @return 下一状态；[CodeScrollSnapEvent.Reset] 恒回到初始空态。
     */
    fun reduce(state: CodeScrollSnapState, event: CodeScrollSnapEvent): CodeScrollSnapState =
        when (event) {
            is CodeScrollSnapEvent.Reset -> initial()
            is CodeScrollSnapEvent.Resolve -> CodeScrollSnapResolver.resolve(event.request)
        }
}
