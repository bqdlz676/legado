package io.legado.app.ui.code

/**
 * 编辑器行首缩进风格：软缩进（空格逐级排齐）/ 硬 Tab（按制表位推进到下一档）。
 *
 * 为什么存在：编辑器缩进裁决必须先分清「空格」与「Tab」两条换算路径，二者列数算法不同；
 * 风格进枚举而非布尔串参，避免调用方传 `useSoftTabs = false` 这类反向口径。
 */
enum class IndentStyle {

    /** 软缩进：行首以空格排齐，每空格占 1 显示列，逐级按 [CodeIndentConfig.softIndentSpaces] 成档。 */
    SOFT_SPACES,

    /** 硬 Tab：行首以 `\t` 推进，按 [CodeIndentConfig.tabDisplayWidth] 整除到下一制表位。 */
    HARD_TAB,
}

/**
 * 缩进裁决拒绝原因枚举：边界显式落分支，禁止静默取其一、猜默认缩进或吞成合法行。
 *
 * 为什么用枚举：拒绝类别必须进类型系统，接线层（ViewModel / 编辑器壳）按类别分别展示
 * 或剔除；与自由文本原因互补——类别供 `when` 穷尽判定，细节供人读。
 */
enum class IndentRejectReason {

    /** 配置宽度不在允许集内：软缩进档 ∉ {2,4,8}，或 Tab 显示宽 ∉ {4,8}。 */
    WIDTH_NOT_ALLOWED,

    /** 同一行行首混用 Tab 与空格；拒绝时携带首个冲突列（行首空白内 0 起字符下标）。 */
    MIXED_TAB_AND_SPACE,

    /** 行首出现非法空白字符（全角空格 / 不间断空格 / 换页 / 纵向制表符等）；携带列与字符。 */
    ILLEGAL_LEADING_CHARACTER,

    /** 配置风格与行首实际空白类型不匹配（非法配置组合）：声明软缩进却出现 Tab，或反之。 */
    STYLE_MISMATCH,
}

/**
 * 编辑器缩进裁决 sealed 状态：已应用配置 / 行首缩进量 / 拒绝，三态互斥。
 *
 * 为什么用 sealed：边界状态必须进类型系统，调用方拿不到 `null` 或默认缩进兜底；
 * 非法宽度、混用、非法字符、风格不匹配各走对应 [Rejected] 分支并带原因与可选冲突列。
 * 本件只裁决「行首空白 → 字符数 / 显示列数」的决策数据，不碰绘制、不碰词法高亮。
 */
sealed interface CodeIndentState {

    /**
     * 已应用：配置通过宽度允许集校验，携带生效配置，供后续逐行裁决复用。
     *
     * @property config 已生效的缩进配置（已校验合法）。
     */
    data class Applied(
        val config: CodeIndentConfig,
    ) : CodeIndentState

    /**
     * 行首缩进量：行首空白已按配置换算为字符数与显示列数。
     *
     * @property leadingChars 行首空白字符数（空格数或 Tab 数；不计行内与末尾空白）。
     * @property displayColumns 显示列数：软缩进每空格 1 列；硬 Tab 按制表位整除推进。
     * @property leadingStyle 行首实际空白类型（空格 / Tab）；零缩进记配置风格。
     * @property indentLevel 缩进层级：软缩进 = 空格数 ÷ 软缩进档（向下取整）；硬 Tab = Tab 个数。
     */
    data class LineIndent(
        val leadingChars: Int,
        val displayColumns: Int,
        val leadingStyle: IndentStyle,
        val indentLevel: Int,
    ) : CodeIndentState

    /**
     * 拒绝：宽度非法 / 混用 / 非法字符 / 风格不匹配；不换算、不降级，交接线层报错或剔除。
     *
     * @property reason 拒绝类别，供 `when` 穷尽判定。
     * @property detail 可读细节（实际取值 / 非法字符 / 成因），供接线层展示核对。
     * @property conflictColumn 首个冲突列（行首空白内 0 起字符下标）；无列定位时为 null。
     */
    data class Rejected(
        val reason: IndentRejectReason,
        val detail: String,
        val conflictColumn: Int? = null,
    ) : CodeIndentState
}

/**
 * 缩进裁决状态机事件：驱动 [CodeIndentMachine] 在 [CodeIndentState] 之间迁移。
 *
 * 为什么用事件 sealed：接线层只发事件、收 sealed 状态，不需要知道换算规则细节；
 * 事件类型穷尽后，机器迁移分支可被编译器检查覆盖。
 */
sealed interface CodeIndentEvent {

    /**
     * 应用配置：先过宽度允许集校验，合法落 [CodeIndentState.Applied]，非法落
     * [CodeIndentState.Rejected]（[IndentRejectReason.WIDTH_NOT_ALLOWED]）。
     *
     * @property config 待生效的缩进配置。
     */
    data class ApplyConfig(
        val config: CodeIndentConfig,
    ) : CodeIndentEvent

    /**
     * 裁决一行：按当前已应用配置（无已应用态时取默认配置）换算行首缩进量。
     *
     * @property line 待裁决的整行原文；末尾空白不计入行首缩进。
     */
    data class AnalyzeLine(
        val line: String,
    ) : CodeIndentEvent

    /** 复位：回到默认配置已应用态，清空上一轮裁决结果。 */
    object Reset : CodeIndentEvent
}

/**
 * 编辑器缩进配置（不可变纯数据；裁决函数只读它）。
 *
 * 为什么存在：软缩进档、硬 Tab 显示宽度、缩进风格三处口径集中一处，散落在裁决器里的
 * 魔法数一律视为缺陷；允许集常量挂在伴生对象，校验与测试共用同一口径。
 *
 * @property style 缩进风格（软空格 / 硬 Tab）。
 * @property softIndentSpaces 软缩进每级空格数；允许集 [ALLOWED_SOFT_INDENT_SPACES]。
 * @property tabDisplayWidth 硬 Tab 显示宽度（列）；允许集 [ALLOWED_TAB_DISPLAY_WIDTHS]。
 */
data class CodeIndentConfig(
    val style: IndentStyle,
    val softIndentSpaces: Int,
    val tabDisplayWidth: Int,
) {

    companion object {

        /** 允许的软缩进档（每级空格数）；2 / 4 / 8 为代码编辑器通行档位。 */
        val ALLOWED_SOFT_INDENT_SPACES: List<Int> = listOf(2, 4, 8)

        /** 允许的硬 Tab 显示宽度（列）；4 / 8 为通行制表位档。 */
        val ALLOWED_TAB_DISPLAY_WIDTHS: List<Int> = listOf(4, 8)

        /**
         * 默认配置：软缩进 4 空格、Tab 显示宽 4、风格软缩进。
         *
         * 兜底理由（W21）：规格切片未单列代码编辑器缩进档 / Tab 显示宽度口径（已 grep
         * `docs/落文-规格切片/` 与 `docs/落文-规矩总纲.md`，无编辑器缩进条目）；4 空格是
         * Kotlin / Java / JS 生态主流软缩进默认档，Tab 宽 4 与之同档便于混排对账。
         * 规格后续给出编辑器缩进口径时，本默认值须同步一处。
         */
        val default: CodeIndentConfig = CodeIndentConfig(
            style = IndentStyle.SOFT_SPACES,
            softIndentSpaces = 4,
            tabDisplayWidth = 4,
        )
    }
}
