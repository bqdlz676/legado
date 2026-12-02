package io.legado.app.core.quote

/**
 * 引文出处标注模型与封闭状态族：承载书名 / 章节名 / 位置进度 / 可选作者四枚身份字段，
 * 以及模板拼装后的互斥结论（已拼装 / 降级拼装 / 拒绝）与输入事件。
 *
 * 为什么存在：WB09 [QuoteExcerptor] 只摘选区、WB38 [QuoteWindowCutter] 只裁上下文窗口、
 * WB47 [QuoteFootnoteIndexer] 只管脚注编号；分享卡 / 批注需要一行「书名 · 章节 · 进度」
 * 出处串，其模板占位符替换、缺字段降级留痕、畸形模板拒绝由本件封进纯 JVM 模型层。本件
 * 不持有平台类型、不读时钟与全局状态，core 零 `android.*` / `androidx.*` /
 * `io.legado.app.ui.*` import。
 *
 * 〔字段口径〕
 * - 书名是引文回源身份，空白即拒绝（[CitationRejectReason.EMPTY_BOOK]），不补默认书名。
 * - 章节名 / 位置进度 / 作者为可缺字段；缺失不静默留空，而是在 [CitationResult.Degraded]
 *   的 [CitationResult.Degraded.missingFields] 中逐项留痕。
 * - 判定「有值」以 `isBlank()` 为准：纯空白视同缺失，与既有件空白口径一致。
 */

/**
 * 模板长度上限（码元数）：模板超过该值整段拒绝为 [CitationRejectReason.TEMPLATE_TOO_LONG]，
 * 不做前缀截断。
 *
 * 兜底取值：规格 `docs/落文-规格切片/切片-25-卡片设计规格.md:48` 只给定稿字号「出处 10sp
 * 石青横排」，未给模板字数上限；对齐同包 [QuoteExcerptor.MAX_EXCERPT_CHARS] = 120 的
 * 既有摘录长度先例（`core/src/main/java/io/legado/app/core/quote/QuoteExcerptor.kt:30`），
 * 跨件口径不另立数字。
 */
const val MAX_CITATION_TEMPLATE_LENGTH: Int = 120

/**
 * 书名落串长度上限（码元数）：超过该值软截断到上限并附省略号，截断标记随结果回带，
 * 不静默丢尾。
 *
 * 兜底取值：规格未单列出处行书名字数；对齐 `core/compute/BookPlateLayout.kt:48`
 * `MAX_TITLE_CHARS = 24` 的书名长度先例，出处行与书脊签同属短标题场景。
 */
const val MAX_CITATION_BOOK_TITLE_LENGTH: Int = 24

/** 书名超长截断时追加的省略号；单码元，计入落串长度。 */
const val CITATION_ELLIPSIS: String = "…"

/** 占位符名：书名；模板写作 `{book}`。 */
const val PLACEHOLDER_BOOK: String = "book"

/** 占位符名：章节名；模板写作 `{chapter}`。 */
const val PLACEHOLDER_CHAPTER: String = "chapter"

/** 占位符名：位置进度（章节序号 / 百分比 / 段号等人话定位）；模板写作 `{progress}`。 */
const val PLACEHOLDER_PROGRESS: String = "progress"

/** 占位符名：作者（可选字段）；模板写作 `{author}`。 */
const val PLACEHOLDER_AUTHOR: String = "author"

/**
 * 出处身份字段枚举：枚举名即结果回源键，[placeholder] 与模板占位符名一一对应；别处
 * 不许另造字段别名。
 *
 * @property placeholder 模板中使用的占位符名（不含花括号）
 * @property label 人话标签，供拒绝 / 降级留痕文案直接取用
 */
enum class CitationField(
    val placeholder: String,
    val label: String,
) {

    /** 书名；回源身份字段，空白即拒绝。 */
    BOOK(PLACEHOLDER_BOOK, "书名"),

    /** 章节名；可缺字段，缺失走降级留痕。 */
    CHAPTER(PLACEHOLDER_CHAPTER, "章节名"),

    /** 位置进度；可缺字段，缺失走降级留痕。 */
    PROGRESS(PLACEHOLDER_PROGRESS, "位置进度"),

    /** 作者；可选字段，缺失走降级留痕。 */
    AUTHOR(PLACEHOLDER_AUTHOR, "作者"),
    ;

    public companion object {

        /**
         * 按占位符名反查字段；未命中返回 null（调用方据此判未知占位符拒绝）。
         *
         * @param placeholder 不含花括号的占位符名
         */
        public fun fromPlaceholder(placeholder: String): CitationField? =
            values().firstOrNull { it.placeholder == placeholder }
    }
}

/**
 * 出处身份输入：四枚字段由调用方给定，本件不补造书名 / 章名；纯空白视同缺失。
 *
 * @property bookTitle 书名；空白落 [CitationRejectReason.EMPTY_BOOK]
 * @property chapterTitle 章节名；无章名可传空串，按进度定位
 * @property progress 位置进度人话（段号 / 章节序号 / 百分比等）；无定位传空串
 * @property author 作者；可选，缺省空串按缺失处理
 */
data class CitationFields(
    val bookTitle: String,
    val chapterTitle: String,
    val progress: String,
    val author: String = "",
)

/**
 * 拒绝原因码：封闭枚举，区分书名空白 / 未知占位符 / 模板超长，禁裸字符串兜底、禁把
 * 畸形模板与身份缺失混进同一分支。
 */
enum class CitationRejectReason {

    /** 书名空白：回源身份缺失，引文无法定位回原书。 */
    EMPTY_BOOK,

    /** 未知占位符：模板出现四枚合法占位符之外的 `{name}`；占位符名随结果回带。 */
    UNKNOWN_PLACEHOLDER,

    /** 模板超长：模板长度超过 [MAX_CITATION_TEMPLATE_LENGTH]，整段拒绝不截断。 */
    TEMPLATE_TOO_LONG,
}

/**
 * 引文出处拼装封闭结果族：已拼装 / 降级拼装 / 拒绝三态互斥，禁 `null` 字段、禁抛异常、
 * 禁静默降级、禁空白态；同输入两次调用逐字段一致。
 */
sealed interface CitationResult {

    /**
     * 已拼装：模板引用的字段全部有值，[text] 为最终出处串；[usedFields] 为实际落串的
     * 字段（按模板首现序去重）；[bookTruncated] 为书名是否被超长截断。
     */
    data class Assembled(
        val text: String,
        val usedFields: List<CitationField>,
        val bookTruncated: Boolean,
    ) : CitationResult

    /**
     * 降级拼装：部分可缺字段缺失，成品仍按模板落出，缺失项逐项记入 [missingFields]
     * （按模板首现序去重）；缺失占位符从成品省略，但模板原有的顿号 / 括号等分隔符原样
     * 保留。[bookTruncated] 为书名是否被超长截断。
     */
    data class Degraded(
        val text: String,
        val missingFields: List<CitationField>,
        val bookTruncated: Boolean,
    ) : CitationResult

    /**
     * 拒绝：书名空白 / 未知占位符 / 模板超长；[reasonCode] 为封闭原因码，[reason] 为人话
     * 留痕，待补齐后可重试；[unknownPlaceholder] 仅未知占位符分支携带原始占位符名。
     */
    data class Rejected(
        val reasonCode: CitationRejectReason,
        val reason: String,
        val unknownPlaceholder: String? = null,
    ) : CitationResult
}

/**
 * 状态机输入事件：拼装一次出处串；事件本身不可变、不携带可变状态，保证同一事件序列
 * 两次推进结果确定。
 */
sealed interface CitationEvent {

    /**
     * 拼装请求：[template] 为含 `{book}` / `{chapter}` / `{progress}` / `{author}`
     * 占位符的模板，[fields] 为出处身份字段。
     */
    data class Assemble(
        val template: String,
        val fields: CitationFields,
    ) : CitationEvent
}
