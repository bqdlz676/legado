package io.legado.app.ui.book.read.paragraph

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 无坐标草稿（纯 appendImage 进来的图片，sourceStart/sourceEnd 为 null）混进源区间归并时，
 * 不得走 !! 强解包越界；文本区间照常回填，图片草稿保留其显式 chapterPosition。
 */
class ParagraphItemsSourceGuardTest {

    @Test
    fun imageDraftWithoutSourceCoordsDoesNotBreakSourceLineMapping() {
        val items = ParagraphItems().apply {
            beginBlock("body:0")
            addSourceText(0, 2, "AB")
            appendImage("mix.png", "mix-link", 4)
            addSourceText(2, 4, "CD")
            mapSourceLine(0, 4, 1)
        }.build(5)

        assertEquals(listOf("AB", "", "CD"), items.map { it.text.toString() })
        assertEquals(1, items[0].chapterPosition)
        assertEquals(4, items[1].chapterPosition)
        assertEquals(3, items[2].chapterPosition)
    }
}
