package io.legado.app.core.share.content

/**
 * 摘录序列装配：把选中的多条摘录拼成一份 [ShareContent]；多段之间留空行口径，
 * 超长按字符上限切成有序分块。
 *
 * 为什么归 core：装配顺序、空行口径、超限分片是纯规则，不碰存储 / 网络 / UI；
 * 本件不读时钟、不读全局状态，不 import `android.*` 与 `io.legado.app.ui.*`
 * （纯度闸 `data_scripts/check-core-purity.py` 机械判红）。摘录的锚定 / 去重 /
 * 线程归 `core/annotate/` 既有件，本件只消费已经钉稳的摘录纯数据，不重写那些能力。
 *
 * 〔口径冻结〕
 * - 每条摘录出一段正文：摘录原文一段；批注非空时另起一段「批注：…」，顺序随摘录。
 * - 段间空行由排版件渲染，本件段落表内不含空串；段落顺序即入参摘录顺序，不重排。
 * - 超限按段落级贪心切块：装得下就并入当前块，装不下另起一块；单段自身超上限时
 *   按字数硬切，切口留「…」痕迹，不静默丢字。
 * - 出处行取首条摘录的书名 / 章节 / 进度，经 [ShareCite] 回落渲染；落款只挂末块。
 * - 摘录为空、全段空白、上限非法均为显式封闭分支 [AssembleOutcome.Rejected]，
 *   禁 `null` 兜底、禁默认值降级。
 */
object ShareAssemble {

    /** 单份内容默认字符上限（字）；超过即按段落级分片，避免单次分享文本过长。 */
    const val DEFAULT_MAX_CHARS: Int = 1000

    /** 摘录输入条目（不可变纯数据；字段对齐 `core/annotate/AnnotationExport.ExportAnnotation`）。 */
    data class Excerpt(
        val bookTitle: String,
        val chapterIndex: Int,
        val chapterTitle: String,
        val excerpt: String,
        val note: String,
        val progressLabel: String,
    )

    /**
     * 装配封闭结果：已成份（可能含多分块）/ 数据不足 两态互斥，禁 `null`。
     */
    sealed interface AssembleOutcome {

        /**
         * 装配成功：[content] 为首块（整篇视图）；[chunks] 为按上限切出的有序分块，
         * 单块未超限时 `chunks` 只含 `content` 本身。
         */
        data class Assembled(
            val content: ShareContent,
            val chunks: List<ShareContent>,
        ) : AssembleOutcome

        /** 数据不足 / 上限非法：[reason] 为可读中文短句，待补齐后可重试。 */
        data class Rejected(val reason: String) : AssembleOutcome
    }

    /**
     * 装配入口：校验 → 抽段落 → 出处渲染 → 超限分片 → 组装分块。
     *
     * 纯函数、确定性：同一入参两次调用结果逐字段一致；不就地改动入参列表。
     *
     * @param excerpts 选中摘录序列；顺序即展示顺序。
     * @param title 标题；空串表示无标题。
     * @param signature 落款；只挂末块，空串表示无落款。
     * @param maxChars 单块字符上限；< 1 为非法上限。
     */
    fun assemble(
        excerpts: List<Excerpt>,
        title: String,
        signature: String,
        maxChars: Int = DEFAULT_MAX_CHARS,
    ): AssembleOutcome {
        if (excerpts.isEmpty()) {
            return AssembleOutcome.Rejected("摘录数为 0，无内容可装配")
        }
        if (maxChars < 1) {
            return AssembleOutcome.Rejected("字符上限 $maxChars 非法（须 ≥ 1）")
        }

        val paragraphs = mutableListOf<String>()
        for (item in excerpts) {
            val text = item.excerpt.trim()
            if (text.isNotEmpty()) paragraphs += text
            val note = item.note.trim()
            if (note.isNotEmpty()) paragraphs += "批注：$note"
        }
        if (paragraphs.all { it.isBlank() }) {
            return AssembleOutcome.Rejected("摘录与批注全部为空白，无正文可装配")
        }

        val first = excerpts.first()
        val cite = ShareCite.render(
            bookTitle = first.bookTitle,
            chapterIndex = first.chapterIndex,
            chapterTitle = first.chapterTitle,
            progressLabel = first.progressLabel,
        )

        val chunks = splitParagraphs(paragraphs, maxChars)
        val total = chunks.size
        val built = chunks.mapIndexed { index, part ->
            ShareContent(
                title = if (index == 0) title else continuationTitle(title, index + 1, total),
                paragraphs = part,
                cite = if (index == 0) cite else "",
                signature = if (index == total - 1) signature else "",
            )
        }
        return AssembleOutcome.Assembled(content = built.first(), chunks = built)
    }

    /** 续块标题：原标题 +「（续 i/n）」；原标题为空时只留续块标记。 */
    private fun continuationTitle(title: String, index: Int, total: Int): String {
        val suffix = "（续 $index/$total）"
        return if (title.isBlank()) suffix else title + suffix
    }

    /**
     * 段落级贪心分片：当前块装得下下一段就并入，装不下另起一块；单段超上限按字数硬切，
     * 切口补「…」留痕。返回的每块段落表自身字数 ≤ [maxChars]。
     */
    private fun splitParagraphs(paragraphs: List<String>, maxChars: Int): List<List<String>> {
        val chunks = mutableListOf<MutableList<String>>()
        var current = mutableListOf<String>()
        var currentCount = 0
        for (paragraph in paragraphs) {
            val pieces = hardSplit(paragraph, maxChars)
            for (piece in pieces) {
                if (currentCount + piece.length > maxChars && current.isNotEmpty()) {
                    chunks += current
                    current = mutableListOf()
                    currentCount = 0
                }
                current += piece
                currentCount += piece.length
            }
        }
        if (current.isNotEmpty()) chunks += current
        return chunks
    }

    /** 单段硬切：段长 ≤ 上限整段返回；超限按 [maxChars] 切片，非末片预留一字给「…」留痕。 */
    private fun hardSplit(paragraph: String, maxChars: Int): List<String> {
        if (paragraph.length <= maxChars) return listOf(paragraph)
        val out = mutableListOf<String>()
        var cursor = 0
        while (cursor < paragraph.length) {
            val last = cursor + maxChars >= paragraph.length
            val end = if (last) paragraph.length else (cursor + maxChars - 1).coerceAtLeast(cursor + 1)
            val slice = paragraph.substring(cursor, end)
            out += if (last) slice else slice + "…"
            cursor = end
        }
        return out
    }
}
