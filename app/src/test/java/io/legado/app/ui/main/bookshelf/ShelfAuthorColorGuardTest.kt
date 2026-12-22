package io.legado.app.ui.main.bookshelf

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 书架卡作者行色守卫（裁定 §二.2、切片-25:19：作者竖排 11sp 石青 #3A6B66）。
 *
 * 纯 JVM 源码断言：不依赖 Android / Compose 运行时；读 ShelfBookCard.kt 与 ShelfTokens.kt 文本，
 * 钉住作者行只取石青单源 token，防回退云灰 textTertiary。进度字色（裁定 §二.3 云灰）不在本守卫内。
 */
class ShelfAuthorColorGuardTest {

    @Test
    fun `书架卡作者行取石青单源不回退云灰`() {
        val card = File(sourceRoot, "io/legado/app/ui/main/bookshelf/ShelfBookCard.kt").readText().lines()
        // 卡顶读屏合并描述也含 book.author，作者行必须定位到 BasicText 的文本表达式，不能误取语义描述行。
        val authorTextIdx = card.indexOfFirst { it.contains("else \"\${book.author} · \${book.chapterText}\"") }
        assertTrue("作者行 BasicText 必须存在", authorTextIdx >= 0)
        // 作者行块：从 text 行起取到本 BasicText 收尾（overflow / modifier 行）为止，定位其 color 实参。
        val block = card.subList(authorTextIdx, minOf(authorTextIdx + 12, card.size))
        val colorLine = block.firstOrNull { it.contains("color =") }
        assertTrue("作者行块内必须有 color 实参：$block", colorLine != null)
        assertTrue(
            "作者行色必须引用石青 token stoneBlue 或 STONE_BLUE：$colorLine",
            colorLine!!.contains("stoneBlue") || colorLine.contains("STONE_BLUE"),
        )
        assertFalse(
            "作者行色不得回退云灰 textTertiary：$colorLine",
            colorLine.contains("textTertiary"),
        )

        val tokens = File(sourceRoot, "io/legado/app/ui/main/bookshelf/ShelfTokens.kt").readText().lines()
        val stoneLine = tokens.firstOrNull {
            it.contains("stoneBlue") && it.contains("ComponentPalette.STONE_BLUE")
        }
        assertTrue("ShelfTokens.stoneBlue 必须转发 ComponentPalette.STONE_BLUE 单源，不得另造 hex", stoneLine != null)
    }

    private val sourceRoot: File by lazy {
        sequenceOf(File("src/main/java"), File("app/src/main/java"))
            .first { it.isDirectory }
    }
}
