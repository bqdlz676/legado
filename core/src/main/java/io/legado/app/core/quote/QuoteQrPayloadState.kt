package io.legado.app.core.quote

/**
 * 引文二维码载荷构造模型与封闭状态族：承载书目标识 / 页码（或千分位）/ 引文片段摘要 /
 * 来源标记四条输入字段，以及构造后的互斥结论（已构造 / 拒绝）与输入事件。
 *
 * 为什么存在：分享卡落二维码前需要一条机器可读的紧凑载荷串回源到具体引文；本件只固定
 * 「字段是什么、阈值是多少、拒绝分哪几类」，固定字段序拼装、控制字符处置、分隔符转义与
 * 摘要截短由 [QuoteQrPayloadBuilder] 纯函数内核推进。本件不持有平台类型、不读时钟与全局
 * 状态，core 零 `android.*` / `androidx.*` / `io.legado.app.ui.*` import，纯 JVM 可被单测；
 * 本件只做字符串拼装，不做二维码编码，编码 / 扫码归接线层。
 *
 * 〔分域口径（W22）〕
 * - [QuoteShareComposer] / [QuoteShareState]：分享文案，只出人类可读文本（正文 / 出处 /
 *   署名三段换行串）；本件出机器可读定界载荷，字段定序、转义与长度闸口径互不替代。
 * - [io.legado.app.core.share.ShareCodec]：分享参数可逆编解码（书 id + 章序号 + 偏移 +
 *   版本，长度前缀记录 + URL-safe Base64 + 校验位，可回读）；本件为单向装配的引文载荷，
 *   不含版本号与校验位，不提供解码。
 * - [QuoteCitationMachine] / [QuoteCitationState]：引注格式模板；[QuoteClipCompleter]：
 *   选区边界补全；均不在本件域内。
 *
 * 〔字段口径〕
 * - 判定「有值」以 `isBlank()` 为准：纯空白视同缺失，与同包既有件空白口径一致。
 * - 字符口径为码元数（`String.length`），与同包偏移 / 长度口径一致，不按字节。
 * - 字段顺序固定：书目标识 → 页码 → 摘要 → 来源标记；改动顺序即既有载荷不可回源，禁调。
 */

/**
 * 载荷总长度上限（码元数，含转义后的反斜杠与字段分隔符）：拼装成品超过该值整单拒绝，
 * 不在内部继续降级。
 *
 * 取值依据（W21）：规格 `docs/落文-规格切片/切片-25-卡片设计规格.md:47-48`（§十 分享卡片）
 * 只给定稿字号与导出规则，未单列二维码载荷字数；兜底对齐同仓既有分享串先例
 * `core/src/main/java/io/legado/app/core/share/ShareCodec.kt:51`
 * `MAX_TOKEN_LENGTH = 512`（分享串进链接 / 口令 / 二维码的总长闸），跨件取同一量级。
 */
const val QR_PAYLOAD_MAX_TOTAL_CHARS: Int = 512

/**
 * 引文片段摘要长度上限（码元数，转义前口径）：摘要超过该值时，允许截短则按本值软裁并
 * 附省略号，不允许截短则整单拒绝。
 *
 * 取值依据（W21）：对齐同包 [QuoteExcerptor.MAX_EXCERPT_CHARS] = 120
 * （`core/src/main/java/io/legado/app/core/quote/QuoteExcerptor.kt:30`）的摘录软上限先例；
 * 规格未单列二维码摘要字数，跨件不另立数字。
 */
const val QR_PAYLOAD_MAX_EXCERPT_CHARS: Int = 120

/** 字段间固定分隔符：四字段各占一段，字段内出现该字符须转义后入串。 */
const val QR_PAYLOAD_FIELD_SEPARATOR: String = "|"

/** 转义字符：字段内反斜杠与分隔符均以前导本字符转义；长度计入成品码元数。 */
const val QR_PAYLOAD_ESCAPE_CHAR: Char = '\\'

/** 摘要软裁时追加的省略号；单码元，计入摘要落串长度。 */
const val QR_PAYLOAD_ELLIPSIS: String = "…"

/**
 * 二维码载荷四条输入：书目标识不可缺，页码为非负整数，摘要与来源标记可缺（双空落
 * [QuoteQrRejectReason.FIELD_ALL_BLANK]）。
 *
 * @property bookIdent 书目标识（稳定书 id / 书名键）；纯空白落 [QuoteQrRejectReason.BOOK_IDENT_EMPTY]
 * @property position 页码或千分位；负数落 [QuoteQrRejectReason.POSITION_NEGATIVE]，0 为合法下界
 * @property excerpt 引文片段摘要；超长按截短口径处理
 * @property sourceTag 来源标记（章节 / 章节序号等短标记）；可缺
 */
data class QuoteQrPayloadInput(
    val bookIdent: String,
    val position: Int,
    val excerpt: String,
    val sourceTag: String,
)

/**
 * 拒绝原因码：封闭枚举，区分标识为空 / 页码为负 / 字段全空 / 摘要超长且不允许截短 /
 * 总长超上限 / 字段含硬控制字符；禁裸字符串兜底、禁把不同边界混进同一分支。
 */
enum class QuoteQrRejectReason {

    /** 书目标识为空：归一后纯空白，无回源主体。 */
    BOOK_IDENT_EMPTY,

    /** 页码为负：position < 0，定位坐标不合法。 */
    POSITION_NEGATIVE,

    /** 字段数为空：摘要与来源标记归一后双空，四条字段无有效可落内容。 */
    FIELD_ALL_BLANK,

    /** 摘要超长且不允许截短：摘要超过 [QR_PAYLOAD_MAX_EXCERPT_CHARS]，调用方禁止软裁。 */
    EXCERPT_TOO_LONG_NO_TRUNCATE,

    /** 长度超上限：转义并截短后的成品超过 [QR_PAYLOAD_MAX_TOTAL_CHARS]，整单拒绝。 */
    PAYLOAD_TOO_LONG,

    /** 字段含控制字符：文本字段出现不可转义的硬控制字符（NUL / DEL 及其余 C0 控制符）。 */
    CONTROL_CHAR,
}

/**
 * 二维码载荷构造封闭结果族：已构造 / 拒绝两态互斥，禁 `null` 字段、禁抛异常、禁静默降级、
 * 禁空白态；同输入两次调用逐字段一致。
 */
sealed interface QuoteQrPayloadResult {

    /**
     * 已构造：[payload] 为固定字段序拼装后的定界载荷串；[length] 为成品码元数（恒 ≤
     * [QR_PAYLOAD_MAX_TOTAL_CHARS]）；[truncated] 为摘要是否被软裁并附省略号。
     */
    data class Constructed(
        val payload: String,
        val length: Int,
        val truncated: Boolean,
    ) : QuoteQrPayloadResult

    /**
     * 拒绝：标识为空 / 页码为负 / 字段全空 / 摘要超长不允许截短 / 总长超上限 / 硬控制字符；
     * [reasonCode] 为封闭原因码，[reason] 为人话留痕，待补齐后可重试；[requested] / [limit]
     * 携带超限上下文（请求长度 / 守卫上限），无上下文时为 0。
     */
    data class Rejected(
        val reasonCode: QuoteQrRejectReason,
        val reason: String,
        val requested: Int = 0,
        val limit: Int = 0,
    ) : QuoteQrPayloadResult
}

/**
 * 状态机输入事件：构造一次二维码载荷；事件本身不可变、不携带可变状态，保证同一事件序列
 * 两次推进结果确定。
 */
sealed interface QuoteQrPayloadEvent {

    /**
     * 构造请求：[input] 为四条输入字段，[allowTruncate] 为摘要超长时是否允许软裁；
     * 事件入口与直调入口复用同一校验与拼装口径。
     */
    data class Build(
        val input: QuoteQrPayloadInput,
        val allowTruncate: Boolean = true,
    ) : QuoteQrPayloadEvent
}
