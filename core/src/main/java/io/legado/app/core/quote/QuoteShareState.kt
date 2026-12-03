package io.legado.app.core.quote

/**
 * 引文分享文案拼装模型与封闭状态族：承载已定稿的正文 / 出处 / 署名三段引文，以及字符预算
 * （总上限、出处预留、署名预留、段间分隔符、句末标点集）与拼装后的互斥结论（已拼装 /
 * 降级拼装 / 拒绝）和输入事件。
 *
 * 为什么存在：分享卡 / 批注对外分享时需要一行「正文 + 出处 + 署名」文案；本件只固定
 * 「拼成什么样、预算怎么记、拒绝分哪几类」，三段拼装、句末优先截断、缺段降级留痕由
 * [QuoteShareComposer] 纯函数内核推进。本件不持有平台类型、不读时钟与全局状态，core 零
 * `android.*` / `androidx.*` / `io.legado.app.ui.*` import，纯 JVM 可被单测。
 *
 * 〔分域口径（W22）〕
 * - [QuoteCitationMachine]：书名 / 章节 / 进度 / 作者身份字段 → 出处串模板拼装；本件接收的
 *   出处段已是定稿串，不再做占位符替换。
 * - [QuoteCardLayout] / [QuoteCardLayoutPlanner]：卡片版式几何（字号、行高、页高、元信息行
 *   截断）；本件只管分享文案的字符预算与截断，不管落版排版。
 * - [QuoteClipCompleter]：片段向词 / 标点边界补全；[QuoteMarkerAssigner]：角标编号分配；
 *   [QuoteFootnoteIndexer]：脚注编号；[QuoteDeduplicator]：重复摘录去重；均不在本件域内。
 *
 * 〔字段口径〕
 * - 判定「有值」以 `isBlank()` 为准：纯空白视同缺失，与同包既有件空白口径一致。
 * - 缺出处 / 署名不整单拒绝：省略该段并在 [QuoteShareResult.Degraded.omittedSegments] 逐项
 *   留痕；仅正文为空、预算非法、预留占满、正文超硬上限、出处超长走拒绝分支。
 * - 字符口径为码元数（`String.length`），与同包偏移 / 长度口径一致，不按字节。
 */

/**
 * 分享文案总字符预算默认上限（码元数）：三段拼成的成品长度不得超过该值；调用方可在
 * [QuoteShareBudget.totalChars] 覆写。
 *
 * 取值依据（W21）：规格 `docs/落文-规格切片/切片-25-卡片设计规格.md:47-49`（§十 分享卡片）
 * 只给定稿字号「文段 18sp 墨色 / 出处 10sp 石青横排」与背景 / 导出规则，未单列分享文案
 * 字数上限。兜底按既有先例合计：正文软上限 [QuoteExcerptor.MAX_EXCERPT_CHARS] = 120
 * （`core/src/main/java/io/legado/app/core/quote/QuoteExcerptor.kt:30`）+ 出处预留
 * [SHARE_DEFAULT_SOURCE_RESERVE] = 40 + 署名预留 [SHARE_DEFAULT_ATTRIBUTION_RESERVE] = 20，
 * 合计 180，跨件口径不另立数字。
 */
const val SHARE_DEFAULT_TOTAL_CHARS: Int = 180

/**
 * 出处段预留字符数（码元数）：定稿出处段长度不超过该值才保留；超过落
 * [QuoteShareRejectReason.SOURCE_TOO_LONG]，不做前缀软裁。
 *
 * 取值依据（W21）：对齐同包 [QuoteCardLayout.MAX_SOURCE_CHARS] = 40
 * （`core/src/main/java/io/legado/app/core/quote/QuoteCardLayout.kt:43`）的出处单段字数
 * 先例；规格未单列分享卡出处行字数，跨件取同一数字。
 */
const val SHARE_DEFAULT_SOURCE_RESERVE: Int = 40

/**
 * 署名段预留字符数（码元数）：定稿署名段长度不超过该值才保留；超过则省略该段并在降级
 * 结果留痕（当前不整单拒绝，是否补「署名超长」拒绝分支留 B 段裁决，见报告交接节）。
 *
 * 兜底取值：规格未单列署名字数；对齐同包 [MAX_CITATION_BOOK_TITLE_LENGTH] = 24
 * （`core/src/main/java/io/legado/app/core/quote/QuoteCitationState.kt:38`）的短标题口径，
 * 署名比书名更短，兜底取 20。
 */
const val SHARE_DEFAULT_ATTRIBUTION_RESERVE: Int = 20

/**
 * 正文硬守卫上限（码元数）：原始正文超过该值整段拒绝为
 * [QuoteShareRejectReason.BODY_TOO_LONG]，不做前缀硬切。
 *
 * 取值依据（W21）：对齐同包 [QuoteExcerptor.HARD_MAX_SELECTION_CHARS] = 2000
 * （`core/src/main/java/io/legado/app/core/quote/QuoteExcerptor.kt:39`）的畸形大输入守卫
 * 先例；规格未给分享正文硬顶，取此值避免超大文本把纯 JVM 计算量顶爆。
 */
const val SHARE_HARD_MAX_BODY_CHARS: Int = 2000

/** 正文被硬切时追加的省略号；单码元，计入成品长度。 */
const val SHARE_ELLIPSIS: String = "…"

/** 段间默认分隔符：正文 / 出处 / 署名三段各占一行。 */
const val SHARE_DEFAULT_SEGMENT_SEPARATOR: String = "\n"

/**
 * 句末标点默认集：截断落刀优先取额度内最后一个句末标点之后；找不到才在字上限硬切。
 * 中英句读并列，集中一处定义，禁在实现里散落魔法字符。
 */
val SHARE_DEFAULT_SENTENCE_ENDERS: Set<Char> = setOf(
    '。', '！', '？', '；', '…', '．',
    '!', '?', ';',
)

/**
 * 引文三段输入：正文为回源主体，空白即拒绝；出处 / 署名可缺，缺省空串按缺失处理。
 *
 * @property body 引文正文；纯空白落 [QuoteShareRejectReason.EMPTY_BODY]
 * @property source 出处段（书名 · 章节 · 进度等定稿串）；可缺
 * @property attribution 署名段（作者 / 译者等定稿串）；可缺
 */
data class QuoteShareQuote(
    val body: String,
    val source: String = "",
    val attribution: String = "",
)

/**
 * 分享文案字符预算：总上限与两段预留先扣后装正文；段间分隔符与句末标点集随预算给定，
 * 保证同预算同输入两次拼装口径一致。
 *
 * @property totalChars 成品总字符上限；非正落 [QuoteShareRejectReason.BUDGET_NON_POSITIVE]
 * @property sourceReserve 出处段预留码元数；与署名预留之和超过总上限落
 *   [QuoteShareRejectReason.RESERVATION_EXCEEDS_TOTAL]
 * @property attributionReserve 署名段预留码元数
 * @property segmentSeparator 段间分隔符；默认 [SHARE_DEFAULT_SEGMENT_SEPARATOR]
 * @property sentenceEnders 句末标点集；默认 [SHARE_DEFAULT_SENTENCE_ENDERS]
 */
data class QuoteShareBudget(
    val totalChars: Int,
    val sourceReserve: Int = SHARE_DEFAULT_SOURCE_RESERVE,
    val attributionReserve: Int = SHARE_DEFAULT_ATTRIBUTION_RESERVE,
    val segmentSeparator: String = SHARE_DEFAULT_SEGMENT_SEPARATOR,
    val sentenceEnders: Set<Char> = SHARE_DEFAULT_SENTENCE_ENDERS,
)

/**
 * 拒绝原因码：封闭枚举，区分正文空白 / 预算非正 / 预留超总预算 / 正文超硬上限 / 出处超长，
 * 禁裸字符串兜底、禁把预算非法与身份缺失混进同一分支。
 */
enum class QuoteShareRejectReason {

    /** 正文为空：正文纯空白，无文案可拼装。 */
    EMPTY_BODY,

    /** 预算非正：总字符上限 ≤ 0，无字符额度可分配。 */
    BUDGET_NON_POSITIVE,

    /** 预留超总预算：出处 / 署名预留之和超过总上限，或预留占满后正文无额度。 */
    RESERVATION_EXCEEDS_TOTAL,

    /** 正文超长：正文长度超过 [SHARE_HARD_MAX_BODY_CHARS]，整段拒绝不裁剪。 */
    BODY_TOO_LONG,

    /** 出处超长：定稿出处段长度超过出处预留，整段拒绝不软裁。 */
    SOURCE_TOO_LONG,
}

/**
 * 可省略段枚举：降级拼装时逐项记入 [QuoteShareResult.Degraded.omittedSegments]；
 * 枚举名即结果回源键，别处不许另造段别名。
 */
enum class QuoteShareSegment {

    /** 出处段；空白或超长（署名口径见下）时省略并留痕。 */
    SOURCE,

    /** 署名段；空白或超长时省略并留痕。 */
    ATTRIBUTION,
}

/**
 * 分享文案拼装封闭结果族：已拼装 / 降级拼装 / 拒绝三态互斥，禁 `null` 字段、禁抛异常、
 * 禁静默降级、禁空白态；同输入两次调用逐字段一致。
 */
sealed interface QuoteShareResult {

    /**
     * 已拼装：三段中可保留的段全部落串，[text] 为最终分享文案；[truncated] 为正文是否被
     * 预算截断；[actualLength] 为成品码元数（恒 ≤ 预算总上限）。
     */
    data class Assembled(
        val text: String,
        val truncated: Boolean,
        val actualLength: Int,
    ) : QuoteShareResult

    /**
     * 降级拼装：出处 / 署名一段或两段缺失（或署名超长），成品按固定顺序省略该段后落出；
     * 省略项逐项记入 [omittedSegments]（固定 [QuoteShareSegment.SOURCE]、
     * [QuoteShareSegment.ATTRIBUTION] 顺序去重）。[text] / [truncated] / [actualLength]
     * 口径与 [Assembled] 一致。
     */
    data class Degraded(
        val text: String,
        val truncated: Boolean,
        val actualLength: Int,
        val omittedSegments: List<QuoteShareSegment>,
    ) : QuoteShareResult

    /**
     * 拒绝：正文空白 / 预算非正 / 预留超总预算 / 正文超硬上限 / 出处超长；[reasonCode] 为
     * 封闭原因码，[reason] 为人话留痕，待补齐后可重试；[requested] / [limit] 携带超限
     * 上下文（请求长度 / 守卫上限），无上下文时为 0。
     */
    data class Rejected(
        val reasonCode: QuoteShareRejectReason,
        val reason: String,
        val requested: Int = 0,
        val limit: Int = 0,
    ) : QuoteShareResult
}

/**
 * 状态机输入事件：拼装一次分享文案；事件本身不可变、不携带可变状态，保证同一事件序列
 * 两次推进结果确定。
 */
sealed interface QuoteShareEvent {

    /**
     * 拼装请求：[quote] 为正文 / 出处 / 署名三段输入，[budget] 为字符预算；事件入口与
     * 直调入口复用同一校验与拼装口径。
     */
    data class Assemble(
        val quote: QuoteShareQuote,
        val budget: QuoteShareBudget,
    ) : QuoteShareEvent
}
