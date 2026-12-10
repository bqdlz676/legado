package io.legado.app.ui.code

/**
 * 一条代码搜索命中：定位到某文件内的行列落点，并附带行内片段供结果列表预览。
 *
 * 为什么存在：查找全部（find all）的命中必须同时携带文件路径、行号、列号与片段四元组，
 * 跨文件分组与跳转定位都以它为最小单位；字段全部不可变，分组与跳转纯函数只读它。
 *
 * @property filePath 命中所在文件路径（相对或绝对由接线层定；空白落拒绝分支）。
 * @property line 命中行号（1 起）；≤ 0 落 [SearchRejectReason.NON_POSITIVE_LINE]。
 * @property column 命中列号（1 起）；≤ 0 落 [SearchRejectReason.NON_POSITIVE_COLUMN]。
 * @property snippet 行内片段文本；长度超过 [CodeSearchLimits.maxSnippetLength] 落拒绝分支。
 */
data class SearchHit(
    val filePath: String,
    val line: Int,
    val column: Int,
    val snippet: String,
)

/**
 * 搜索命中拒绝原因枚举：空集 / 路径空白 / 行号非正 / 列号非正 / 超上限 / 片段超长六类边界
 * 显式落分支，禁止静默丢弃命中、裁剪尾部或吞成合法分组结果。
 *
 * 为什么用枚举：拒绝类别必须进类型系统，接线层（ViewModel / 编辑器壳）按类别分别提示；
 * 类别供 `when` 穷尽判定，自由文本细节供人读。
 */
enum class SearchRejectReason {

    /** 命中集为空：输入命中列表零条；无可分组对象，整段拒绝。 */
    EMPTY_HITS,

    /** 文件路径空白：路径为空白串或纯空白；无定位归属，禁止归进无名组。 */
    BLANK_FILE_PATH,

    /** 行号非正：行号 < 1；行号 1 起，0 / 负值不参与排序与跳转。 */
    NON_POSITIVE_LINE,

    /** 列号非正：列号 < 1；列号 1 起，0 / 负值不参与排序与跳转。 */
    NON_POSITIVE_COLUMN,

    /** 命中数超上限：条数超过 [CodeSearchLimits.maxHits]；整段拒绝，不静默裁剪尾部。 */
    HIT_LIMIT_EXCEEDED,

    /** 片段超长：任一片段长度超过 [CodeSearchLimits.maxSnippetLength]；不截断、整段拒绝。 */
    SNIPPET_TOO_LONG,
}

/**
 * 边界边：当前落点处于命中序列的首条或末条。
 *
 * 为什么单独成枚举：边界状态必须说清「顶到哪一头」，与尝试方向互补——方向是用户按了上一条
 * 还是下一条，边是序列头还是序列尾，二者组合才能区分「首条再上一条」与「末条再下一条」。
 */
enum class BoundaryEdge {

    /** 序列首条（文件序第一组第一行）。 */
    FIRST,

    /** 序列末条（文件序最后一组最后一行）。 */
    LAST,
}

/**
 * 导航方向：用户触发上一条还是下一条跳转。
 */
enum class NavDirection {

    /** 上一条：向命中序列头部方向移动。 */
    PREVIOUS,

    /** 下一条：向命中序列尾部方向移动。 */
    NEXT,
}

/**
 * 一个文件内的命中组：同文件路径的全部命中，组内按行号升序、同行按列号升序。
 *
 * 为什么用组对象而非裸 map 项：结果列表与跳转定位都要按文件成列展示，组须同时带出文件路径
 * 与组内命中序列；组内序列由分组器固定排序，调用方不再二次排序。
 *
 * @property filePath 组归属文件路径（已校验非空白）。
 * @property hits 组内命中序列，行号升序、同行列号升序。
 */
data class SearchHitGroup(
    val filePath: String,
    val hits: List<SearchHit>,
) {

    /** 组内命中条数。 */
    val count: Int get() = hits.size
}

/**
 * 代码搜索结果分组状态机 sealed 接口：已分组 / 已跳转 / 已在边界 / 拒绝，四族互斥。
 *
 * 为什么用 sealed：边界状态必须进类型系统，调用方拿不到 `null` 或默认空组兜底；空集、非法
 * 落点、超上限、片段超长各走对应 [Rejected] 分支并带原因；顶到头 / 尾走 [Boundary] 分支
 * 并带边与方向，不环绕回卷。本件只定义模型、状态、事件与阈值；分组与跳转计算在
 * [CodeSearchGrouper]。
 */
sealed interface CodeSearchState {

    /**
     * 已分组：命中集通过全部校验，按文件路径成组并固定序排好。
     *
     * @property groupCount 组数（不同文件路径数）。
     * @property totalHits 总命中数（各组条数之和）。
     * @property groups 组清单，按文件路径升序；组内行号升序、同行列号升序。
     */
    data class Grouped(
        val groupCount: Int,
        val totalHits: Int,
        val groups: List<SearchHitGroup>,
    ) : CodeSearchState

    /**
     * 已跳转：定位到目标命中，供编辑器壳滚动与高亮；是否跨组随状态回报。
     *
     * @property target 目标命中（文件路径 + 行号 + 列号 + 片段）。
     * @property crossedGroup 本次跳转是否离开上一所在文件组；组内移动为 false，跨文件为 true。
     * @property groups 分组结果快照，供后续上一条 / 下一条继续在同一定序序列上导航。
     */
    data class Jumped(
        val target: SearchHit,
        val crossedGroup: Boolean,
        val groups: List<SearchHitGroup>,
    ) : CodeSearchState

    /**
     * 已在边界：继续按该方向移动会越出命中序列；不环绕、不回卷到另一端，带边与方向回报。
     *
     * @property edge 顶到序列首条还是末条。
     * @property direction 触发边界的导航方向（首条按上一条 / 末条按下一条）。
     * @property current 触发边界时的所在命中；尚无落点时为 null。
     * @property groups 分组结果快照，供边界解除（换方向 / 重新分组）后继续导航。
     */
    data class Boundary(
        val edge: BoundaryEdge,
        val direction: NavDirection,
        val current: SearchHit?,
        val groups: List<SearchHitGroup>,
    ) : CodeSearchState

    /**
     * 拒绝：空集 / 路径空白 / 行号非正 / 列号非正 / 超上限 / 片段超长；不分组、不降级，
     * 交接线层报错或剔除。
     *
     * @property reason 拒绝类别，供 `when` 穷尽判定。
     * @property detail 可读细节（实际取值 / 非法字段 / 成因），供接线层展示核对。
     * @property offendingHit 触发拒绝的原始命中；空集类拒绝无命中时为 null。
     */
    data class Rejected(
        val reason: SearchRejectReason,
        val detail: String,
        val offendingHit: SearchHit? = null,
    ) : CodeSearchState
}

/**
 * 搜索分组阈值配置：命中条数上限与片段长度上限两处口径集中一处，散落在分组器里的魔法数
 * 一律视为缺陷；校验与测试共用同一口径。
 *
 * @property maxHits 输入命中条数上限；超过整段拒绝，不静默裁剪。
 * @property maxSnippetLength 单条片段字符数上限；超过整段拒绝，不截断尾部。
 */
data class CodeSearchLimits(
    val maxHits: Int,
    val maxSnippetLength: Int,
) {

    companion object {

        /**
         * 默认命中条数上限兜底值：1_024 条。
         *
         * 兜底理由（W21）：已 grep `docs/落文-规格切片/` 全部切片与
         * `docs/落文-原文/落文-原文-04-八项新功能.md`，无代码编辑器查找全部命中条数条目；
         * 1_024 与同包行号标记上限同档（`CodeGutterState.kt:32` `DEFAULT_MAX_MARKERS =
         * 1_024`），命中与标记同为编辑器内联落点量级，超出视为异常批量输入，走显式拒绝分支。
         * 规格后续给出口径时同步本默认值一处。
         */
        const val DEFAULT_MAX_HITS: Int = 1_024

        /**
         * 默认片段长度上限兜底值：80 字符。
         *
         * 锚点（W21）：跨件片段字数上限对齐
         * `core/src/main/java/io/legado/app/core/compute/SearchSnippetBuilder.kt:38`
         * （`DEFAULT_MAX_SNIPPET_CHARS = 80`）；代码行内预览片段同档取 80 字符，超出按片段
         * 超长拒绝，不在本件内截断。规格后续给编辑器片段口径时同步本默认值一处。
         */
        const val DEFAULT_MAX_SNIPPET_LENGTH: Int = 80

        /** 默认阈值配置：条数 [DEFAULT_MAX_HITS]、片段长度 [DEFAULT_MAX_SNIPPET_LENGTH]。 */
        val default: CodeSearchLimits = CodeSearchLimits(
            maxHits = DEFAULT_MAX_HITS,
            maxSnippetLength = DEFAULT_MAX_SNIPPET_LENGTH,
        )
    }
}

/**
 * 搜索分组状态机事件：驱动 [CodeSearchMachine] 在 [CodeSearchState] 之间迁移。
 *
 * 为什么用事件 sealed：接线层只发事件、收 sealed 状态，不需要知道分组与跳转规则细节；
 * 事件类型穷尽后，机器迁移分支可被编译器检查覆盖。
 */
sealed interface CodeSearchEvent {

    /**
     * 请求分组：携带原始命中集与阈值配置；机器按纯函数口径校验、成组并固定序排好。
     *
     * @property hits 原始命中列表（顺序不限，输出序由分组器固定）。
     * @property limits 阈值配置，缺省取 [CodeSearchLimits.default]。
     */
    data class Group(
        val hits: List<SearchHit>,
        val limits: CodeSearchLimits = CodeSearchLimits.default,
    ) : CodeSearchEvent

    /** 下一条：向命中序列尾部方向移动；末条再按此方向落 [CodeSearchState.Boundary]。 */
    object MoveNext : CodeSearchEvent

    /** 上一条：向命中序列头部方向移动；首条再按此方向落 [CodeSearchState.Boundary]。 */
    object MovePrevious : CodeSearchEvent

    /** 复位：回到未分组空态，清空上一轮分组与落点。 */
    object Reset : CodeSearchEvent
}

/**
 * 搜索分组状态机：纯函数迁移，不持有可变平台状态。
 *
 * 为什么存在：接线层（ViewModel / 编辑器壳）只发事件、收 sealed 状态，不需要知道分组与
 * 跨组跳转细节；迁移规则固定为「复位 → 空分组态」「分组请求 → [CodeSearchGrouper.group]
 * 结果」「上一条 / 下一条 → [CodeSearchGrouper] 导航结果」。
 */
object CodeSearchMachine {

    /** 初始状态：未分组空态，尚未处理任何命中。 */
    fun initial(): CodeSearchState =
        CodeSearchState.Grouped(groupCount = 0, totalHits = 0, groups = emptyList())

    /**
     * 按事件迁移到下一状态；纯函数，不修改入参状态。
     *
     * @param state 当前状态（不被修改）。
     * @param event 触发事件。
     * @return 下一状态；[CodeSearchEvent.Reset] 恒回到空分组态；拒绝态上继续导航保持拒绝态。
     */
    fun reduce(state: CodeSearchState, event: CodeSearchEvent): CodeSearchState =
        when (event) {
            is CodeSearchEvent.Reset -> initial()
            is CodeSearchEvent.Group -> CodeSearchGrouper.group(event.hits, event.limits)
            is CodeSearchEvent.MoveNext -> navigate(state, next = true)
            is CodeSearchEvent.MovePrevious -> navigate(state, next = false)
        }

    /** 从当前状态抽取所在命中与分组快照，转交给分组器做上一条 / 下一条纯函数导航。 */
    private fun navigate(state: CodeSearchState, next: Boolean): CodeSearchState =
        when (state) {
            is CodeSearchState.Grouped ->
                if (next) CodeSearchGrouper.next(state.groups, current = null)
                else CodeSearchGrouper.previous(state.groups, current = null)
            is CodeSearchState.Jumped ->
                if (next) CodeSearchGrouper.next(state.groups, state.target)
                else CodeSearchGrouper.previous(state.groups, state.target)
            is CodeSearchState.Boundary ->
                if (next) CodeSearchGrouper.next(state.groups, state.current)
                else CodeSearchGrouper.previous(state.groups, state.current)
            is CodeSearchState.Rejected -> state
        }
}
