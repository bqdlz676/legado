package io.legado.app.ui.code

/**
 * 代码编辑区行号栏与断点标记状态机：纯 Kotlin 离线状态定义，不接 Compose 度量、不引平台控件。
 *
 * 为什么存在：编辑器接线层需要一份与平台文本引擎无关的行号栏排布结果——每个视觉行归属到哪一
 * 条逻辑行、续行是否重复显示行号、每条逻辑行聚合到哪一类标记（断点 / 命中 / 错误），以及一套
 * 显式的边界状态；本件只定义视觉行模型、标记模型、sealed 状态、事件与阈值口径，聚合与排布
 * 计算在 [CodeGutterPlanner]，边界状态全部进 sealed 分支，禁止 `null` 或默认空态兜底。
 *
 * 与 WB24 `CodeWrapState` / `CodeWrapper` 分工：后者管原文如何软折行、续行缩进多少列；本件
 * 只管折行之后行号栏一侧的「视觉行归属 + 标记按行聚合」，两者互不引用、可独立单测。
 */

/**
 * 行号栏阈值配置：所有数字常量集中在此，散落在规划器里的魔法数一律视为缺陷。
 *
 * @property minGutterDigits 行号栏最小位宽（十进制位数地板）；最大逻辑行号位数不足此值时按此值取宽。
 * @property maxMarkers 原始标记条数上限；输入标记数超过此值整段拒绝，不静默裁剪、不丢弃越界标记。
 */
data class GutterConfig(
    val minGutterDigits: Int,
    val maxMarkers: Int,
) {

    companion object {

        /** 默认最小位宽兜底值：三位数覆盖到 999 行，避免短文件行号栏宽度忽宽忽窄。 */
        const val DEFAULT_MIN_GUTTER_DIGITS: Int = 3

        /** 默认标记上限兜底值：单文件 1024 条标记，覆盖常见调试场景并拦截批量脏数据。 */
        const val DEFAULT_MAX_MARKERS: Int = 1_024

        /**
         * 默认配置。
         *
         * 兜底口径（W21：规格切片与设计规格均未单列代码编辑器行号栏位宽 / 标记条数上限，已 grep
         * `docs/落文-规格切片/` 与 `docs/落文-设计规格.md`，无编辑器行号 / 断点条目，W21 自报理由）：
         * - [minGutterDigits] = 3：代码编辑器通行行号槽至少三位数；短文件位数不足时槽位不收缩，
         *   避免折行后行号栏反复跳宽。
         * - [maxMarkers] = 1_024：编辑器内联文本长度上限锚
         *   `app/src/main/java/io/legado/app/ui/widget/code/EditSafety.kt:9`
         *   （`MAX_INLINE_TEXT_LENGTH = 12_000`），逻辑行数受此量级约束；1024 条标记远高于单次
         *   调试会话的断点 / 命中 / 错误存量，超过即视为异常批量输入，走显式拒绝分支。
         * 规格后续给出编辑器行号栏口径时，本默认值须同步一处。
         */
        val default: GutterConfig = GutterConfig(
            minGutterDigits = DEFAULT_MIN_GUTTER_DIGITS,
            maxMarkers = DEFAULT_MAX_MARKERS,
        )
    }
}

/**
 * 标记类型：同一逻辑行叠合多类标记时按 [rank] 从小到大取一类，rank 越小越优先显示。
 *
 * 为什么用枚举：类型优先序必须进类型系统，接线层按 `when` 穷尽判定；与自由文本类型名互补。
 */
enum class GutterMarkerType(val rank: Int) {

    /** 错误：编译 / 解析报错落点，同位置最高优先，压住断点与命中。 */
    ERROR(rank = 0),

    /** 断点：调试会话中用户打的断点，优先于命中标记。 */
    BREAKPOINT(rank = 1),

    /** 命中：检索命中 / 当前执行行等位置标记，同位置最下层，被错误 / 断点盖住。 */
    HIT(rank = 2),
}

/**
 * 一条待排布的原始标记（不可变纯数据；规划器只读它，不就地改字段）。
 *
 * @property lineNumber 归属逻辑行号（1 起算）；越界由规划器显式拒绝，不在本模型内裁剪。
 * @property type 标记类型（断点 / 命中 / 错误）。
 */
data class GutterMarker(
    val lineNumber: Int,
    val type: GutterMarkerType,
)

/**
 * 一条折行后的视觉行：行号栏按视觉行逐槽排布，续行槽位不重复显示逻辑行号。
 *
 * @property logicalLine 归属逻辑行号（1 起算）；同一逻辑行折出多条视觉行时各行同值。
 * @property isContinuation 是否为软折行产生的续行（首行为 false，续行为 true）。
 * @property wrapIndex 折行序号：逻辑行首行为 0，续行从 1 递增；非法序号由规划器显式拒绝。
 */
data class GutterRow(
    val logicalLine: Int,
    val isContinuation: Boolean,
    val wrapIndex: Int,
) {

    /**
     * 本槽位要显示的逻辑行号；续行为 `null`（续行不重复显示行号），首行显示所属逻辑行号。
     */
    val displayLineNumber: Int?
        get() = if (isContinuation) null else logicalLine
}

/**
 * 行号栏拒绝原因枚举：纯规划器遇到非法 / 越界输入时显式落分支，禁止把负行数、非法折行序号、
 * 越界行号、超量标记静默吞成普通结果。
 */
enum class GutterRejectReason {

    /** 总行数非法：逻辑总行数为负（0 行属合法空态，不在此分支）。 */
    NEGATIVE_LINE_COUNT,

    /** 折行序号非法：续行序号 < 1、非续行序号 ≠ 0、视觉行归属行号越界，或行序未稳定升序。 */
    ILLEGAL_WRAP_INDEX,

    /** 标记行号越界：标记行号 < 1 或大于总行数；越界标记不静默丢弃，整段退回。 */
    MARKER_OUT_OF_BOUNDS,

    /** 标记超上限：原始标记条数超过 [GutterConfig.maxMarkers]。 */
    MARKER_LIMIT_EXCEEDED,

    /** 阈值配置非法：最小位宽 < 1，或标记上限为负。 */
    INVALID_CONFIG,
}

/**
 * 行号栏排布结果 sealed 接口：已布局（携带位宽与每逻辑行聚合标记）/ 无标记（仅行号）/ 拒绝。
 *
 * 为什么用 sealed：边界状态必须进类型系统，调用方不能拿到 `null` 或默认空槽兜底；每个分支
 * 都携带可读原因，便于接线层定位是哪一类输入被退回。
 */
sealed interface CodeGutterState {

    /**
     * 已布局：视觉行序列与按行聚合的标记集均合法，`markers` 按逻辑行号稳定升序。
     *
     * @property gutterDigits 行号栏位宽（十进制位数），取「总行数位数」与 [GutterConfig.minGutterDigits] 较大值。
     * @property rows 视觉行序列，按逻辑行号、折行序号稳定升序；续行槽位 `displayLineNumber` 为 null。
     * @property markers 聚合后的按行标记表：键为逻辑行号，值为该行胜出的标记；同类型重复折叠，
     *   跨类型按 [GutterMarkerType.rank] 取优先序最高者。
     * @property config 本次排布使用的阈值配置。
     */
    data class LaidOut(
        val gutterDigits: Int,
        val rows: List<GutterRow>,
        val markers: Map<Int, GutterMarker>,
        val config: GutterConfig,
    ) : CodeGutterState

    /**
     * 无标记：视觉行序列合法但标记集为空，行号栏只显示行号槽，不画标记。
     *
     * @property gutterDigits 行号栏位宽（十进制位数）。
     * @property rows 视觉行序列，按逻辑行号、折行序号稳定升序。
     * @property config 本次排布使用的阈值配置。
     */
    data class NoMarkers(
        val gutterDigits: Int,
        val rows: List<GutterRow>,
        val config: GutterConfig,
    ) : CodeGutterState

    /**
     * 拒绝：总行数非法 / 折行序号非法 / 标记越界 / 标记超上限 / 配置非法；不排布、不降级，交接线层报错。
     *
     * @property reason 拒绝类别，供 `when` 穷尽判定。
     * @property detail 可读细节（触发位置或数值），供接线层展示核对。
     * @property offendingLine 触发拒绝的逻辑行号（1 起算）；无行定位时为 null。
     */
    data class Rejected(
        val reason: GutterRejectReason,
        val detail: String,
        val offendingLine: Int? = null,
    ) : CodeGutterState
}

/**
 * 行号栏状态机事件：驱动 [CodeGutterMachine] 在 [CodeGutterState] 之间迁移。
 */
sealed interface GutterEvent {

    /**
     * 请求排布：携带总行数、视觉行序列、原始标记集与阈值配置；机器按纯函数口径产出下一状态。
     *
     * @property totalLines 逻辑总行数（0 为合法空态，负数落拒绝分支）。
     * @property rows 视觉行序列（折行归属结果由折行域产出，本件只做归属与序号校验）。
     * @property markers 原始标记列表；同类型重复与跨类型叠合在规划器内按优先序聚合。
     * @property config 行号栏阈值配置，缺省取 [GutterConfig.default]。
     */
    data class Plan(
        val totalLines: Int,
        val rows: List<GutterRow>,
        val markers: List<GutterMarker>,
        val config: GutterConfig = GutterConfig.default,
    ) : GutterEvent

    /** 复位：回到无标记空态，清空上一轮排布结果。 */
    object Reset : GutterEvent
}

/**
 * 行号栏状态机：纯函数迁移，不持有可变平台状态。
 *
 * 为什么存在：接线层（ViewModel / 编辑器壳）只发事件、收 sealed 状态，不需要知道位宽计算与
 * 标记聚合细节；迁移规则固定为「复位 → 无标记空态」「排布请求 → [CodeGutterPlanner] 计算结果」。
 */
object CodeGutterMachine {

    /** 初始状态：无标记空态，位宽取默认配置的最小位数。 */
    fun initial(): CodeGutterState = CodeGutterState.NoMarkers(
        gutterDigits = GutterConfig.default.minGutterDigits,
        rows = emptyList(),
        config = GutterConfig.default,
    )

    /**
     * 按事件迁移到下一状态；纯函数，不修改入参状态。
     *
     * @param state 当前状态（不被修改）。
     * @param event 触发事件。
     * @return 下一状态；[GutterEvent.Reset] 恒回到无标记空态。
     */
    fun reduce(state: CodeGutterState, event: GutterEvent): CodeGutterState = when (event) {
        is GutterEvent.Reset -> initial()
        is GutterEvent.Plan -> CodeGutterPlanner.plan(
            totalLines = event.totalLines,
            rows = event.rows,
            markers = event.markers,
            config = event.config,
        )
    }
}
