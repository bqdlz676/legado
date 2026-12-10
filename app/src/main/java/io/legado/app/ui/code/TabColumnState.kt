package io.legado.app.ui.code

/**
 * 制表符列号映射阈值配置：制表宽度、每行列宽上限、是否软换行与三处硬上限口径集中一处，
 * 散落在映射器里的魔法数一律视为缺陷；校验与测试共用同一口径。
 *
 * 为什么存在：编辑器接线层需要一份与平台绘制度量解耦的「每个码点落在第几列、第几可视行」
 * 纯口径配置；本件只定义配置、映射结果模型、sealed 状态、事件与阈值口径，逐码点列号计算在
 * [TabColumnMapper]，边界状态全部进 sealed 分支，禁止 `null` 或默认空态兜底。
 *
 * 与同包既有件分工（W22 域区别）：
 * - `CodeWrapState` / `CodeWrapper`：按空白断点贪心折行，输出折后可视行文本与续行缩进；
 *   本件输出逐码点的显示列 / 可视行号坐标，不产出折后文本，二者互不引用。
 * - `CodeGutterState` / `CodeGutterPlanner`：折行之后行号栏一侧的视觉行归属与标记聚合；
 *   本件只管字符到列 / 行坐标的映射，行号栏排布由后者消费。
 * - `CodeFoldState` / `CodeFolder`：按缩进层级算可折叠区间；本件不识别块结构，只做平面坐标映射。
 *
 * @property tabWidth 制表宽度（列）：一个 `\t` 推进到下一个 `tabWidth` 倍数的档位列。
 * @property maxColumns 每行列宽上限（列，0 起编号）；软换行在列宽上限处断行。
 * @property softWrap 是否软换行；`false` 时超宽不断行，列号在行内继续累加，可视行等于逻辑行。
 * @property maxTabWidth 制表宽度上限；[tabWidth] 超过此值落拒绝分支。
 * @property maxTextLength 文本硬上限（码点数）；超过即整段拒绝，不逐码点继续映射。
 * @property maxVisualLines 可视行数上限；软换行后可视行数超过此值整段拒绝，不裁剪尾部行。
 */
data class TabColumnConfig(
    val tabWidth: Int,
    val maxColumns: Int,
    val softWrap: Boolean,
    val maxTabWidth: Int,
    val maxTextLength: Int,
    val maxVisualLines: Int,
) {

    companion object {

        /**
         * 默认制表宽度兜底值：4 列。
         *
         * 兜底理由（W21）：已 grep `docs/落文-规格切片/` 全部切片与 `docs/落文-设计规格.md`，
         * 关键词「制表 / tab width / 缩进档位」零命中编辑器条目；`app/src/main/java/io/legado/app/ui/
         * widget/code/CodeView.kt:387-391` 的制表档由外部 paint 度量注入（`measureText("m")`
         * 乘档位数），未固化档位数。本纯函数件取 Kotlin / Java 四空格缩进惯例，与同包
         * `CodeWrapState.kt:36` 的 `tabStops = 4` 同口径；规格后续给出编辑器制表档位时同步本默认值。
         */
        const val DEFAULT_TAB_WIDTH: Int = 4

        /**
         * 默认每行列宽上限兜底值：80 列。
         *
         * 兜底理由（W21）：规格切片未单列代码编辑器每行宽；80 列为等宽终端与代码展示通行列宽，
         * 与同包 `CodeWrapState.kt:43` 的 `maxColumns = 80` 同口径，避免代码域出现两套列宽上限。
         */
        const val DEFAULT_MAX_COLUMNS: Int = 80

        /** 默认软换行开关：开启，超宽在列宽上限处断行。 */
        const val DEFAULT_SOFT_WRAP: Boolean = true

        /**
         * 默认制表宽度上限兜底值：16 列。
         *
         * 兜底理由（W21）：规格未登记制表档上限；超过 16 列的制表档在常规代码编辑器中属异常配置，
         * 落显式拒绝分支而非静默钳位。规格后续给出制表档口径时同步本默认值。
         */
        const val DEFAULT_MAX_TAB_WIDTH: Int = 16

        /**
         * 默认文本硬上限：12_000 码点。
         *
         * 锚点（W21）：`app/src/main/java/io/legado/app/ui/widget/code/EditSafety.kt:9`
         * （`MAX_INLINE_TEXT_LENGTH = 12_000`）编辑器内联文本长度闸；本件服务同一内联编辑体裁，
         * 沿用同量级。`core/src/main/java/io/legado/app/core/lang/TextNormalizer.kt:59`
         * （`MAX_INPUT_LENGTH = 2_000_000`）是 core 整书归一化的超长闸，体裁为全量正文而非内联
         * 编辑器缓冲，本件不沿用；若后续编辑器缓冲口径上调，两处须同步核对。
         */
        const val DEFAULT_MAX_TEXT_LENGTH: Int = 12_000

        /**
         * 默认可视行数上限兜底值：12_000 行。
         *
         * 兜底理由（W21）：每条可视行至少承载一个码点，可视行数不可能超过码点数，故与
         * [DEFAULT_MAX_TEXT_LENGTH] 同量级；规格未单列折行后可视行数闸，超出视为异常批量输入，
         * 走显式拒绝分支。
         */
        const val DEFAULT_MAX_VISUAL_LINES: Int = 12_000

        /** 默认阈值配置：制表 4 列、每行 80 列、软换行开启、制表上限 16、文本 12_000、可视行 12_000。 */
        val default: TabColumnConfig = TabColumnConfig(
            tabWidth = DEFAULT_TAB_WIDTH,
            maxColumns = DEFAULT_MAX_COLUMNS,
            softWrap = DEFAULT_SOFT_WRAP,
            maxTabWidth = DEFAULT_MAX_TAB_WIDTH,
            maxTextLength = DEFAULT_MAX_TEXT_LENGTH,
            maxVisualLines = DEFAULT_MAX_VISUAL_LINES,
        )
    }
}

/**
 * 一个码点在编辑区中的显示坐标：所属可视行号 + 行内显示列号。
 *
 * 为什么存在：列号映射的最小输出单元必须按码点对齐——代理对（两个 `Char` 组成一个码点）与
 * 组合字符不能被拆成两条坐标；行号栏 / 选区高亮 / 行列换算等接线层按码点下标回查本坐标表。
 *
 * @property codePoint 该坐标对应的 Unicode 码点（`String` 内代理对不拆）。
 * @property displayColumn 行内显示列号（0 起）；宽字符占 2 列，组合附加字符占 0 列。
 * @property visualLine 软换行后的可视行号（0 起，连续编号）；`softWrap = false` 时等于逻辑行号。
 */
data class TabColumnCell(
    val codePoint: Int,
    val displayColumn: Int,
    val visualLine: Int,
)

/**
 * 一次映射的完整结果：逐码点坐标序列、最大列、可视行数与逻辑行数。
 *
 * @property cells 逐码点坐标序列，按原文阅读顺序稳定排列；换行符不占坐标单元，仅推进行号。
 * @property maxColumn 全部坐标中的最大显示列号（0 起）；空映射为 0。
 * @property visualLineCount 软换行后总可视行数（0 起编号的行数，恒 ≥ 1）。
 * @property logicalLineCount 原文逻辑行数（按 `\n` 切分，无换行时为 1）。
 * @property config 本次映射使用的阈值配置。
 */
data class TabColumnMapping(
    val cells: List<TabColumnCell>,
    val maxColumn: Int,
    val visualLineCount: Int,
    val logicalLineCount: Int,
    val config: TabColumnConfig,
)

/**
 * 制表列号映射拒绝原因枚举：制表宽度非法 / 超上限、空文本、文本超硬上限、列宽上限非正、
 * 可视行数超上限六类边界显式落分支，禁止静默裁剪、吞成合法映射表或补默认坐标。
 *
 * 为什么用枚举：拒绝类别必须进类型系统，接线层按类别分别提示或剔除；类别供 `when` 穷尽判定，
 * 可读细节走 [TabColumnState.Rejected.detail]。
 */
enum class TabColumnRejectReason {

    /** 制表宽度非正：[TabColumnConfig.tabWidth] ≤ 0；档位方向无定义，拒绝而非钳成 1。 */
    TAB_WIDTH_NON_POSITIVE,

    /** 制表宽度超上限：[TabColumnConfig.tabWidth] > [TabColumnConfig.maxTabWidth]。 */
    TAB_WIDTH_OVER_LIMIT,

    /** 文本为空：输入串长度为 0；空串不产出坐标表，不进映射态。 */
    EMPTY_TEXT,

    /** 文本超硬上限：码点数超过 [TabColumnConfig.maxTextLength]；整段拒绝，不逐码点继续。 */
    TEXT_OVER_LENGTH_LIMIT,

    /** 列宽上限非正：[TabColumnConfig.maxColumns] ≤ 0；行内容量无定义，拒绝而非钳成 1。 */
    COLUMN_LIMIT_NON_POSITIVE,

    /** 可视行数超上限：软换行后可视行数超过 [TabColumnConfig.maxVisualLines]；整段拒绝，不裁剪尾部行。 */
    VISUAL_LINE_LIMIT_EXCEEDED,
}

/**
 * 制表列号映射结果 sealed 接口：已映射 / 拒绝，两族互斥。
 *
 * 为什么用 sealed：边界状态必须进类型系统，调用方拿不到 `null` 或默认空坐标表兜底；非法输入各走
 * 对应 [Rejected] 分支并带原因与可选触发码点，已映射族显式回报坐标表与最大列，不静默置零。
 */
sealed interface TabColumnState {

    /**
     * 已映射：输入通过全部校验，携带坐标表、最大列与所用配置。
     *
     * @property mapping 逐码点坐标表与行数汇总。
     * @property maxColumn 最大显示列号（0 起），等于 [TabColumnMapping.maxColumn]，便于接线层
     *   不取内层即可判列宽峰值。
     * @property config 本次映射使用的阈值配置。
     */
    data class Mapped(
        val mapping: TabColumnMapping,
        val maxColumn: Int,
        val config: TabColumnConfig,
    ) : TabColumnState

    /**
     * 拒绝：制表宽度非法 / 超上限 / 空文本 / 文本超硬上限 / 列宽上限非正 / 可视行数超上限；
     * 不映射、不降级，交接线层报错或剔除。
     *
     * @property reason 拒绝类别，供 `when` 穷尽判定。
     * @property detail 可读细节（实际取值 / 成因），供接线层展示核对。
     * @property offendingCodePoint 触发拒绝的码点；无码点定位时为 null。
     */
    data class Rejected(
        val reason: TabColumnRejectReason,
        val detail: String,
        val offendingCodePoint: Int? = null,
    ) : TabColumnState
}

/**
 * 制表列号映射状态机事件：驱动 [TabColumnMachine] 在 [TabColumnState] 之间迁移。
 *
 * 为什么用事件 sealed：接线层只发事件、收 sealed 状态，不需要知道制表位推进与软换行细节；
 * 事件类型穷尽后，机器迁移分支可被编译器检查覆盖。
 */
sealed interface TabColumnEvent {

    /**
     * 请求映射：携带原文与阈值配置；机器按纯函数口径产出已映射坐标表或拒绝分支。
     *
     * @property source 待映射原文；换行符参与行号推进但不占坐标单元。
     * @property config 阈值配置，缺省取 [TabColumnConfig.default]。
     */
    data class MapRequest(
        val source: String,
        val config: TabColumnConfig = TabColumnConfig.default,
    ) : TabColumnEvent

    /** 复位：回到已映射空态，清空上一轮坐标表。 */
    object Reset : TabColumnEvent
}

/**
 * 制表列号映射状态机：纯函数迁移，不持有可变平台状态。
 *
 * 为什么存在：接线层（ViewModel / 编辑器壳）只发事件、收 sealed 状态，不需要知道制表位推进、
 * 宽字符量列与软换行断行细节；迁移规则固定为「复位 → 已映射空态」「映射请求 →
 * [TabColumnMapper.map] 结果」。
 */
object TabColumnMachine {

    /** 初始状态：已映射空态，坐标表为空、最大列 0。 */
    fun initial(): TabColumnState = TabColumnState.Mapped(
        mapping = TabColumnMapping(
            cells = emptyList(),
            maxColumn = 0,
            visualLineCount = 0,
            logicalLineCount = 0,
            config = TabColumnConfig.default,
        ),
        maxColumn = 0,
        config = TabColumnConfig.default,
    )

    /**
     * 按事件迁移到下一状态；纯函数，不修改入参状态。
     *
     * @param state 当前状态（不被修改）。
     * @param event 触发事件。
     * @return 下一状态；[TabColumnEvent.Reset] 恒回到已映射空态。
     */
    fun reduce(state: TabColumnState, event: TabColumnEvent): TabColumnState =
        when (event) {
            is TabColumnEvent.Reset -> initial()
            is TabColumnEvent.MapRequest -> TabColumnMapper.map(event.source, event.config)
        }
}
