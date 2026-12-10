package io.legado.app.model

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 高亮跳转位置随标题长度换算的契约守卫。
 *
 * 守的边界：已存高亮按当前标题长度换算正文位置；隐藏标题保持正文位置；旧高亮保留原始位置，
 * 落在更长标题前的从标题后起算。
 */
class HighlightJumpPositionTest {

    @Test
    fun `saved highlight follows current title length`() {
        assertEquals(
            19,
            resolveHighlightChapterPosition(
                rawPosition = 15,
                sourceTitleLength = 5,
                currentTitleLength = 9
            )
        )
    }

    @Test
    fun `hidden title keeps the same body position`() {
        assertEquals(
            10,
            resolveHighlightChapterPosition(
                rawPosition = 15,
                sourceTitleLength = 5,
                currentTitleLength = 0
            )
        )
    }

    @Test
    fun `legacy highlight keeps its raw position`() {
        assertEquals(
            15,
            resolveHighlightChapterPosition(
                rawPosition = 15,
                sourceTitleLength = -1,
                currentTitleLength = 9
            )
        )
    }

    @Test
    fun `legacy highlight before a longer title starts after the title`() {
        assertEquals(
            9,
            resolveHighlightChapterPosition(
                rawPosition = 5,
                sourceTitleLength = -1,
                currentTitleLength = 9
            )
        )
    }
}
