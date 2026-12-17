package io.legado.app.ui.main

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 书签屏 / 我的屏字体族收口守卫（SCREEN-SERIF-TOKEN-9）。
 *
 * 〔为什么要有这个类〕两只屏面历史上直接写裸族名 FontFamily.Serif / FontFamily.SansSerif；
 * 字体角色收口到 InkFonts 槽位后，靠人工 grep 一次会在下一轮改动里被悄悄加回来，这里把
 * 收口口径固化成 CI 断言：谁把裸族名加回来，红在这条纪律上一目了然。
 *
 * 〔范围口径〕只锁本单两只主源码，不递归扫描其它包：
 *  - io/legado/app/ui/book/bookmark/AllBookmarkScreen.kt
 *  - io/legado/app/ui/main/my/MyProfileScreen.kt
 * 纯 JVM 守卫：只读 java.io.File 源码文本，不引 android / Compose 类型，也不用 Assume 跳过。
 *
 * 〔根解析〕兼容两类 cwd：CI 仓库根（app/src/main/java）、app 模块目录（src/main/java），
 * 另留 ../app/src/main/java 兜住从更深子目录启动的用例。
 */
class BookmarkProfileFamilyGuardTest {

    private companion object {
        /** 受守卫主源码清单（相对 main 源码根的路径）。 */
        val SCREEN_PATHS = listOf(
            "io/legado/app/ui/book/bookmark/AllBookmarkScreen.kt",
            "io/legado/app/ui/main/my/MyProfileScreen.kt",
        )
    }

    /** 源码根：多候选起点，首个存在的目录即生效。 */
    private fun sourceRoot(): File =
        sequenceOf(File("app/src/main/java"), File("src/main/java"), File("../app/src/main/java"))
            .first { it.isDirectory }

    private fun screenFile(relative: String): File = File(sourceRoot(), relative)

    @Test
    fun `两屏面不含裸 FontFamily Serif 与 SansSerif`() {
        SCREEN_PATHS.forEach { rel ->
            val text = screenFile(rel).readText()
            assertFalse("$rel 不得再写 FontFamily.Serif", text.contains("FontFamily.Serif"))
            assertFalse("$rel 不得再写 FontFamily.SansSerif", text.contains("FontFamily.SansSerif"))
        }
    }

    @Test
    fun `两屏面字体族已收口到 InkFonts 槽位`() {
        SCREEN_PATHS.forEach { rel ->
            val text = screenFile(rel).readText()
            assertTrue("$rel 必须引用 InkFonts 槽位", text.contains("InkFonts."))
        }
    }
}
