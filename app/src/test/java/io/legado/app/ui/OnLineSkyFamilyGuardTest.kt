package io.legado.app.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * SCREEN-SERIF-TOKEN-38 字体族槽位收口守卫（纯 JVM 静态源码断言，不依赖 Android / Compose 运行时）。
 *
 * 契约：SkyActivity.kt / OnLineImportActivity.kt 两处裸字体族已收口到
 * `io.legado.app.ui.book.read.ink.InkFonts` 槽位（composeTitleFamily / composeFamily /
 * composeSansFamily），源码中不得再留 `FontFamily.Serif` / `FontFamily.SansSerif` 裸表达式；
 * `FontFamily.Monospace` 等其他族不在本单范围，原样保留。
 *
 * 根解析兼容两种 cwd：本地工程根（`app/src/main/java`）与 CI runner 工作目录
 * （`/home/runner/work/legado/legado`，同样以 `app/src/main/java` 为候选）；裸跑在 app 模块内时
 * 兜底 `src/main/java`。helper 一律返回源码字符串，断言只作用于 String，不直接对 File 调 contains。
 */
class OnLineSkyFamilyGuardTest {

    private val sourceRoot: File by lazy {
        val workspace = System.getenv("GITHUB_WORKSPACE")
        val candidates = buildList {
            add(File("app/src/main/java"))
            add(File("src/main/java"))
            add(File("../app/src/main/java"))
            if (workspace != null) add(File(workspace, "app/src/main/java"))
        }
        candidates.first { it.isDirectory }
    }

    private fun readSource(relative: String): String {
        val file = File(sourceRoot, relative)
        assertTrue("源码文件必须存在: $relative", file.isFile)
        return file.readText()
    }

    private val sky: String
        get() = readSource("io/legado/app/ui/map/astro/SkyActivity.kt")

    private val onLineImport: String
        get() = readSource("io/legado/app/ui/association/OnLineImportActivity.kt")

    @Test
    fun `two files route bare serif and sans families through InkFonts slots`() {
        listOf(sky, onLineImport).forEach { source ->
            assertFalse("不得残留 FontFamily.Serif 裸表达式", source.contains("FontFamily.Serif"))
            assertFalse("不得残留 FontFamily.SansSerif 裸表达式", source.contains("FontFamily.SansSerif"))
            assertTrue("必须引用 InkFonts 槽位", source.contains("InkFonts."))
        }
    }

    @Test
    fun `referenced InkFonts slots are the contracted compose getters`() {
        listOf(sky, onLineImport).forEach { source ->
            assertTrue(
                "必须引用契约槽位之一（composeTitleFamily / composeFamily / composeSansFamily）",
                source.contains("InkFonts.composeTitleFamily")
                    || source.contains("InkFonts.composeFamily")
                    || source.contains("InkFonts.composeSansFamily"),
            )
        }
    }
}
