package io.legado.app.core.a2.bib2

/**
 * 著录串解析核心件：GB/T 著录项切分、责任者与出版项抽提、缺项标注。
 *
 * 切分口径：题名前以首个句点分隔责任者；方括号内为文献类型；类型后为出版项，
 * 逗号分段，冒号分出版地与出版者；年取四位数字，页码取末冒号之后的数字段。
 * 题名是回源锚点，缺题名整串判 INVALID；其余槽位缺只标注不废串。
 */
object BibParser2 {

    /** 方括号文献类型标识。 */
    private val BRACKET = Regex("\\[([^\\]]+)]")

    /** 不规范分隔符：全角句号、全角冒号、连续两个以上空格。 */
    private val IRREGULAR = Regex("．|：|  +")

    /**
     * 解析一条著录串。
     * @param raw 待解析原文
     */
    fun parse(raw: String): BibRead2 {
        val text = raw.trim()
        if (text.isEmpty()) {
            return BibRead2(
                authors = emptyList(), title = null, docType = null, place = null,
                publisher = null, year = null, pages = null,
                missing = BibMissing2.values().toList(), mark = BibMark2.INVALID, raw = raw,
            )
        }

        val bracket = BRACKET.find(text)
        val head = if (bracket != null) text.substring(0, bracket.range.first) else text
        val tail = if (bracket != null) text.substring(bracket.range.last + 1) else ""
        val docType = bracket?.groupValues?.get(1)?.let { BibNormalize2.normalizeDocType(it) }

        val dotIndex = head.indexOfFirst { it == '.' || it == '．' }
        val authorPart: String
        val titlePart: String
        if (dotIndex >= 0) {
            authorPart = head.substring(0, dotIndex)
            titlePart = head.substring(dotIndex + 1)
        } else {
            authorPart = ""
            titlePart = head
        }
        val authors = BibNormalize2.splitAuthors(authorPart)
        val title = titlePart.trim().ifEmpty { null }

        val segments = tail.split(',', '，')
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        var place: String? = null
        var publisher: String? = null
        if (segments.isNotEmpty()) {
            val pubSeg = segments[0]
            val colon = colonIndex(pubSeg)
            if (colon >= 0) {
                place = pubSeg.substring(0, colon).trim().ifEmpty { null }
                publisher = pubSeg.substring(colon + 1).trim().ifEmpty { null }
            } else {
                publisher = pubSeg.ifEmpty { null }
            }
        }
        val year = BibNormalize2.extractYear(tail)
        val pages = extractPagesAfterLastColon(tail)

        val missing = buildMissing(authors, title, docType, place, publisher, year, pages)
        val mark = when {
            title == null -> BibMark2.INVALID
            IRREGULAR.containsMatchIn(text) -> BibMark2.CLAMPED
            missing.isNotEmpty() -> BibMark2.ASSUMED
            else -> BibMark2.PLAIN
        }

        return BibRead2(
            authors = authors,
            title = title,
            docType = docType,
            place = place,
            publisher = publisher,
            year = year,
            pages = pages,
            missing = missing,
            mark = mark,
            raw = raw,
        )
    }

    private fun colonIndex(seg: String): Int {
        val half = seg.indexOf(':')
        if (half >= 0) return half
        return seg.indexOf('：')
    }

    private fun extractPagesAfterLastColon(tail: String): String? {
        val lastHalf = tail.lastIndexOf(':')
        val lastFull = tail.lastIndexOf('：')
        val cut = maxOf(lastHalf, lastFull)
        val zone = if (cut >= 0) tail.substring(cut + 1) else tail
        return BibNormalize2.extractPages(zone)
    }

    private fun buildMissing(
        authors: List<String>,
        title: String?,
        docType: String?,
        place: String?,
        publisher: String?,
        year: String?,
        pages: String?,
    ): List<BibMissing2> {
        val out = mutableListOf<BibMissing2>()
        if (authors.isEmpty()) out.add(BibMissing2.AUTHOR)
        if (title == null) out.add(BibMissing2.TITLE)
        if (docType == null) out.add(BibMissing2.DOCTYPE)
        if (place == null) out.add(BibMissing2.PLACE)
        if (publisher == null) out.add(BibMissing2.PUBLISHER)
        if (year == null) out.add(BibMissing2.YEAR)
        if (pages == null) out.add(BibMissing2.PAGES)
        return out
    }
}
