package io.legado.app.core.bookmark.batch.move

/**
 * 章节位移器：书签章节号按位移量平移，越界钳到最近有效章。
 *
 * 为什么独立成件：钳位规则是搬章口径的纯算术部分，单列后可单独反例测试
 * （上越界、下越界、区间内、章节总数兜底），合并规则不掺和在这里。
 */
internal object MoveShifter {

    /**
     * 计算单条书签位移后的章节。
     *
     * @param bookmark 待位移书签。
     * @param delta 章节位移量：正为后移，负为前移，0 为原地不动。
     * @param chapterCount 有效章节总数；防御性兜底为不大于 0 时按 1 章处理，避免负上界。
     * @return 位移中间产物：原章、目标章、是否被钳位。
     */
    fun shift(bookmark: MoveBookmark, delta: Int, chapterCount: Int): Shifted {
        val upper = if (chapterCount > 0) chapterCount - 1 else 0
        val raw = bookmark.chapterIndex + delta
        // 钳位到 [0, upper]：越界取最近有效章，不取模、不抛异常、不留负章号。
        val target = raw.coerceIn(0, upper)
        return Shifted(
            fromChapter = bookmark.chapterIndex,
            toChapter = target,
            clamped = raw != target,
        )
    }

    /** 位移中间产物：原章、目标章、钳位标记；不对外暴露。 */
    internal data class Shifted(
        val fromChapter: Int,
        val toChapter: Int,
        val clamped: Boolean,
    )
}
