package io.legado.app.core.reading.position

/**
 * 位置稳定序列化：一行 `book|ch|pg|off`，供持久化 / 跨进程传输；解析容错但不猜脏值。
 *
 * 〔容错口径〕段缺失补 0（老存档只存了章 / 段时向后兼容）；书号为空、任一段在位却非数字、
 * 分段数超出四段 → [parse] 返 null，由上层落「无存档进度」分支，禁把脏串当 0 静默读入。
 */
object PositionKey {

    private const val SEPARATOR = '|'
    private const val SEGMENT_COUNT = 4

    /** 序列化为一行 `book|ch|pg|off`；字段顺序与 [ReadPosition] 字典序一致。 */
    fun encode(pos: ReadPosition): String =
        "${pos.bookId}$SEPARATOR${pos.chapterIndex}$SEPARATOR" +
            "${pos.paragraphIndex}$SEPARATOR${pos.charOffset}"

    /**
     * 反序列化：缺段补 0，脏串返 null。缺段指该段未出现或为空串；在位段非整数即脏串。
     */
    fun parse(key: String?): ReadPosition? {
        if (key.isNullOrBlank()) return null
        val parts = key.trim().split(SEPARATOR)
        if (parts.size > SEGMENT_COUNT) return null

        val book = parts[0].trim()
        if (book.isEmpty()) return null

        val chapter = numberedSegment(parts, 1) ?: return null
        val paragraph = numberedSegment(parts, 2) ?: return null
        val offset = numberedSegment(parts, 3) ?: return null
        return ReadPosition(book, chapter, paragraph, offset)
    }

    /** 缺段 / 空段补 0；在位段非数字返 null（脏串交上层判失档）。 */
    private fun numberedSegment(parts: List<String>, index: Int): Int? {
        val raw = parts.getOrNull(index)?.trim() ?: return 0
        if (raw.isEmpty()) return 0
        return raw.toIntOrNull()
    }
}
