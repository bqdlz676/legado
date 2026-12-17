package io.legado.app.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 缓存屏 / 验证码对话框字体族收口护栏（纯 JVM 源码静态单测，不依赖 Android / Compose 运行时）。
 *
 * 口径：两屏的裸字体族字面量一律走 [io.legado.app.ui.book.read.ink.InkFonts] 槽位
 * （标题 [InkFonts.composeTitleFamily] / 正文 [InkFonts.composeFamily] /
 * 无衬线 [InkFonts.composeSansFamily]），组件内不再内联平台 Serif / SansSerif 族字面量。
 * 本测试以源码文本做负向 + 正向双向守护：
 * ① 两文件都存在且引用 InkFonts 槽位；
 * ② 两文件不再出现内联 FontFamily.Serif / FontFamily.SansSerif 字面量。
 * 注：helper 统一返回 [String]（readText），断言只作用于源码字符串，不对 [File] 调 contains。
 */
class CacheVerifyFamilyGuardTest {

    @Test
    fun `sources exist and route family through InkFonts slots`() {
        val violations = mutableListOf<String>()
        guardedSources.forEach { relative ->
            val source = readSource(relative)
            if (!source.contains("InkFonts.")) {
                violations.add("$relative 未引用 InkFonts 字体槽位")
            }
        }
        assertTrue("两屏字体族必须走 InkFonts 单源：$violations", violations.isEmpty())
    }

    @Test
    fun `sources carry no bare serif or sans-serif family literal`() {
        val violations = mutableListOf<String>()
        guardedSources.forEach { relative ->
            val source = readSource(relative)
            if (source.contains("FontFamily.Serif")) violations.add("$relative 残留内联 Serif 族字面量")
            if (source.contains("FontFamily.SansSerif")) violations.add("$relative 残留内联 SansSerif 族字面量")
        }
        assertTrue("两屏不得内联平台 Serif / SansSerif 族字面量：$violations", violations.isEmpty())
    }

    /** 读源码为字符串；文件不存在直接判失败。禁止对 File 本身调 contains。 */
    private fun readSource(relative: String): String {
        val file = File(sourceRoot, relative)
        assertTrue("源码缺失：$relative", file.isFile)
        return file.readText()
    }

    /**
     * 源码根解析：先按常见 cwd 候选（含 `app/src/main/java`，兼容 CI
     * `/home/runner/work/legado/legado`），命中不了再从当前目录向上逐级找 `app/src/main/java`。
     */
    private val sourceRoot: File by lazy { resolveSourceRoot() }

    private fun resolveSourceRoot(): File {
        val direct = sequenceOf(
            File("app/src/main/java"),
            File("src/main/java"),
            File("/home/runner/work/legado/legado/app/src/main/java"),
        ).firstOrNull { it.isDirectory }
        if (direct != null) return direct

        var dir: File? = File(".").canonicalFile
        while (dir != null) {
            val child = File(dir, "app/src/main/java")
            if (child.isDirectory) return child
            dir = dir.parentFile
        }
        error("找不到源码根（候选须含 app/src/main/java）")
    }

    private companion object {
        val guardedSources = listOf(
            "io/legado/app/ui/book/cache/CacheScreen.kt",
            "io/legado/app/ui/association/VerificationCodeDialog.kt",
        )
    }
}
