package io.legado.app.ui.code

/**
 * 代码块折行与行号状态机：纯 Kotlin 离线状态定义，不接 Compose 度量、不引平台控件。
 *
 * 为什么存在：编辑器接线层需要一份与平台文本引擎无关的折行结果（可视行数、续行缩进、
 * 行号位宽），以及一套显式的边界状态；本件只定义状态、事件与阈值口径，折行计算在
 * [CodeWrapper]，边界状态全部进 sealed 分支，禁止 `null` 或默认空态兜底。
 *
 * 与 WB07 分工：`CodeSegmenter` 管语法分词，本件只管按等宽列软折行与行号位宽，
 * 两者互不引用、可独立单测。
 */

/**
 * 折行阈值配置：所有数字常量集中在此，散落在折行器里的魔法数一律视为缺陷。
 *
 * @property maxColumns 每行等宽字符数上限；半角记 1 列、全角记 2 列。
 * @property tabStops 制表符展开档位：一个 `\t` 推进到下一个档位列（0 起算的倍数）。
 * @property indentColumns 每级缩进折算列数；续行缩进沿用原行前导空白折算出的列数。
 * @property maxGutterDigits 行号位宽上限（十进制位数）；可视行数位数超过此值落失败分支。
 */
data class WrapConfig(
    val maxColumns: Int,
    val tabStops: Int,
    val indentColumns: Int,
    val maxGutterDigits: Int,
) {

    companion object {
        /**
         * 默认配置。
         *
         * 兜底口径（规格切片未单列代码块每行宽 / 制表档位，W21 自报理由）：
         * - [maxColumns] = 80：等宽终端与代码展示惯例列宽；本件不入 UI 度量，列宽口径固定为字符列。
         * - [tabStops] = 4：Kotlin / Java 四空格缩进惯例；既有 `CodeView.kt:388-390`
         *   的制表档由外部 paint 度量注入、未固化档位数，本纯函数件取四空格兜底。
         * - [indentColumns] = 4：与制表档同口径，一级缩进折算四列。
         * - [maxGutterDigits] = 6：六位可覆盖 999_999 行；编辑器内联文本长度上限锚
         *   `app/src/main/java/io/legado/app/ui/widget/code/EditSafety.kt:9`
         *   （`MAX_INLINE_TEXT_LENGTH = 12_000`），可视行数不可能突破此量级。
         */
        val default: WrapConfig = WrapConfig(
            maxColumns = 80,
            tabStops = 4,
            indentColumns = 4,
            maxGutterDigits = 6,
        )
    }
}

/**
 * 一条折行后的可视行。
 *
 * @property lineNumber 可视行号，从 1 起算，与行号槽位一一对应。
 * @property text 本行文本；制表符已按档展开，行尾空白已裁除。
 * @property leadingIndent 本行起始缩进列数；续行沿用原行前导缩进。
 * @property isContinuation 是否为软折行产生的续行（首行为 false）。
 */
data class WrappedLine(
    val lineNumber: Int,
    val text: String,
    val leadingIndent: Int,
    val isContinuation: Boolean,
)

/**
 * 折行失败原因枚举：纯折行器遇到无法继续折行的畸形 / 越界输入时显式落分支，
 * 禁止把超宽、位宽溢出静默吞成普通结果。
 */
enum class WrapFailureReason {
    /** 行号位宽超过配置上限：可视行数的十进制位数大于 [WrapConfig.maxGutterDigits]。 */
    GUTTER_OVERFLOW,

    /** 阈值配置非法：列宽 / 档位 / 位宽上限不是正整数。 */
    INVALID_CONFIG,

    /** 内部不变量被破坏：折行结果与输入对账不一致，属防御性兜底分支。 */
    INTERNAL_INCONSISTENCY,
}

/**
 * 折行结果 sealed 接口：未折行 / 已折行 / 超宽拒绝 / 失败，四个分支各自带原因。
 *
 * 为什么用 sealed：边界状态必须进类型系统，调用方不能拿到 `null` 或默认空行兜底；
 * 每个分支都携带可读原因，便于接线层定位是哪一类输入被退回。
 */
sealed interface CodeWrapState {

    /**
     * 未折行：输入无需进入折行流程（空文本 / 复位态），原样保留并给出原因。
     *
     * @property source 原始文本（空态为空串）。
     * @property reason 未折行原因与口径。
     */
    data class NotWrapped(
        val source: String,
        val reason: String,
    ) : CodeWrapState

    /**
     * 已折行：`lines` 为有序可视行序列，行号从 1 连续编号。
     *
     * @property lines 折行后的可视行序列。
     * @property visualLineCount 可视行数，恒等于 `lines.size`。
     * @property gutterDigits 最大行号位宽（十进制位数），随行数变化：1–9 行为 1 位，
     *   10–99 行为 2 位，依此类推。
     * @property config 本次折行使用的阈值配置。
     */
    data class Wrapped(
        val lines: List<WrappedLine>,
        val visualLineCount: Int,
        val gutterDigits: Int,
        val config: WrapConfig,
    ) : CodeWrapState

    /**
     * 超宽拒绝：某一原文行存在无法在断点处拆开的超宽片段（或续行缩进本身超宽），
     * 继续折行会破坏列宽口径，整段退回并给出行号与宽度。
     *
     * @property lineIndex 触发拒绝的原文行号（1 起算）。
     * @property width 超宽片段的实际显示列数。
     * @property limit 配置的每行列数上限。
     * @property reason 拒绝原因与上限口径。
     */
    data class RejectedTooWide(
        val lineIndex: Int,
        val width: Int,
        val limit: Int,
        val reason: String,
    ) : CodeWrapState

    /**
     * 折行失败：配置非法 / 位宽溢出 / 内部对账不一致等无法继续处理的情况。
     *
     * @property reason 失败类别。
     * @property detail 可读细节（触发位置或数值），供接线层报错展示。
     */
    data class Failed(
        val reason: WrapFailureReason,
        val detail: String,
    ) : CodeWrapState
}

/**
 * 折行状态机事件：驱动 [CodeWrapMachine] 在 [CodeWrapState] 之间迁移。
 */
sealed interface WrapEvent {

    /**
     * 请求折行：携带原文与阈值配置；机器按纯函数口径产出下一状态。
     *
     * @property source 待折行原文。
     * @property config 折行阈值配置，缺省取 [WrapConfig.default]。
     */
    data class Wrap(
        val source: String,
        val config: WrapConfig = WrapConfig.default,
    ) : WrapEvent

    /** 复位：回到未折行空态，清空上一轮折行结果。 */
    object Reset : WrapEvent
}

/**
 * 折行状态机：纯函数迁移，不持有可变平台状态。
 *
 * 为什么存在：接线层（ViewModel / 编辑器壳）只发事件、收 sealed 状态，不需要知道
 * 折行算法细节；迁移规则固定为「复位 → 未折行」「折行请求 → [CodeWrapper] 计算结果」。
 */
object CodeWrapMachine {

    /** 初始状态：未折行空态。 */
    fun initial(): CodeWrapState =
        CodeWrapState.NotWrapped(source = "", reason = "初始态：尚未载入原文，未折行")

    /**
     * 按事件迁移到下一状态。
     *
     * @param state 当前状态（不被修改）。
     * @param event 触发事件。
     * @return 下一状态；[WrapEvent.Reset] 恒回到未折行空态。
     */
    fun reduce(state: CodeWrapState, event: WrapEvent): CodeWrapState = when (event) {
        is WrapEvent.Reset -> CodeWrapState.NotWrapped("", reason = "复位：上一轮折行结果已清空")
        is WrapEvent.Wrap -> CodeWrapper.wrap(event.source, event.config)
    }
}
