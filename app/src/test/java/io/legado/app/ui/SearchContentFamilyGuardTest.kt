package io.legado.app.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 书内全文搜索屏字体族守卫（纯 JVM Compose 源码断言；仅依赖 junit 与 java.io.File，
 * 不引入 Android 框架、不挂 Robolectric、不挂 MockK）。
 *
 * 背景：SCREEN-SERIF-124 把 SearchContentScreen.kt 内裸 FontFamily.Serif / FontFamily.SansSerif
 * 全部收口到 InkFonts 槽位（composeFamily / composeSansFamily / composeTitleFamily）；本守卫
 * 防止后续改动重新回退到裸族字面量。
 *
 * 断言纪律：
 *  - 助手 readSource 返回源码 String（file.readText()），不允许对 File 直接调用 contains；
 *  - relPath 相对源码根书写（io/legado/...），不携带 app/src/main/java 前缀，避免路径翻倍；
 *  - 根候选兼容本地仓根与 CI cwd /home/runner/work/legado/legado。
 */
class SearchContentFamilyGuardTest {

    private companion object {
        const val REL_PATH = "io/legado/app/ui/book/searchContent/SearchContentScreen.kt"
    }

    @Test
    fun `source file exists under one of the known source roots`() {
        val file = locateSource(REL_PATH)
        assertTrue("未定位到源文件（候选根：app/src/main/java、src/main/java、CI 仓根）：$REL_PATH", file != null)
    }

    @Test
    fun `screen has no bare Serif or SansSerif family`() {
        val source = readSource(REL_PATH)
        assertFalse("屏内不允许残留裸 FontFamily.Serif", source.contains("FontFamily.Serif"))
        assertFalse("屏内不允许残留裸 FontFamily.SansSerif", source.contains("FontFamily.SansSerif"))
    }

    @Test
    fun `screen delegates family to InkFonts slots`() {
        val source = readSource(REL_PATH)
        assertTrue("屏内字体族必须经 InkFonts 槽位注入", source.contains("InkFonts."))
    }

    /** 返回命中的源文件；三个候选根均不存在时返回 null，由存在性断言兜底。 */
    private fun locateSource(relPath: String): File? {
        val candidates = listOf(
            File("app/src/main/java/$relPath"),
            File("src/main/java/$relPath"),
            File("/home/runner/work/legado/legado/app/src/main/java/$relPath"),
        )
        return candidates.firstOrNull { it.isFile }
    }

    /** 读取源码文本；严禁对 File 直接 .contains，断言一律走返回的 String。 */
    private fun readSource(relPath: String): String {
        val file = locateSource(relPath)
        assertTrue("未定位到源文件（候选根：app/src/main/java、src/main/java、CI 仓根）：$relPath", file != null)
        return file!!.readText()
    }
}
