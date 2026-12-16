package io.legado.app.ui.main.bookshelf

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 书架卡右下角落文金点守卫（切片-25:19「右下角落文金点 6dp」）。
 *
 * 纯 JVM 源码断言：不依赖 Android / Compose 运行时；读 ShelfBookCard.kt 与 ShelfSpineTokens.kt
 * 文本，钉住金点挂在右下角、直径 / 留白 / 金色全部引用书脊金点单源 token，组件块内不得
 * 内联 hex 或数字 dp / sp 字面量。
 */
class ShelfGoldDotGuardTest {

    @Test
    fun `书架卡右下角金点引单源token无内联字面量`() {
        val card = File(sourceRoot, "io/legado/app/ui/main/bookshelf/ShelfBookCard.kt").readText().lines()
        // 锚点：金点 Box 挂右下角 Alignment.BottomEnd（全卡仅这一处 BottomEnd）。
        val dotIdx = card.indexOfFirst { it.contains("Alignment.BottomEnd") }
        assertTrue("金点 Box 必须以 Alignment.BottomEnd 挂右下角", dotIdx >= 0)
        val block = card.subList(maxOf(0, dotIdx - 2), minOf(dotIdx + 9, card.size))

        assertTrue("金点块必须引用金点直径 token GOLD_DOT_DIAMETER_DP",
            block.any { it.contains("ShelfSpineTokens.GOLD_DOT_DIAMETER_DP") })
        assertTrue("金点块必须引用金点颜色 token goldDotColor",
            block.any { it.contains("ShelfSpineTokens.goldDotColor") })
        assertTrue("金点块必须挂右下角",
            block.any { it.contains("Alignment.BottomEnd") })

        // 禁内联：hex 色值、数字后缀 dp / sp（token 名后缀的 .dp 是常量引用，不算字面量）。
        assertFalse("金点块不得内联 hex 色值",
            block.any { it.contains(Regex("0x[0-9A-Fa-f]")) })
        assertFalse("金点块不得内联数字 dp 字面量",
            block.any { it.contains(Regex("\\d+\\.dp")) })
        assertFalse("金点块不得内联数字 sp 字面量",
            block.any { it.contains(Regex("\\d+\\.sp")) })

        // 单源转发核对：6dp 直径 / 4dp 留白 / 暖金真值都收口在 ShelfSpineTokens。
        val spineTokens = File(
            sourceRoot,
            "io/legado/app/ui2/shelfpage/state/ShelfSpineTokens.kt",
        ).readText().lines()
        val diameterLine = spineTokens.firstOrNull {
            it.contains("GOLD_DOT_DIAMETER_DP") && it.contains("6f")
        }
        assertTrue("ShelfSpineTokens.GOLD_DOT_DIAMETER_DP 必须为 6f（切片-25:19 金点 6dp）", diameterLine != null)
        val marginLine = spineTokens.firstOrNull {
            it.contains("GOLD_DOT_MARGIN_DP") && it.contains("4f")
        }
        assertTrue("ShelfSpineTokens.GOLD_DOT_MARGIN_DP 必须为 4f", marginLine != null)
        val goldLine = spineTokens.firstOrNull {
            it.contains("goldDotColor") && it.contains("ComponentPalette.BRAND_GOLD")
        }
        assertTrue("ShelfSpineTokens.goldDotColor 必须转发 ComponentPalette.BRAND_GOLD，不得另造 hex", goldLine != null)
    }

    private val sourceRoot: File by lazy {
        sequenceOf(File("src/main/java"), File("app/src/main/java"))
            .first { it.isDirectory }
    }
}
