package io.legado.app.core.quote

/**
 * 引文片段边界补全的模型与封闭状态族：给定片段在原正文中的字符区间，记录向外扩到词边界后
 * 的新起止、两侧省略标记与各侧补全留痕；本件只固定「补全成什么样」，规则判定归
 * [QuoteClipCompleter]。
 *
 * 为什么存在：用户划词 / 命中落点常从一个词的中间起止，直接入卡会把词切断；本件把片段向前 /
 * 向后扩到最近空白或标点边界，扩不动的一侧保持原样并显式回报。本件不持有平台类型、不读时钟
 * 与全局状态，core 零 `android.*` / `androidx.*` / `io.legado.app.ui.*` import，纯 JVM 可被
 * 单测。
 *
 * 〔偏移口径〕一律为字符偏移（0 起始，半开区间 [start, end)），与章节正文字符序列对齐，
 * 不按字节偏移；补全后区间恒包住原区间：start ≤ 原起点、end ≥ 原终点。
 */

/**
 * 补全后的片段模型：新起止相对原正文，省略标志表示该侧仍有未纳入片段的原文；各侧留痕标志
 * 显式回报「扩到了边界 / 扩不动保持原样 / 本来就在边界」三种情况。
 *
 * @property originalStart 原始片段起点（含，未补全前的偏移）
 * @property originalEnd 原始片段终点（不含，未补全前的偏移）
 * @property start 补全后起点（含）
 * @property end 补全后终点（不含）
 * @property leadingEllipsis 片段左侧未覆盖全文起点，需在片段前补前置省略号
 * @property trailingEllipsis 片段右侧未覆盖全文终点，需在片段后补后置省略号
 * @property leftExtended 左侧已向外扩到最近边界；false 表示未扩（本来在边界或扩不动）
 * @property rightExtended 右侧已向外扩到最近边界；false 表示未扩
 * @property leftBlocked 左侧扩不动：前缀无可落刀边界，保持原起点并回报未补全
 * @property rightBlocked 右侧扩不动：后缀无可落刀边界，保持原终点并回报未补全
 */
data class QuoteClipModel(
    val originalStart: Int,
    val originalEnd: Int,
    val start: Int,
    val end: Int,
    val leadingEllipsis: Boolean,
    val trailingEllipsis: Boolean,
    val leftExtended: Boolean,
    val rightExtended: Boolean,
    val leftBlocked: Boolean,
    val rightBlocked: Boolean,
) {
    /** 片段内码元数（半开区间长度）。 */
    val length: Int get() = end - start

    /** 左侧本来就落在边界：既未扩、也未被卡住。 */
    val leftAtBoundary: Boolean get() = !leftExtended && !leftBlocked

    /** 右侧本来就落在边界：既未扩、也未被卡住。 */
    val rightAtBoundary: Boolean get() = !rightExtended && !rightBlocked
}

/**
 * 拒绝原因码：封闭枚举，区分原文为空 / 起止倒置 / 空片段 / 越界 / 补全跨度超上限，禁裸字符串
 * 兜底、禁把几何非法与越界混进同一分支。
 */
enum class ClipRejectReason {
    /** 原文为空：正文长度 0，无片段可补全。 */
    EMPTY_SOURCE,

    /** 起止倒置：起点 / 终点为负，或终点早于起点。 */
    INVERTED_BOUNDS,

    /** 空片段：起点等于终点，无词可扩。 */
    EMPTY_CLIP,

    /** 越界：起点 / 终点落在正文长度之外；不静默裁剪到正文长度以内。 */
    OUT_OF_RANGE,

    /** 补全跨度超上限：扩到边界后的片段长度超过跨度上限，整段拒绝、不做前缀裁剪。 */
    SPAN_TOO_LONG,
}

/**
 * 片段边界补全封闭结果族：已补全 / 两端已在边界无需补全 / 拒绝各有封闭分支，禁 `null` 字段、
 * 禁抛异常、禁静默降级、禁空白态；同输入两次调用逐字段一致。
 */
sealed interface QuoteClipResult {

    /**
     * 已补全：至少一侧向外扩到词边界；[model] 的 `leftBlocked` / `rightBlocked` 为 true 的
     * 一侧表示扩不动、保持原样并显式回报。
     */
    data class Completed(val model: QuoteClipModel) : QuoteClipResult

    /** 无需补全：两端本来就落在词边界，模型起止与原片段一致、两侧均无扩 / 卡留痕。 */
    data class AlreadyAtBoundary(val model: QuoteClipModel) : QuoteClipResult

    /**
     * 拒绝：[reasonCode] 为封闭原因码，[reason] 为人话留痕；[requestedSpan] 为补全后请求
     * 跨度（仅 [ClipRejectReason.SPAN_TOO_LONG] 有意义），[limit] 为跨度上限。
     */
    data class Rejected(
        val reasonCode: ClipRejectReason,
        val reason: String,
        val requestedSpan: Int = 0,
        val limit: Int = 0,
    ) : QuoteClipResult
}

/**
 * 补全请求事件：一次片段边界补全的不可变输入，[QuoteClipCompleter] 据此推进；事件本身不携带
 * 可变状态，保证同请求两次补全结果确定。
 *
 * @property text 章节正文全文；片段偏移相对它计算
 * @property start 片段起点字符偏移（含）
 * @property end 片段终点字符偏移（不含）
 * @property maxSpanChars 补全后片段跨度上限码元数；默认 [QuoteClipCompleter.DEFAULT_MAX_SPAN_CHARS]
 */
data class ClipRequest(
    val text: String,
    val start: Int,
    val end: Int,
    val maxSpanChars: Int = QuoteClipCompleter.DEFAULT_MAX_SPAN_CHARS,
)
