package io.legado.app.ui

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 书摘卡两张半屏的字体族收口护栏（纯 JVM 源码静态单测，不依赖 Android / Compose 运行时）。
 *
 * 覆盖对象：
 *  - [io.legado.app.ui.book.read.sharecard.ShareCardPreviewSheet]
 *  - [io.legado.app.ui.book.read.sharecard.ShareCardExcerptPickerSheet]
 *
 * 守护口径：
 *  ① 两文件不再内联 `FontFamily.Serif` / `FontFamily.SansSerif` 裸族字面量；
 *  ② 两文件字体族一律经 `InkFonts.` 槽位取用（正文/标签/副标题走 composeFamily，
 *     标题槽 composeTitleFamily、注音小字槽 composeSansFamily 由既有约定在其他文件落位）；
 *  ③ 源码根在 CI（cwd 仓库根 `/home/runner/work/legado/legado`）与本地模块目录两种
 *     工作目录下都能定位；relPath 相对 sourceRoot 拼接，不做前缀翻倍。
 *
 * 说明：本测试只做源码文本静态断言，helper 必须返回 [String]（`file.readText()`），
 * 不对 [File] 对象直接调用 `contains`；不引用 `android.*`，不使用 `Assume`。
 */
class ShareCardSheetsFamilyGuardTest {

    @Test
    fun `sharecard sheets resolve family through InkFonts without bare serif sans literals`() {
        val violations = mutableListOf<String>()
        targetSources.forEach { relative ->
            val source = readSource(relative)
            if (!source.contains("InkFonts.")) {
                violations.add("$relative 未引用 InkFonts 槽位")
            }
            if (source.contains("FontFamily.Serif")) {
                violations.add("$relative 残留裸 FontFamily.Serif")
            }
            if (source.contains("FontFamily.SansSerif")) {
                violations.add("$relative 残留裸 FontFamily.SansSerif")
            }
        }
        assertTrue("书摘卡两张半屏字体族必须收口到 InkFonts：$violations", violations.isEmpty())
    }

    /** 读取源码文本；文件缺失先报错，避免把空内容当成通过。 */
    private fun readSource(relative: String): String {
        val file = File(sourceRoot, relative)
        assertTrue("源码缺失：$relative", file.isFile)
        return file.readText()
    }

    /**
     * 源码根候选：优先仓库根下的 `app/src/main/java`（CI cwd = 仓库根）；
     * 其次模块目录下的 `src/main/java`（本地以 app 模块为工作目录运行）；
     * 最后兜底 CI 绝对路径。候选全部落空才抛异常，不在中途静默跳过。
     */
    private val sourceRoot: File by lazy {
        sequenceOf(
            File("app/src/main/java"),
            File("src/main/java"),
            File("/home/runner/work/legado/legado/app/src/main/java"),
        ).firstOrNull { it.isDirectory }
            ?: error("找不到源码根目录，候选：app/src/main/java、src/main/java、/home/runner/work/legado/legado/app/src/main/java")
    }

    private companion object {
        val targetSources = listOf(
            "io/legado/app/ui/book/read/sharecard/ShareCardPreviewSheet.kt",
            "io/legado/app/ui/book/read/sharecard/ShareCardExcerptPickerSheet.kt",
        )
    }
}
