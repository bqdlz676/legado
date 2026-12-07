package io.legado.app.ui.highlight

/**
 * WB240 · 跨页高亮续接偏移换算的阈值集中表：跨页段数上限只在此定义，解析器与单测一律引用本表，
 * 禁在实现里散落魔法数。
 *
 * 兜底口径（W21）：规格切片未单列同一高亮续接允许覆盖的页数；派单任务书给定设计规格上限为 3 段。
 * 既有 [CrossPageHighlightLimits] 的 MAX_FRAGMENT_COUNT=20 / MAX_PAGE_SPAN=20 属合并器批量口径，
 * 与本件「单条高亮续接段数」不同域，不沿用其行号锚点。
 */
object CrossPageOffsetLimits {

    /**
     * 一条高亮续接允许覆盖的跨页段数上限（兜底：任务书口径 3；超过整段拒绝，
     * 不截断续接、不自动补下一页）。
     */
    const val MAX_CROSS_PAGE_SEGMENTS: Int = 3
}

/**
 * 跨页续接换算的输入请求：源页段内起止偏移、源页总长、目标页总长、已覆盖段数；纯数据、不可变，
 * 不挂 Room 实体与视图对象。
 *
 * 为什么存在：续接换算前必须把「源页上落在哪段、源页与目标页各有多长、本高亮已经跨了几页」
 * 固化成中立结构；解析器只搬运本结构，不回查数据库与排版引擎，保证纯函数可单测推演。
 *
 * @property sourceStart 源页段内起始偏移（含），字符偏移 0 起始。
 * @property sourceEnd 源页段内结束偏移（不含）。
 * @property sourceLength 源页正文总长；≤ 0 由入口拒绝。
 * @property targetLength 续接目标页正文总长；≤ 0 由入口拒绝。
 * @property segmentCount 本高亮已覆盖的跨页段数（含源页与目标页）；超过上限由入口拒绝。
 */
data class CrossPageOffsetRequest(
    val sourceStart: Int,
    val sourceEnd: Int,
    val sourceLength: Int,
    val targetLength: Int,
    val segmentCount: Int,
)

/**
 * 跨页续接换算的拒绝原因；六类边界各对应一个显式分支，禁 null、禁默认值兜底、禁静默降级。
 */
enum class CrossPageOffsetRejectReason {

    /** 源页总长为 0：源页没有可承载字符的正文。 */
    SOURCE_PAGE_EMPTY,

    /** 目标页总长为 0：续接落点页没有正文，无法承载续接段。 */
    TARGET_PAGE_EMPTY,

    /** 起止偏移倒挂：sourceEnd < sourceStart。 */
    OFFSET_REVERSED,

    /** 起止偏移超出源页长度：起点为负，或终点超过源页总长。 */
    OFFSET_OUT_OF_SOURCE,

    /** 跨页段数超过 [CrossPageOffsetLimits.MAX_CROSS_PAGE_SEGMENTS]；整段拒绝，不截断续接。 */
    SEGMENT_OVER_LIMIT,

    /** 夹取后区间长度为 0：源段为空，或夹到页界后目标页无剩余字符。 */
    EMPTY_AFTER_CLAMP,
}

/**
 * 跨页续接换算的密封结果；消费方必须穷尽两个分支，漏分支不得回退默认区间。
 *
 * 口径：源页段内区间先过六类前置校验；通过后按「续接段从目标页页首起笔」换算到目标页，
 * 越过目标页页界的部分夹取到页界并显式记账；夹取后仍有残留即标记还需向后续接。
 */
sealed interface CrossPageOffsetState {

    /**
     * 已换算：源页段已映射到目标页闭开区间。
     *
     * @property targetStart 目标页起始偏移（含）；续接段从目标页页首起笔，恒为 0。
     * @property targetEnd 目标页结束偏移（不含），已夹取到目标页页界。
     * @property sourceStart 回显源页起始偏移（含）。
     * @property sourceEnd 回显源页结束偏移（不含）。
     * @property rawContinuationLength 换算前续接段原始长度（未夹取）。
     * @property clampedLength 夹取后目标页实际承载长度 = targetEnd - targetStart。
     * @property clampAmount 夹取到页界之外被裁掉的字符数；未越界为 0。
     * @property continuesToNext 夹取后是否仍有残留、需向后一页续接。
     * @property segmentCount 回显本次换算对应的已覆盖段数。
     */
    data class Mapped(
        val targetStart: Int,
        val targetEnd: Int,
        val sourceStart: Int,
        val sourceEnd: Int,
        val rawContinuationLength: Int,
        val clampedLength: Int,
        val clampAmount: Int,
        val continuesToNext: Boolean,
        val segmentCount: Int,
    ) : CrossPageOffsetState

    /**
     * 拒绝：携带原因码与人读明细；不回退默认换算结果、不静默降级，明细用于日志与提示。
     *
     * @property reason 拒绝归类；消费方按分支给提示，不做笼统报错。
     * @property detail 人读明细，记录触发拒绝时的具体取值。
     */
    data class Rejected(
        val reason: CrossPageOffsetRejectReason,
        val detail: String,
    ) : CrossPageOffsetState
}
