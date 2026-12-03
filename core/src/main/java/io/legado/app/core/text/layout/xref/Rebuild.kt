package io.legado.app.core.text.layout.xref

/**
 * 章内重建结果。
 *
 * @property charOffset 重建后的章内字偏移；找不到时为章首 0。
 * @property clamped 搜索窗口参数非法（0 或负）回落默认值；重建偏移本身不再二次钳制。
 * @property fallbackHead 稳定键与引文片段在章内都找不到，降级到章首，不抛空指针。
 * @property ambiguous 多处命中，已取最靠近原偏移者；仍存歧义，上层可再扩 excerpt 消歧。
 * @property hitCount 参与取舍的命中条数。
 */
data class RebuildResult(
    val charOffset: Int,
    val clamped: Boolean,
    val fallbackHead: Boolean,
    val ambiguous: Boolean,
    val hitCount: Int,
)

/**
 * 重排后按稳定键在章文本内重新定位字偏移。
 *
 * 〔重建口径〕先取 stableKey 命中；stableKey 为空退而用 excerpt 命中。命中多条时以原偏移
 * 为圆心就近取一条；一条都找不到才降级章首。窗口 [windowChars] 是原偏移两侧的搜索半径，
 * 为 0 或负时回落默认 200 字并标 [RebuildResult.clamped]。
 */
object Rebuild {

    /** 窗口非法时的默认搜索半径（字）。 */
    const val DEFAULT_WINDOW_CHARS: Int = 200

    /**
     * 在章文本内重建偏移。
     *
     * @param anchor 待重建锚；[XrefAnchor.charOffset] 作为就近取舍的原偏移。
     * @param chapterText 锚所在章当前正文。
     * @param windowChars 原偏移两侧搜索半径；<=0 回落 [DEFAULT_WINDOW_CHARS]。
     */
    fun rebuild(
        anchor: XrefAnchor,
        chapterText: String,
        windowChars: Int,
    ): RebuildResult {
        val window: Int
        val clamped: Boolean
        if (windowChars <= 0) {
            window = DEFAULT_WINDOW_CHARS
            clamped = true
        } else {
            window = windowChars
            clamped = false
        }

        val needle = anchor.stableKey.ifBlank { anchor.excerpt }
        if (needle.isEmpty() || chapterText.isEmpty()) {
            return RebuildResult(0, clamped, fallbackHead = true, ambiguous = false, hitCount = 0)
        }

        val all = occurrences(chapterText, needle)
        if (all.isEmpty()) {
            return RebuildResult(0, clamped, fallbackHead = true, ambiguous = false, hitCount = 0)
        }

        val orig = anchor.charOffset.coerceIn(0, chapterText.lastIndex)
        val withinRadius = all.filter { kotlin.math.abs(it - orig) <= window }
        val candidates = if (withinRadius.isEmpty()) all else withinRadius

        val picked = candidates.minWith(
            compareBy({ kotlin.math.abs(it - orig) }, { it }),
        )
        val ambiguous = candidates.size > 1
        return RebuildResult(
            charOffset = picked,
            clamped = clamped,
            fallbackHead = false,
            ambiguous = ambiguous,
            hitCount = candidates.size,
        )
    }

    /** 列出 needle 在文本内的全部起点（允许重叠命中，便于叠字/叠词场景就近取舍）。 */
    private fun occurrences(text: String, needle: String): List<Int> {
        val hits = mutableListOf<Int>()
        var from = 0
        while (from <= text.lastIndex) {
            val at = text.indexOf(needle, from)
            if (at < 0) break
            hits += at
            from = at + 1
        }
        return hits
    }
}
