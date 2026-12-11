package io.legado.app.core.quote

import io.legado.app.core.quote.LocatorReason.LOCATOR_TOO_LONG
import io.legado.app.core.quote.LocatorReason.MISSING_SOURCE
import io.legado.app.core.quote.LocatorResult.Rejected
import io.legado.app.core.quote.LocatorResult.Resolved

/**
 * 引文出处定位解析纯函数内核：把一行原始出处串拆成书名 / 卷次 / 回章序号 / 章题四枚结构化
 * 字段；缺字段逐项留痕，书名空白 / 出处串超长走 [LocatorResult] 封闭分支。
 *
 * 为什么存在：下游 [QuoteCitationMachine] 只认结构化 `CitationFields`；本件是它上游的
 * 自然人话出处拆解层，读划词 / 批注带回的一行出处文本，产出 [SourceLocator]，接线层再映射
 * 到 `CitationFields`。本件不补造书名、不拼装成品串、不做模板替换，那些归出处拼装件。
 *
 * 〔口径冻结〕
 * - 书名优先取书名号《》内文本；无书名号时取卷次 / 回章标记之外的首部剩余片段。
 * - 卷次认「卷 + 数字 / 中文数词 / 上 / 下」；回章序号认「第 + 数词 + 回 / 章 / 节 / 折 / 卷」。
 * - 章题取回章序号之后、分隔符之前的剩余片段；无回章序号时章题留空，不从书名里拆题。
 * - 校验顺序固定为：空白闸 → 长度闸 → 书名身份闸；首个失败即返回，保证同输入两次解析
 *   走同一分支、结果确定。
 * - 本件不读平台类型、不起线程、不写文件系统，纯 JVM 可被单测。
 */
object QuoteSourceLocatorResolver {

    /** 书名号内文本捕获：《史记·项羽本纪》 → 「史记·项羽本纪」。 */
    private val BOOK_TITLE_REGEX = Regex("""《([^》]*)》""")

    /** 卷次：卷七 / 卷三 / 卷上 / 卷下，含「卷」字整体回带。 */
    private val VOLUME_REGEX = Regex("""卷\s*[0-9０-９一二三四五六七八九十百千万两上下]+""")

    /** 回 / 章序号：第十二回 / 第三章 / 第五节 / 第一折，含「第」与尾缀整体回带。 */
    private val CHAPTER_REGEX = Regex("""第\s*[0-9０-９一二三四五六七八九十百千]+\s*(?:回|章|节|折|卷)""")

    /** 拆解后用于剥除的分隔符：间隔号、句读标点与各类空白。 */
    private const val SEPARATOR_CHARS = "·，,。；; \t\u3000"

    /**
     * 解析入口：空白闸 → 长度闸 → 书名号 / 卷次 / 回章 / 章题抽取 → 书名身份闸 → 封装结果。
     *
     * @param raw 原始出处自然人话串
     */
    fun resolve(raw: String): LocatorResult {
        if (raw.isBlank()) {
            return Rejected(
                MISSING_SOURCE,
                "出处串为空或纯空白：引文缺少回源出处，无法定位原书",
            )
        }
        if (raw.length > MAX_LOCATOR_LENGTH) {
            return Rejected(
                LOCATOR_TOO_LONG,
                "出处串 ${raw.length} 码元超过上限 $MAX_LOCATOR_LENGTH，整段拒绝不裁剪",
            )
        }

        var remainder = raw
        var bookTitle = ""

        BOOK_TITLE_REGEX.find(raw)?.let { match ->
            bookTitle = match.groupValues[1].trim()
            remainder = remainder.removeRange(match.range)
        }

        val volume = VOLUME_REGEX.find(remainder)?.value?.trim().orEmpty()
        if (volume.isNotEmpty()) {
            remainder = remainder.replaceFirst(volume, "")
        }

        val chapterLabel = CHAPTER_REGEX.find(remainder)?.value?.trim().orEmpty()
        var chapterTitle = ""
        if (chapterLabel.isNotEmpty()) {
            val chapterMatch = CHAPTER_REGEX.find(remainder)
            val tail = if (chapterMatch != null) {
                remainderAfter(remainder, chapterMatch.range.last + 1)
            } else {
                ""
            }
            remainder = remainder.replaceFirst(chapterLabel, "")
            chapterTitle = trimSeparators(tail)
        }
        if (chapterTitle.isBlank()) {
            chapterTitle = ""
        }

        if (bookTitle.isBlank()) {
            bookTitle = trimSeparators(remainder)
        }
        if (bookTitle.isBlank()) {
            return Rejected(
                MISSING_SOURCE,
                "出处串「$raw」拆解后无任何可识别书名，引文缺少回源身份",
            )
        }

        val missingFields = buildList {
            if (volume.isBlank()) add(LocatorField.VOLUME)
            if (chapterLabel.isBlank()) add(LocatorField.CHAPTER)
            if (chapterTitle.isBlank()) add(LocatorField.CHAPTER_TITLE)
        }

        return Resolved(
            locator = SourceLocator(
                bookTitle = bookTitle,
                volume = volume,
                chapterLabel = chapterLabel,
                chapterTitle = chapterTitle,
            ),
            missingFields = missingFields,
        )
    }

    /** 取 [text] 从 [offset] 起的尾部子串；offset 越界时返回空串。 */
    private fun remainderAfter(text: String, offset: Int): String =
        if (offset >= text.length) "" else text.substring(offset)

    /** 剥除首尾分隔符与空白；内部空白不归一（归一归引文摘取件 [QuoteExcerptor]）。 */
    private fun trimSeparators(text: String): String = text.trim { it in SEPARATOR_CHARS }
}
