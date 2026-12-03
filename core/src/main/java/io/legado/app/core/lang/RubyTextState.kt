package io.legado.app.core.lang

/**
 * 生僻字注音（ruby 标注）条目模型与「挂注音串 → 逐条校验 → 重叠 / 上限裁决」状态机的封闭
 * 结论类型（纯数据、纯 JVM、零平台依赖、不读时钟 / 网络 / 资源文件）。
 *
 * 为什么单列本件：[RubyTextPlanner] 只负责逐条校验、重叠排查与稳定排序；条目区间、三态结论、
 * 事件轨迹与拒绝原因属于对外契约，先在本件钉死，接线层（气泡 / 分页 / 排版）只认这组 sealed
 * 分支，不许另造一套注音状态别名。本件不做注音字号、抬升、换行与后缀排版决策（归
 * `core/compute/AnnotationRubyLayout.kt`），也不裁决上下文该读哪个音（归
 * `core/lang/PolyphoneResolver.kt`）。
 *
 * 〔字位口径〕所有字位（起始字位、基字数）均按 Unicode 码点（code point）计：代理对字符
 * （emoji、补充平面汉字等）占 1 个字位，不计 UTF-16 码元数；与同包 [ScriptRunState] 的
 * 码点口径一致。
 *
 * 〔边界口径〕三态互斥：合法条目集落 [RubyTextState.Annotated]；请求表为空落
 * [RubyTextState.NoAnnotation]；任一条目不合法或条目间重叠落 [RubyTextState.Rejected]，
 * 拒绝必带原因枚举与人话细节，重叠拒绝必须列出全部重叠对，禁 `null`、禁静默合并 / 静默降级。
 */

/**
 * 注音条目被拒绝的原因枚举：枚举名即留痕回源键，别处不许另造拒绝原因别名。
 */
enum class RubyRejectReason {
    /** 基字数为 0 或负数：条目不覆盖任何基字，无法挂注音。 */
    BASE_COUNT_ZERO,

    /** 起始字位越界：起点为负，或 `起始 + 基字数` 超过文本码点总长。 */
    START_OUT_OF_RANGE,

    /** 注音串为空或全空白：没有可展示的读音文本。 */
    RUBY_EMPTY,

    /** 注音串超长：码点数超过 [RubyTextPlanner.MAX_RUBY_LENGTH]，显式拒绝、不截断。 */
    RUBY_OVERLONG,

    /** 条目字位重叠：两条注音覆盖同一基字，必须列出重叠对，不静默合并。 */
    ENTRY_OVERLAP,

    /** 条目总数超上限：条目数超过 [RubyTextPlanner.MAX_ENTRY_COUNT]，显式拒绝。 */
    ENTRY_LIMIT_EXCEEDED,
}

/**
 * 一对重叠条目：字位区间 `[start, start + baseCount)` 相交的两条原始请求；按输入先后顺序记录
 * （先出现的为 [first]，后出现的为 [second]），供上层定位是哪两条注音冲突。
 *
 * @property first 先出现的条目。
 * @property second 后出现且与 [first] 区间相交的条目。
 */
data class RubyOverlapPair(
    val first: RubyTextEntry,
    val second: RubyTextEntry,
)

/**
 * 一条注音标注请求 / 结果条目：把一段基字区间挂上一条注音串（ruby 文本）。
 *
 * @property startCodePoint 起始字位（码点下标，0 起）；须落在 `[0, 文本码点总长)` 内。
 * @property baseCount 基字数（码点数）；条目覆盖区间 `[startCodePoint, startCodePoint + baseCount)`。
 * @property ruby 注音串（ruby 文本），如拼音 `jin`、反切 `资辛切`；非空、不超长。
 */
data class RubyTextEntry(
    val startCodePoint: Int,
    val baseCount: Int,
    val ruby: String,
) {
    /** 区间右端（排他，码点下标）：`startCodePoint + baseCount`。 */
    val endExclusiveCodePoint: Int get() = startCodePoint + baseCount
}

/**
 * 状态机事件轨迹：条目接受、空表落无标注、各类拒绝各记一条；结论分支内带完整事件表，
 * 便于上层留痕、回放与定位是哪一条 / 哪一对触发了拒绝。
 */
sealed interface RubyEvent {

    /** 条目通过全部校验进入结果表；[entry] 为已接受的注音条目。 */
    data class EntryAccepted(val entry: RubyTextEntry) : RubyEvent

    /** 请求表为空：全文无注音可挂；[textCodePoints] 为文本码点总长，供上层对账。 */
    data class PlannedEmpty(val textCodePoints: Int) : RubyEvent

    /** 条目被拒绝；[reason] 为拒绝原因，[detail] 为人话细节（含具体字位 / 长度）。 */
    data class Rejected(val reason: RubyRejectReason, val detail: String) : RubyEvent
}

/**
 * 注音规划结论三态封闭集：已标注 / 无标注 / 拒绝。
 *
 * 消费方按 `when` 穷尽三支；新增结论分支必须先扩本 sealed，禁止在分支外补 `else` 静默兜底。
 */
sealed interface RubyTextState {

    /**
     * 已标注：全部条目逐条合法、两两不重叠；结果按起始字位升序稳定排列。
     *
     * @property entries 已接受条目表（升序稳定序；同起点保持输入先后）。
     * @property entryCount 条目数，等于 [entries] 长度。
     * @property coveredCodePoints 覆盖基字数（码点）；已接受条目两两不重叠，故并集长度等于
     *   各条目基字数之和。
     * @property events 本次规划的事件轨迹（接受事件按最终升序记末）。
     */
    data class Annotated(
        val entries: List<RubyTextEntry>,
        val entryCount: Int,
        val coveredCodePoints: Int,
        val events: List<RubyEvent>,
    ) : RubyTextState

    /**
     * 无标注：请求表为空，全文不挂任何注音；不猜默认读音、不补空条目。
     *
     * @property text 待注音原文（原样带回，不做清洗与裁剪）。
     * @property events 本次判定的事件轨迹（空表事件在末位）。
     */
    data class NoAnnotation(
        val text: String,
        val events: List<RubyEvent>,
    ) : RubyTextState

    /**
     * 拒绝：条目基字数为 0 / 起始越界 / 注音空 / 注音超长 / 条目重叠 / 条目超上限之一；
     * 带原因枚举、人话细节与（重叠场景下的）全部重叠对，不静默降级、不截断当完整结果。
     *
     * @property text 待注音原文（原样带回）。
     * @property reason 拒绝原因枚举。
     * @property detail 拒绝细节（具体字位 / 长度 / 条目数）。
     * @property overlaps 重叠对表；非重叠类拒绝恒为空表，重叠拒绝必须非空且逐条列出。
     * @property events 本次判定的事件轨迹（拒绝事件在末位）。
     */
    data class Rejected(
        val text: String,
        val reason: RubyRejectReason,
        val detail: String,
        val overlaps: List<RubyOverlapPair>,
        val events: List<RubyEvent>,
    ) : RubyTextState
}
