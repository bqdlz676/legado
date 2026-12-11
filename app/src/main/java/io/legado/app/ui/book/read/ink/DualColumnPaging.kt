package io.legado.app.ui.book.read.ink

/**
 * 双列对照的翻页算术（长计划 N-026 的纯逻辑层）。
 *
 * 为什么双列要「各自独立」而不是「共用页号」：左列是原书、右列是对照，
 * 两列章节长度常常不同（对照本可能少一段注、多一段译）。共用一个页号会让短的那列
 * 一翻就到底、长的那列永远对不上，用户看到的是「两列同时在错」。
 *
 * 三条口径与反例：
 *  1. **单列翻页只动自己**：翻左列绝不改变右列页码（否则用户找不到刚才那一段）；
 *  2. **换字号后按字符偏移重对齐**：两列各自页数都变了，唯一稳定的锚是偏移；
 *     若按「比例」对齐，短列的 50% 与长列的 50% 不是同一句话；
 *  3. **两列都可越界夹取**：末列再往下翻停在末页，不出现空白页。
 *
 * 渲染与取色仍在阻塞段 B-5（需壳层双列容器 + 视觉线给石青色），本件只保证页码算术正确。
 */
object DualColumnPaging {

    /** 双列状态：两列各有自己的页号与页数。 */
    data class State(
        val leftPage: Int,
        val leftCount: Int,
        val rightPage: Int,
        val rightCount: Int,
    ) {
        /** 归一：页号夹进 0..count-1，页数非正按 1 处理（空列也不出空白页）。 */
        fun normalized(): State = State(
            leftPage = clamp(leftPage, leftCount),
            leftCount = leftCount.coerceAtLeast(1),
            rightPage = clamp(rightPage, rightCount),
            rightCount = rightCount.coerceAtLeast(1),
        )
    }

    /** 页号夹取：页数非正一律落到第 0 页。 */
    fun clamp(page: Int, count: Int): Int {
        if (count <= 0) return 0
        return page.coerceIn(0, count - 1)
    }

    /** 翻左列（step 正 = 下一页），右列一点不动。 */
    fun turnLeft(state: State, step: Int): State {
        val s = state.normalized()
        return s.copy(leftPage = clamp(s.leftPage + step, s.leftCount))
    }

    /** 翻右列（step 正 = 下一页），左列一点不动。 */
    fun turnRight(state: State, step: Int): State {
        val s = state.normalized()
        return s.copy(rightPage = clamp(s.rightPage + step, s.rightCount))
    }

    /**
     * 换字号 / 换屏后按同一字符偏移重对齐两列。
     *
     * @param leftPageOfOffset 该偏移在左列排版后落在第几页（由引擎 `pageIndexOfOffset` 现算）
     * @param rightPageOfOffset 同一偏移在右列排版后落在第几页
     */
    fun realign(
        state: State,
        leftPageOfOffset: Int,
        rightPageOfOffset: Int,
    ): State {
        val s = state.normalized()
        return State(
            leftPage = clamp(leftPageOfOffset, s.leftCount),
            leftCount = s.leftCount,
            rightPage = clamp(rightPageOfOffset, s.rightCount),
            rightCount = s.rightCount,
        )
    }

    /** 两列是否都停在各自首页 / 末页（给「到章尾」提示用，避免只有一列到底就提示）。 */
    fun atBothEnds(state: State): Boolean {
        val s = state.normalized()
        return s.leftPage == s.leftCount - 1 && s.rightPage == s.rightCount - 1
    }
}
