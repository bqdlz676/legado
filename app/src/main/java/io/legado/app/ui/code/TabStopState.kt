package io.legado.app.ui.code

/**
 * 制表位宽度 × 缩进层级换算阈值配置：制表宽度、列位上限、层级上限、制表宽度上限四处口径
 * 集中一处，散落在换算器里的魔法数一律视为缺陷；校验与测试共用同一口径。
 *
 * 为什么存在：编辑器接线层需要一份与平台绘制度量解耦的纯口径——给定缩进层级，算出该行
 * 行首应落在第几显示列；本件只定义配置、请求模型、sealed 状态、事件与阈值口径，层级到列位
 * 的换算在 [TabStopConverter]，边界状态全部进 sealed 分支，禁止 `null` 或默认空态兜底。
 *
 * 与同包既有件分工（W22 域区别）：
 * - `TabColumnState` / `TabColumnMapper`：逐码点把原文映射到显示列 / 可视行坐标，制表推进
 *   从当前列起算；本件以「缩进层级」为入参反推行首列位，不逐码点走原文，二者输入体裁不同。
 * - `CodeIndentState` / `CodeIndentMachine`：从一行行首空白反推字符数 / 显示列 / 层级；
 *   本件方向相反——层级已是输入，只做层级到列位的正算与越界闸，二者互不引用。
 * - `CodeFoldState`：行号 + 缩进层级的折叠区间分组；本件不识别块结构，只算单行行首列位。
 * - `CodeWrapState` / `CodeWrapper`：按空白断点贪心折行并输出折后文本；本件输出列位数值，
 *   不产出折后文本。
 * - `GutterWidthState` / `GutterWidthResolver`：行号栏槽位归属、位宽与续行对齐偏移；
 *   本件只管行首缩进列位，行号栏排布由后者消费。
 *
 * @property tabWidth 制表宽度（列）：一级缩进占几列；层级 `n` 的行首列位基线为 `n × tabWidth`。
 * @property maxColumns 列位上限（列，0 起编号）；换算列位超过此值按确定序夹取并打标记。
 * @property maxLevel 缩进层级上限（0 起）；层级超过此值落拒绝分支，不静默截断层级。
 * @property maxTabWidth 制表宽度上限；[tabWidth] 超过此值落拒绝分支。
 */
data class TabStopConfig(
    val tabWidth: Int,
    val maxColumns: Int,
    val maxLevel: Int,
    val maxTabWidth: Int,
) {

    companion object {

        /**
         * 默认制表宽度兜底值：4 列。
         *
         * 锚点（W21）：同包 `TabColumnState.kt:45`（`DEFAULT_TAB_WIDTH = 4`）与
         * `CodeWrapState.kt:35`（`tabStops = 4`）代码域制表档同口径；本件沿用同一档位，
         * 避免代码域出现两套制表宽度。规格后续给出编辑器制表档位时三处须同步。
         */
        const val DEFAULT_TAB_WIDTH: Int = 4

        /**
         * 默认列位上限兜底值：80 列。
         *
         * 锚点（W21）：同包 `TabColumnState.kt:53`（`DEFAULT_MAX_COLUMNS = 80`）与
         * `CodeWrapState.kt:34`（`maxColumns = 80`）每行宽同口径；本件行首列位上限与之
         * 对齐，行内正文超宽由折行域负责，本件只夹取行首基线列位。
         */
        const val DEFAULT_MAX_COLUMNS: Int = 80

        /**
         * 默认层级上限兜底值：32 级。
         *
         * 兜底理由（W21）：已 grep `docs/落文-规格切片/` 全部切片与 `docs/落文-设计规格.md`，
         * 关键词「嵌套层级 / indent level 上限」零命中编辑器条目；代码块常规嵌套深度远低于
         * 32 级，超过视为异常缩进输入，落显式拒绝分支而非静默截断层级。规格后续给出嵌套
         * 深度口径时同步本默认值。
         */
        const val DEFAULT_MAX_LEVEL: Int = 32

        /**
         * 默认制表宽度上限兜底值：16 列。
         *
         * 锚点（W21）：同包 `TabColumnState.kt:64`（`DEFAULT_MAX_TAB_WIDTH = 16`）制表档
         * 上限同口径；超过 16 列的制表档在常规代码编辑器中属异常配置，落显式拒绝分支。
         */
        const val DEFAULT_MAX_TAB_WIDTH: Int = 16

        /** 默认阈值配置：制表 4 列、列位上限 80、层级上限 32、制表宽度上限 16。 */
        val default: TabStopConfig = TabStopConfig(
            tabWidth = DEFAULT_TAB_WIDTH,
            maxColumns = DEFAULT_MAX_COLUMNS,
            maxLevel = DEFAULT_MAX_LEVEL,
            maxTabWidth = DEFAULT_MAX_TAB_WIDTH,
        )
    }
}

/**
 * 行首空白前缀推断风格：空前缀 / 软缩进空格 / 硬 Tab 三态互斥，不用 `null` 表示空前缀。
 *
 * 为什么进枚举：混用闸与多制表符闸只看前缀内空白类型；调用方按 `when` 穷尽判定，
 * 不会拿到一个含义不明的空对象。
 */
enum class TabStopPrefixStyle {

    /** 空前缀：该行无行首空白；层级 0 的常规态。 */
    EMPTY,

    /** 软缩进：前缀全部由半角空格组成。 */
    SOFT_SPACES,

    /** 硬 Tab：前缀由单个制表符组成（多个 Tab 已落拒绝分支，不进本态）。 */
    HARD_TAB,
}

/**
 * 一次层级到列位换算的输入：缩进层级 + 行首空白前缀 + 阈值配置。
 *
 * @property indentLevel 缩进层级（0 起整数）；负值 / 超上限落拒绝分支。
 * @property leadingPrefix 行首空白前缀（仅含半角空格与制表符）；用于混用与多制表符校验，
 *   列位基线仍由层级与制表宽度正算，不逐字符展开前缀。
 * @property config 阈值配置，缺省取 [TabStopConfig.default]。
 */
data class TabStopRequest(
    val indentLevel: Int,
    val leadingPrefix: String,
    val config: TabStopConfig = TabStopConfig.default,
)

/**
 * 制表位换算拒绝原因枚举：制表宽度非正 / 超上限、列位上限非正、层级上限非法、层级为负、
 * 层级超上限、混合空格与制表符、行内多制表符八类边界显式落分支，禁止静默裁剪、吞成合法
 * 列位或补默认层级。
 *
 * 为什么用枚举：拒绝类别必须进类型系统，接线层按类别分别提示或剔除；类别供 `when` 穷尽
 * 判定，可读细节走 [TabStopState.Rejected.detail]。
 */
enum class TabStopRejectReason {

    /** 制表宽度非正：[TabStopConfig.tabWidth] ≤ 0；档位方向无定义，拒绝而非钳成 1。 */
    TAB_WIDTH_NON_POSITIVE,

    /** 制表宽度超上限：[TabStopConfig.tabWidth] > [TabStopConfig.maxTabWidth]。 */
    TAB_WIDTH_OVER_LIMIT,

    /** 列位上限非正：[TabStopConfig.maxColumns] ≤ 0；行内容量无定义，拒绝而非钳成 1。 */
    COLUMN_LIMIT_NON_POSITIVE,

    /** 层级上限非法：[TabStopConfig.maxLevel] < 0；层级合法区间为空，拒绝而非钳成 0。 */
    LEVEL_LIMIT_INVALID,

    /** 缩进层级为负：[TabStopRequest.indentLevel] < 0；层级方向无定义，拒绝而非钳成 0。 */
    NEGATIVE_LEVEL,

    /** 层级超上限：[TabStopRequest.indentLevel] > [TabStopConfig.maxLevel]。 */
    LEVEL_OVER_LIMIT,

    /** 同一行首前缀混用空格与制表符；拒绝并带首个冲突下标，禁止静默取其一。 */
    MIXED_TAB_AND_SPACE,

    /** 行首前缀出现多个制表符；硬 Tab 一行一档，多 Tab 属畸形缩进，拒绝而非合并计数。 */
    MULTIPLE_TABS_IN_PREFIX,
}

/**
 * 制表位换算结果 sealed 接口：已换算 / 拒绝，两族互斥。
 *
 * 为什么用 sealed：边界状态必须进类型系统，调用方拿不到 `null` 或默认列位兜底；非法输入
 * 各走对应 [Rejected] 分支并带原因与可选触发下标，已换算族显式回报原始列位、夹取后列位
 * 与夹取标记，不静默置零。
 */
sealed interface TabStopState {

    /**
     * 已换算：输入通过全部校验，携带层级、原始列位、夹取后列位与前缀风格。
     *
     * @property indentLevel 本次换算使用的缩进层级。
     * @property rawColumn 未夹取列位：`indentLevel × tabWidth`，越上限时保留原值供对账。
     * @property column 落地位列位：[rawColumn] 未超 [TabStopConfig.maxColumns] 时等于
     *   `rawColumn`；超限时按确定序夹取到 `maxColumns`，并由 [clamped] 标记。
     * @property clamped 列位是否被上限夹取；`true` 时 [column] == `maxColumns`，
     *   [rawColumn] 仍为未夹取原值，禁止把夹取伪装成未越界。
     * @property prefixStyle 行首空白前缀推断风格；空前缀记 [TabStopPrefixStyle.EMPTY]。
     * @property config 本次换算使用的阈值配置。
     */
    data class Resolved(
        val indentLevel: Int,
        val rawColumn: Int,
        val column: Int,
        val clamped: Boolean,
        val prefixStyle: TabStopPrefixStyle,
        val config: TabStopConfig,
    ) : TabStopState

    /**
     * 拒绝：制表宽度非法 / 超上限、列位上限非正、层级上限非法、层级为负 / 超上限、混用、
     * 多制表符；不换算、不降级，交接线层报错或剔除。
     *
     * @property reason 拒绝类别，供 `when` 穷尽判定。
     * @property detail 可读细节（实际取值 / 成因），供接线层展示核对。
     * @property offendingIndex 触发拒绝的前缀下标；无前缀定位时为 -1。
     */
    data class Rejected(
        val reason: TabStopRejectReason,
        val detail: String,
        val offendingIndex: Int = -1,
    ) : TabStopState
}

/**
 * 制表位换算状态机事件：驱动 [TabStopMachine] 在 [TabStopState] 之间迁移。
 *
 * 为什么用事件 sealed：接线层只发事件、收 sealed 状态，不需要知道层级换算与夹取细节；
 * 事件类型穷尽后，机器迁移分支可被编译器检查覆盖。
 */
sealed interface TabStopEvent {

    /**
     * 请求换算：携带层级、行首前缀与阈值配置；机器按纯函数口径产出已换算列位或拒绝分支。
     *
     * @property request 换算请求（层级、前缀、配置）。
     */
    data class Resolve(val request: TabStopRequest) : TabStopEvent

    /** 复位：回到初始空态，清空上一轮换算结果。 */
    object Reset : TabStopEvent
}
