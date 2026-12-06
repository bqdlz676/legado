package io.legado.app.core.reading.page.pos

/**
 * 锚点串形编解码：`v1:<bookId>:<chapter>:<char>:<page>`。
 *
 * 〔回落口径〕null / 空白 / 段数不足 / 版本不符 / 任一下标非数字，一律回落
 * [ReadAnchor.invalid]，不抛异常、不保留半截字段。bookId 口径不含冒号（既有身份键约束），
 * 冒号只作段分隔；非法锚编码返空串，解码侧再按非法回落。
 */
object AnchorCodec {

    private const val VERSION = "v1"
    private const val SEGMENT_COUNT = 5

    /** 编码；锚点非法时返空串。 */
    fun encode(anchor: ReadAnchor): String {
        if (!anchor.isValid) return ""
        return listOf(
            VERSION,
            anchor.bookId,
            anchor.chapterIndex.toString(),
            anchor.charIndex.toString(),
            anchor.pageIndex.toString(),
        ).joinToString(":")
    }

    /** 解码；任何脏输入回落非法锚，不抛异常。 */
    fun decode(raw: String?): ReadAnchor {
        if (raw.isNullOrBlank()) return ReadAnchor.invalid()
        val parts = raw.trim().split(":")
        if (parts.size != SEGMENT_COUNT) return ReadAnchor.invalid()
        if (parts[0] != VERSION) return ReadAnchor.invalid()

        val bookId = parts[1]
        if (bookId.isBlank()) return ReadAnchor.invalid()
        val chapter = parts[2].toIntOrNull() ?: return ReadAnchor.invalid()
        val charIndex = parts[3].toIntOrNull() ?: return ReadAnchor.invalid()
        val pageIndex = parts[4].toIntOrNull() ?: return ReadAnchor.invalid()

        val anchor = ReadAnchor(bookId, chapter, charIndex, pageIndex)
        return if (anchor.isValid) anchor else ReadAnchor.invalid()
    }
}
