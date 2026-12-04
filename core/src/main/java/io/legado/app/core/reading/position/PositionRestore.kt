package io.legado.app.core.reading.position

/**
 * 换排版后位置恢复：旧排版段长与新排版段长两套拓扑之间，按「全局字符位」把旧锚换算到新拓扑。
 *
 * 〔为什么按全局字符位换算〕字号 / 行距 / 分页变化不改文字本身，但段的切分与段长会变；
 * 直接沿用旧段号会漂到相邻段。先把旧锚折成旧拓扑内的全局字符序号，再在新拓扑里按段长
 * 递减落段，落点对两套分段都中立。
 *
 * 〔近似口径〕换算可执行，但锚点所在章 / 段 / 偏移或段长在新拓扑对不上 → [Restored.approx]
 * = true，上层按约值回显（不承诺逐字钉回）；旧锚在旧拓扑已不存在、段长查询落空、新拓扑为空
 * → 换算不可执行，原样返回旧锚并标 approx，禁内核猜一个新落点。
 */
object PositionRestore {

    /**
     * 恢复结果：[position] 为新拓扑落点（不可换算时为原锚）；[approx] = true 表示约值；
     * [reason] 为中文短句原因，可直接回显给用户核对。
     */
    data class Restored(
        val position: ReadPosition,
        val approx: Boolean,
        val reason: String? = null,
    )

    /**
     * 旧锚换算到新排版拓扑。
     *
     * @param pos 旧排版保存的位置
     * @param oldBounds 旧排版拓扑（段数 + 段长注入）
     * @param newBounds 新排版拓扑（段数 + 段长注入）
     */
    fun convert(
        pos: ReadPosition,
        oldBounds: PositionBounds,
        newBounds: PositionBounds,
    ): Restored {
        if (newBounds.chapterCount == 0) {
            return Restored(pos, approx = true, reason = "新排版拓扑为空，无法换算，保留原锚")
        }

        val oldGlobal = globalOffset(pos, oldBounds) ?: return Restored(
            position = pos,
            approx = true,
            reason = "旧锚在旧拓扑章 / 段缺失或偏移越界，保留原锚",
        )

        val landed = locate(oldGlobal, newBounds, pos.bookId) ?: return Restored(
            position = newBounds.lastPosition(pos.bookId),
            approx = true,
            reason = "旧锚字符位超出新排版总字数，落新书末段",
        )

        val segmentKept = landed.chapterIndex == pos.chapterIndex &&
            landed.paragraphIndex == pos.paragraphIndex &&
            landed.charOffset == pos.charOffset
        val lengthKept = newBounds.lengthOf(landed.chapterIndex, landed.paragraphIndex) ==
            oldBounds.lengthOf(pos.chapterIndex, pos.paragraphIndex)
        if (segmentKept && lengthKept) {
            return Restored(landed, approx = false)
        }
        return Restored(
            position = landed,
            approx = true,
            reason = "两套排版段长 / 分段不一致，按全局字符位换算，落点为约值",
        )
    }

    /** 旧锚折成旧拓扑全局字符序号；章 / 段缺失或偏移越界返 null。 */
    private fun globalOffset(pos: ReadPosition, bounds: PositionBounds): Long? {
        if (pos.chapterIndex < 0 || pos.chapterIndex >= bounds.chapterCount) return null
        if (pos.paragraphIndex < 0 || pos.paragraphIndex >= bounds.paragraphCount(pos.chapterIndex)) {
            return null
        }
        val segmentLength = bounds.lengthOf(pos.chapterIndex, pos.paragraphIndex)
        if (pos.charOffset < 0 || pos.charOffset > segmentLength) return null

        var acc = 0L
        for (chapter in 0 until pos.chapterIndex) {
            for (paragraph in 0 until bounds.paragraphCount(chapter)) {
                acc += bounds.lengthOf(chapter, paragraph)
            }
        }
        for (paragraph in 0 until pos.paragraphIndex) {
            acc += bounds.lengthOf(pos.chapterIndex, paragraph)
        }
        return acc + pos.charOffset
    }

    /** 全局字符序号在新拓扑落段；超出总字数返 null。 */
    private fun locate(global: Long, bounds: PositionBounds, bookId: String): ReadPosition? {
        var rest = global
        for (chapter in 0 until bounds.chapterCount) {
            for (paragraph in 0 until bounds.paragraphCount(chapter)) {
                val length = bounds.lengthOf(chapter, paragraph).toLong()
                if (rest < length) {
                    return ReadPosition(bookId, chapter, paragraph, rest.toInt())
                }
                rest -= length
            }
        }
        return null
    }
}
