package io.legado.app.core.reading.gauge.mark

/**
 * 章界标记：章序 [chapter] + 条上位置 [position]（0..1 比值）+ 是否已读 [read]；不可变纯数据。
 *
 * 〔口径〕
 * - 章序 < 0 即非法：[of] 回落 [Invalid] 哨兵，不抛异常；非法标记不进合并、不进标注。
 * - 位置非有限回落 0；有限值钳 [0,1]，端点含等号。
 * - 已读标记是合并避让的保留对象（见 [MarkCollapse]），与位置口径正交。
 */
data class ChapterMark(
    val chapter: Int,
    val position: Double,
    val read: Boolean,
    val valid: Boolean,
) {

    companion object {
        /** 非法哨兵：章序 -1、位置 0、未读、[valid] = false；全层共用同一实例。 */
        val Invalid: ChapterMark = ChapterMark(-1, 0.0, false, false)

        /** 组装并钳制；章序为负回落 [Invalid]，位置脏值贴到最近合法比值。 */
        fun of(chapter: Int, position: Double, read: Boolean): ChapterMark {
            if (chapter < 0) return Invalid
            val p = if (position.isFinite()) position.coerceIn(0.0, 1.0) else 0.0
            return ChapterMark(chapter, p, read, true)
        }
    }
}
