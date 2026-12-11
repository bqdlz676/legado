package io.legado.app.core.quote

/**
 * 引文出处定位解析的模型与封闭状态族：把一行原始出处串（书名 + 卷 / 回 / 章 + 可选章题）
 * 拆解成结构化定位字段，供下游 [QuoteCitationMachine] 拼出处串。
 *
 * 为什么存在：既有 [QuoteCitationState] / [QuoteCitationMachine] 只消费「已结构化」的
 * `CitationFields`，不解析原始出处文本；分享卡 / 批注接线层常先拿到一行自然人话出处
 * （如「《史记·项羽本纪》卷七·第十二回 鸿门宴」），需要先拆出书名、卷次、回章序号与章题，
 * 再交拼装件落串。本件只固定「解析成什么样」，规则判定归 [QuoteSourceLocatorResolver]。
 * 本件不持有平台类型、不读时钟与全局状态，core 零 `android.*` / `androidx.*` /
 * `io.legado.app.ui.*` import，纯 JVM 可被单测。
 *
 * 〔字段口径〕
 * - 书名是回源身份：解析后仍为空白即落 [LocatorReason.MISSING_SOURCE]，不补默认书名。
 * - 卷次 / 回章序号 / 章题为可缺字段；缺失不静默留空，而在 [LocatorResult.Resolved]
 *   的 [LocatorResult.Resolved.missingFields] 中逐项留痕。
 * - 判定「有值」以 `isBlank()` 为准：纯空白视同缺失，与同包既有件空白口径一致。
 */

/**
 * 原始出处串长度上限（码元数）：超过该值整段拒绝为 [LocatorReason.LOCATOR_TOO_LONG]，
 * 不做前缀裁剪。
 *
 * 取值依据：规格 `docs/落文-规格切片/切片-25-卡片设计规格.md:48`（§十 分享卡片）只给定稿
 * 字号「出处 10sp 石青横排」，未单列出处串字数；对齐同包 [MAX_CITATION_TEMPLATE_LENGTH]
 * = 120 的既有出处长度先例（`core/src/main/java/io/legado/app/core/quote/QuoteCitationState.kt:29`），
 * 跨件口径不另立数字。
 */
const val MAX_LOCATOR_LENGTH: Int = 120

/**
 * 出处定位字段枚举：枚举名即结果回源键，别处不许另造字段别名。
 *
 * @property label 人话标签，供拒绝 / 降级留痕文案直接取用
 */
enum class LocatorField(
    val label: String,
) {

    /** 书名；回源身份字段，空白即拒绝。 */
    BOOK("书名"),

    /** 卷次；如「卷七」「卷上」，可缺。 */
    VOLUME("卷次"),

    /** 回 / 章序号；如「第十二回」「第三章」，可缺。 */
    CHAPTER("回章序号"),

    /** 章题；回章序号后的小标题，如「鸿门宴」，可缺。 */
    CHAPTER_TITLE("章题"),
}

/**
 * 解析后的出处定位结构：不可变纯数据；缺省字段为空串，是否缺失由
 * [LocatorResult.Resolved.missingFields] 留痕，不在本结构内塞布尔位。
 *
 * @property bookTitle 书名（《》内文本或书名号之外的首部片段）
 * @property volume 卷次原文（含「卷」字）；无则空串
 * @property chapterLabel 回 / 章序号原文（含「第」与回 / 章 / 节 / 折字样）；无则空串
 * @property chapterTitle 章题；无则空串
 */
data class SourceLocator(
    val bookTitle: String,
    val volume: String,
    val chapterLabel: String,
    val chapterTitle: String,
)

/**
 * 拒绝原因码：封闭枚举，区分缺出处 / 出处串超长，禁裸字符串兜底、禁把身份缺失与
 * 超长畸形输入混进同一分支。
 */
enum class LocatorReason {

    /** 缺出处：原始出处串为空 / 纯空白，或拆解后无任何可识别书名。 */
    MISSING_SOURCE,

    /** 出处串超长：码元数超过 [MAX_LOCATOR_LENGTH]，整段拒绝不裁剪。 */
    LOCATOR_TOO_LONG,
}

/**
 * 出处解析封闭结果族：已解析 / 拒绝两态互斥；已解析仍可能带可缺字段缺失清单。
 * 禁 `null` 字段、禁抛异常、禁静默降级、禁空白态；同输入两次解析逐字段一致。
 */
sealed interface LocatorResult {

    /**
     * 已解析：书名非空；[locator] 为拆解后的定位结构，[missingFields] 为未识别到的
     * 可缺字段（按 [LocatorField] 声明序去重）；书名不在缺失清单内。
     */
    data class Resolved(
        val locator: SourceLocator,
        val missingFields: List<LocatorField>,
    ) : LocatorResult

    /**
     * 拒绝：缺出处 / 出处串超长；[reasonCode] 为封闭原因码，[reason] 为人话留痕，
     * 待补齐后可重试。
     */
    data class Rejected(
        val reasonCode: LocatorReason,
        val reason: String,
    ) : LocatorResult
}

/**
 * 状态机输入事件：解析一行原始出处串；事件本身不可变、不携带可变状态，保证同一事件
 * 两次推进结果确定。
 *
 * @property raw 原始出处自然人话串
 */
data class LocatorResolveEvent(
    val raw: String,
)
