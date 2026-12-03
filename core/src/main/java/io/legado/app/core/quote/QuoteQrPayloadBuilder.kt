package io.legado.app.core.quote

import io.legado.app.core.quote.QuoteQrPayloadEvent.Build
import io.legado.app.core.quote.QuoteQrPayloadResult.Constructed
import io.legado.app.core.quote.QuoteQrPayloadResult.Rejected
import io.legado.app.core.quote.QuoteQrRejectReason.BOOK_IDENT_EMPTY
import io.legado.app.core.quote.QuoteQrRejectReason.CONTROL_CHAR
import io.legado.app.core.quote.QuoteQrRejectReason.EXCERPT_TOO_LONG_NO_TRUNCATE
import io.legado.app.core.quote.QuoteQrRejectReason.FIELD_ALL_BLANK
import io.legado.app.core.quote.QuoteQrRejectReason.PAYLOAD_TOO_LONG
import io.legado.app.core.quote.QuoteQrRejectReason.POSITION_NEGATIVE

/**
 * 引文二维码载荷构造纯函数内核：把书目标识 / 页码 / 摘要 / 来源标记按固定字段序拼成一条
 * 定界载荷串；字段做最小必要转义（剔软控制字符、反斜杠与分隔符转义），摘要超长时按
 * 「截摘要、保标识与页码」优先策略软裁并回传截短标记，不允许截短则拒绝；成品总长超上限
 * 整单拒绝；任一硬边界走 [QuoteQrPayloadResult] 封闭分支。
 *
 * 为什么存在：分享卡二维码需要一条不依赖排版与平台的紧凑回源串；本件把「字段序怎么定、
 * 控制字符怎么处置、超限在哪道闸拒绝」封进纯 JVM 内核，不读平台类型、不起线程、不写文件
 * 系统，也不做二维码编码；接线层只消费成品串交给二维码库。
 *
 * 〔口径冻结〕
 * - 字段序固定：书目标识 → 页码 → 摘要 → 来源标记；段间用 [QR_PAYLOAD_FIELD_SEPARATOR]
 *   连接，不依赖哈希序或集合遍历序。
 * - 转义：反斜杠 `\` 双写为 `\\`，分隔符 `|` 转义为 `\|`；转义后长度按成品串重算。
 * - 控制字符：软控制（制表 / 换行 / 回车 / 换页 / 退格）从字段内剔除；其余 ISO 控制字符
 *   （NUL / DEL 等 C0 硬控制）不可转义，整单拒绝为 [QuoteQrRejectReason.CONTROL_CHAR]，
 *   不做静默清洗。
 * - 截短策略：额度内只裁摘要，书目标识与页码原样保留；摘要软裁到上限内并附
 *   [QR_PAYLOAD_ELLIPSIS]；标识 / 来源标记过长导致总长超上限时整单拒绝，不继续降级。
 * - 校验顺序固定：硬控制字符 → 标识为空 → 页码为负 → 字段全空 → 摘要超长不允许截短 →
 *   总长超上限；首个失败即返回，保证同输入两次拼装走同一分支、结果确定且幂等。
 */
object QuoteQrPayloadBuilder {

    /** 软控制字符集：字段内直接剔除，不计入成品长度；制表 / 换行 / 回车属排版空白先例口径。 */
    private val SOFT_CONTROLS: Set<Char> = setOf('\t', '\n', '\r', '\u000C', '\u0008')

    /**
     * 构造入口（事件口径）：把 [Build] 事件拆给主入口，复用同一校验与拼装口径。
     *
     * @param event 构造请求事件
     */
    fun build(event: Build): QuoteQrPayloadResult =
        build(event.input, event.allowTruncate)

    /**
     * 构造入口（模型口径）：四条输入 + 是否允许摘要软裁，一次拼装。
     *
     * @param input 书目标识 / 页码 / 摘要 / 来源标记
     * @param allowTruncate 摘要超长时是否允许软裁；`false` 落 [QuoteQrRejectReason.EXCERPT_TOO_LONG_NO_TRUNCATE]
     */
    fun build(input: QuoteQrPayloadInput, allowTruncate: Boolean = true): QuoteQrPayloadResult =
        build(
            bookIdent = input.bookIdent,
            position = input.position,
            excerpt = input.excerpt,
            sourceTag = input.sourceTag,
            allowTruncate = allowTruncate,
        )

    /**
     * 构造入口（散参口径）：调用方直接给四条字段与截短开关；阈值取头部集中常量，便于单测
     * 逐参数夹具。
     */
    fun build(
        bookIdent: String,
        position: Int,
        excerpt: String,
        sourceTag: String,
        allowTruncate: Boolean = true,
    ): QuoteQrPayloadResult {
        val rawFields = listOf(bookIdent, excerpt, sourceTag)
        val hardControlField = rawFields.firstOrNull { field -> field.any(::isHardControl) }
        if (hardControlField != null) {
            return Rejected(
                CONTROL_CHAR,
                "字段含硬控制字符：不可转义的 ISO 控制符出现在字段内，整单拒绝不静默清洗",
            )
        }

        val ident = normalize(bookIdent)
        val keptTag = normalize(sourceTag)
        var keptExcerpt = normalize(excerpt)

        if (ident.isBlank()) {
            return Rejected(BOOK_IDENT_EMPTY, "书目标识为空：归一后纯空白，无回源主体")
        }
        if (position < 0) {
            return Rejected(
                POSITION_NEGATIVE,
                "页码为负：position=$position（须 ≥ 0）",
                requested = position,
            )
        }
        if (keptExcerpt.isBlank() && keptTag.isBlank()) {
            return Rejected(FIELD_ALL_BLANK, "字段数为空：摘要与来源标记归一后双空，无有效可落内容")
        }

        var truncated = false
        if (keptExcerpt.length > QR_PAYLOAD_MAX_EXCERPT_CHARS) {
            if (!allowTruncate) {
                return Rejected(
                    EXCERPT_TOO_LONG_NO_TRUNCATE,
                    "摘要超长：${keptExcerpt.length} 码元超过摘要上限 $QR_PAYLOAD_MAX_EXCERPT_CHARS，且不允许截短",
                    requested = keptExcerpt.length,
                    limit = QR_PAYLOAD_MAX_EXCERPT_CHARS,
                )
            }
            val room = (QR_PAYLOAD_MAX_EXCERPT_CHARS - QR_PAYLOAD_ELLIPSIS.length)
                .coerceAtLeast(0)
            keptExcerpt = keptExcerpt.substring(0, room) + QR_PAYLOAD_ELLIPSIS
            truncated = true
        }

        val escapedIdent = escape(ident)
        val escapedExcerpt = escape(keptExcerpt)
        val escapedTag = escape(keptTag)
        val parts = listOf(escapedIdent, position.toString(), escapedExcerpt, escapedTag)
        val payload = parts.joinToString(QR_PAYLOAD_FIELD_SEPARATOR)

        if (payload.length > QR_PAYLOAD_MAX_TOTAL_CHARS) {
            return Rejected(
                PAYLOAD_TOO_LONG,
                "长度超上限：成品 ${payload.length} 码元超过载荷上限 $QR_PAYLOAD_MAX_TOTAL_CHARS",
                requested = payload.length,
                limit = QR_PAYLOAD_MAX_TOTAL_CHARS,
            )
        }

        return Constructed(payload = payload, length = payload.length, truncated = truncated)
    }

    /**
     * 字段归一：先剔除软控制字符（制表 / 换行 / 回车 / 换页 / 退格），再去首尾空白；硬控制
     * 字符在归一前的扫描闸已整单拒绝，不到这里。
     */
    private fun normalize(raw: String): String =
        raw.filter { it !in SOFT_CONTROLS }.trim()

    /** 硬控制判定：ISO 控制字符且不在软控制剔除集内（NUL / DEL 等不可转义控制符）。 */
    private fun isHardControl(c: Char): Boolean =
        c.isISOControl() && c !in SOFT_CONTROLS

    /**
     * 最小必要转义：反斜杠双写，分隔符前导转义字符；其余字符原样保留。转义后的双字符在
     * 成品长度中各计两码元。
     */
    private fun escape(raw: String): String = buildString {
        raw.forEach { c ->
            when (c) {
                QR_PAYLOAD_ESCAPE_CHAR -> {
                    append(QR_PAYLOAD_ESCAPE_CHAR)
                    append(QR_PAYLOAD_ESCAPE_CHAR)
                }
                QR_PAYLOAD_FIELD_SEPARATOR[0] -> {
                    append(QR_PAYLOAD_ESCAPE_CHAR)
                    append(QR_PAYLOAD_FIELD_SEPARATOR)
                }
                else -> append(c)
            }
        }
    }
}
