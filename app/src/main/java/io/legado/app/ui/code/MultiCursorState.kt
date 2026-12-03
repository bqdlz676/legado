package io.legado.app.ui.code

/**
 * 多光标选区状态机类型层：纯 Kotlin 离线模型，不接编辑器控件、不引平台文本引擎。
 *
 * 为什么存在：编辑器壳在「查找全部 / 列选择 / 多光标粘贴」等场景会同时持有多条字符偏移
 * 选区；接线层需要一份与平台文本引擎无关的口径——多条选区是否合法、相交或相接的区间是否
 * 合并成一个、合并后按什么序输出、合并了几次，以及一套显式边界状态。本件只定义选区模型、
 * sealed 状态、事件与阈值口径；合法性校验与合并计算在 [MultiCursorMerger]，边界状态全部
 * 进 sealed 分支，禁止 `null` 或默认空态兜底。
 *
 * 与同包既有件分工（W22）：[CodeGutterPlanner] 管折行后行号栏的标记按行聚合，粒度是
 * 逻辑行号；[CodeIndentMachine] 管单行行首空白换算列数；本件管字符偏移区间的合法性与
 * 区间合并，三者粒度、单位、决策对象均不同，互不引用、可独立单测。
 */

/**
 * 一条选区区间：0 起字符偏移的半开区间 `[start, end)`。
 *
 * 为什么用起止对而非单行号：多光标落点可能跨字符、跨行，区间必须同时表达起点与止点；
 * `start == end` 为零宽光标（无选中字符的落点），属合法输入，不按倒置拒绝。
 *
 * @property start 起点偏移（含）；必须 ≥ 0。
 * @property end 止点偏移（不含）；必须 ≤ 文档长度，且 `start ≤ end`。
 */
data class TextSelection(
    val start: Int,
    val end: Int,
)

/**
 * 选区拒绝原因枚举：非法 / 越界 / 超量 / 文档长度为负四类边界显式落分支，禁止静默裁剪、
 * 丢弃越界选区或吞成合法结果。
 *
 * 为什么用枚举：拒绝类别必须进类型系统，接线层（ViewModel / 编辑器壳）按类别分别提示或
 * 剔除；与自由文本细节互补——类别供 `when` 穷尽判定，细节供人读。
 */
enum class SelectionRejectReason {

    /** 起止倒置：`start > end`；选区方向必须从左到右，禁止把倒序区间静默交换。 */
    REVERSED,

    /** 越界：起点 < 0、止点 > 文档长度，或文档长度超过 [MultiCursorLimits.maxTextLength]。 */
    OUT_OF_BOUNDS,

    /** 选区超上限：输入选区条数超过 [MultiCursorLimits.maxSelections]；整段拒绝，不裁剪尾部。 */
    SELECTION_LIMIT_EXCEEDED,

    /** 文本长度为负：作为基准的文档长度 < 0；长度闸先于选区逐条校验。 */
    NEGATIVE_TEXT_LENGTH,
}

/**
 * 多光标选区结果 sealed 接口：已合并 / 无需合并 / 拒绝，三族互斥。
 *
 * 为什么用 sealed：边界状态必须进类型系统，调用方拿不到 `null` 或默认空集兜底；非法输入
 * 各走对应 [Rejected] 分支并带原因与可选触发选区，合并次数在已合并族显式回报、不静默置零。
 */
sealed interface MultiCursorState {

    /**
     * 已合并：存在相交或相接的选区被并成一个；`selections` 为合并后的稳定升序区间集。
     *
     * @property selections 合并后的选区列表，按起点升序、同起点按止点升序；组间互不相交也不相接。
     * @property mergeCount 合并次数：每并入一个既有组记一次，等于「输入条数 − 输出条数」，≥ 1。
     */
    data class Merged(
        val selections: List<TextSelection>,
        val mergeCount: Int,
    ) : MultiCursorState

    /**
     * 无需合并：零条 / 一条 / 多条互不相交且不相接的合法选区，原样稳定升序回显，未发生合并。
     *
     * 任务书称此族为「单选区（无需合并）」；多条彼此独立的选区同样落此族，避免零条或多条
     * 被迫塞进单字段分支。
     *
     * @property selections 原样回显的合法选区列表，按起点升序、同起点按止点升序。
     */
    data class Unmerged(
        val selections: List<TextSelection>,
    ) : MultiCursorState

    /**
     * 拒绝：起止倒置 / 越界 / 选区超上限 / 文档长度为负；不合并、不降级，交接线层报错或剔除。
     *
     * @property reason 拒绝类别，供 `when` 穷尽判定。
     * @property detail 可读细节（实际取值 / 成因），供接线层展示核对。
     * @property offendingSelection 触发拒绝的原始选区；文档长度类拒绝无选区时为 null。
     */
    data class Rejected(
        val reason: SelectionRejectReason,
        val detail: String,
        val offendingSelection: TextSelection? = null,
    ) : MultiCursorState
}

/**
 * 选区阈值配置：选区条数上限与文档长度上限两处口径集中一处，散落在合并器里的魔法数
 * 一律视为缺陷；校验与测试共用同一口径。
 *
 * @property maxSelections 输入选区条数上限；超过整段拒绝，不静默裁剪。
 * @property maxTextLength 允许作为基准的文档长度上限；超过按越界拒绝。
 */
data class MultiCursorLimits(
    val maxSelections: Int,
    val maxTextLength: Int,
) {

    companion object {

        /**
         * 默认选区条数上限兜底值：128 条。
         *
         * 兜底理由（W21）：已 grep `docs/落文-规格切片/` 全部切片与 `docs/落文-设计规格.md`，
         * 无代码编辑器多光标 / 选区条数条目；128 覆盖单次会话内数十个查找命中落标与列选择
         * 多光标的存量，超出视为异常批量输入，走显式拒绝分支。规格后续给出口径时同步本默认值。
         */
        const val DEFAULT_MAX_SELECTIONS: Int = 128

        /**
         * 默认文档长度上限兜底值：12_000 字符。
         *
         * 锚点（W21）：`app/src/main/java/io/legado/app/ui/widget/code/EditSafety.kt:9`
         * （`MAX_INLINE_TEXT_LENGTH = 12_000`），内联可编辑文本长度同档；本件不重复定义
         * 整文长度口径，仅作为选区偏移基准长度的上限闸。
         */
        const val DEFAULT_MAX_TEXT_LENGTH: Int = 12_000

        /** 默认阈值配置：条数 [DEFAULT_MAX_SELECTIONS]、长度 [DEFAULT_MAX_TEXT_LENGTH]。 */
        val default: MultiCursorLimits = MultiCursorLimits(
            maxSelections = DEFAULT_MAX_SELECTIONS,
            maxTextLength = DEFAULT_MAX_TEXT_LENGTH,
        )
    }
}

/**
 * 多光标选区状态机事件：驱动 [MultiCursorMachine] 在 [MultiCursorState] 之间迁移。
 *
 * 为什么用事件 sealed：接线层只发事件、收 sealed 状态，不需要知道区间合并规则细节；
 * 事件类型穷尽后，机器迁移分支可被编译器检查覆盖。
 */
sealed interface MultiCursorEvent {

    /**
     * 请求合并：携带原始选区集、基准文档长度与阈值配置；机器按纯函数口径产出下一状态。
     *
     * @property selections 原始选区列表（顺序不限，输出序由合并器固定）。
     * @property textLength 基准文档长度（字符数）；负数落 [SelectionRejectReason.NEGATIVE_TEXT_LENGTH]。
     * @property limits 阈值配置，缺省取 [MultiCursorLimits.default]。
     */
    data class Coalesce(
        val selections: List<TextSelection>,
        val textLength: Int,
        val limits: MultiCursorLimits = MultiCursorLimits.default,
    ) : MultiCursorEvent

    /** 复位：回到无需合并空态，清空上一轮合并结果。 */
    object Reset : MultiCursorEvent
}

/**
 * 多光标选区状态机：纯函数迁移，不持有可变平台状态。
 *
 * 为什么存在：接线层（ViewModel / 编辑器壳）只发事件、收 sealed 状态，不需要知道偏移校验与
 * 区间合并细节；迁移规则固定为「复位 → 空无需合并态」「合并请求 → [MultiCursorMerger] 计算结果」。
 */
object MultiCursorMachine {

    /** 初始状态：无需合并空态，尚未处理任何选区。 */
    fun initial(): MultiCursorState = MultiCursorState.Unmerged(emptyList())

    /**
     * 按事件迁移到下一状态；纯函数，不修改入参状态。
     *
     * @param state 当前状态（不被修改）。
     * @param event 触发事件。
     * @return 下一状态；[MultiCursorEvent.Reset] 恒回到空无需合并态。
     */
    fun reduce(state: MultiCursorState, event: MultiCursorEvent): MultiCursorState =
        when (event) {
            is MultiCursorEvent.Reset -> initial()
            is MultiCursorEvent.Coalesce -> MultiCursorMerger.coalesce(
                selections = event.selections,
                textLength = event.textLength,
                limits = event.limits,
            )
        }
}
