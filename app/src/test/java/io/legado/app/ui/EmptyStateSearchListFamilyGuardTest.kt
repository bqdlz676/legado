package io.legado.app.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 空状态卡 / 搜索结果列表字体族收口守卫（纯 JVM，Compose 源码断言）。
 *
 * 背景：SCREEN-SERIF-110 单把两文件内裸 `FontFamily.Serif` / `FontFamily.SansSerif` 收口到
 * InkFonts 槽位（composeTitleFamily / composeFamily / composeSansFamily）；本守卫防止后续改动
 * 把裸平台族重新写回这两个屏。
 *
 * 断言纪律：
 *  - 只断言族引用槽名，不复制字号 / 字重 / 颜色副本；
 *  - helper 一律返回 [String]（`File.readText()`），不在 File 上直接 `.contains`；
 *  - relPath 相对 sourceRoot 书写，不带 `app/src/main/java/` 前缀，避免路径翻倍；
 *  - 纯 JVM：仅 junit + java.io.File，不引 android.* / Assume / robolectric / mockk。
 */
class EmptyStateSearchListFamilyGuardTest {

    private val emptyStateCard = readSource(
        "io/legado/app/ui/card/EmptyStateCard.kt"
    )
    private val searchResultList = readSource(
        "io/legado/app/ui/main/search/SearchResultList.kt"
    )

    @Test
    fun `empty state card delegates to InkFonts slots and has no bare serif`() {
        assertTrue(
            "EmptyStateCard.kt 必须引用 InkFonts. 槽位",
            emptyStateCard.contains("InkFonts."),
        )
        assertFalse(
            "EmptyStateCard.kt 不得残留裸 FontFamily.Serif",
            emptyStateCard.contains("FontFamily.Serif"),
        )
        assertFalse(
            "EmptyStateCard.kt 不得残留裸 FontFamily.SansSerif",
            emptyStateCard.contains("FontFamily.SansSerif"),
        )
    }

    @Test
    fun `search result list delegates to InkFonts slots and has no bare serif`() {
        assertTrue(
            "SearchResultList.kt 必须引用 InkFonts. 槽位",
            searchResultList.contains("InkFonts."),
        )
        assertFalse(
            "SearchResultList.kt 不得残留裸 FontFamily.Serif",
            searchResultList.contains("FontFamily.Serif"),
        )
        assertFalse(
            "SearchResultList.kt 不得残留裸 FontFamily.SansSerif",
            searchResultList.contains("FontFamily.SansSerif"),
        )
    }

    @Test
    fun `guarded source files exist under source root`() {
        assertTrue(
            "EmptyStateCard.kt 源码必须存在于 sourceRoot",
            File(sourceRoot, "io/legado/app/ui/card/EmptyStateCard.kt").exists(),
        )
        assertTrue(
            "SearchResultList.kt 源码必须存在于 sourceRoot",
            File(sourceRoot, "io/legado/app/ui/main/search/SearchResultList.kt").exists(),
        )
    }

    /** 读取相对 sourceRoot 的源码文本；CI cwd 为仓库根，候选依次覆盖模块内与仓库根两种布局。 */
    private fun readSource(relPath: String): String =
        File(sourceRoot, relPath).readText()

    private val sourceRoot: File by lazy {
        sequenceOf(File("src/main/java"), File("app/src/main/java"))
            .first { it.isDirectory }
    }
}
