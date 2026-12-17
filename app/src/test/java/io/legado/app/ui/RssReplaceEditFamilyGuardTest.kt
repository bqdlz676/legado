package io.legado.app.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 规则订阅 / 替换规则编辑两屏字体族收口守卫（纯 JVM，仅 junit + java.io.File）。
 *
 * 背景：两屏历史上在 TextStyle 内直写 FontFamily.Serif / FontFamily.SansSerif 裸族，
 * 未走阅读层字体门面 InkFonts。本单把裸族收口到 InkFonts 槽位
 * （composeTitleFamily / composeFamily / composeSansFamily），本守卫钉住：
 *  - 两屏源码不再出现 FontFamily.Serif / FontFamily.SansSerif；
 *  - 两屏源码均已引用 InkFonts. 槽位；
 *  - 字号 / 字重 / 行高 / 颜色 / 文案 / 逻辑不动，本守卫不复制数字副本。
 *
 * 路径解析：从 user.dir 向上逐级查找含 app/src/main/java 的目录，再兜底 CI 常见路径
 * /home/runner/work/legado/legado；断言作用在 readText() 取出的源码字符串上，
 * 不引用 android、不使用 Assume。
 */
class RssReplaceEditFamilyGuardTest {

    private val targets = listOf(
        "app/src/main/java/io/legado/app/ui/replace/edit/ReplaceEditScreen.kt",
        "app/src/main/java/io/legado/app/ui/rss/subscription/RuleSubScreen.kt",
    )

    @Test
    fun `replaceEditScreen 不再直写 serif 裸族且已接入 InkFonts 槽位`() {
        assertGuarded(targets.first())
    }

    @Test
    fun `ruleSubScreen 不再直写 serif 裸族且已接入 InkFonts 槽位`() {
        assertGuarded(targets.last())
    }

    /** 对单个源码文件做存在性 + 裸族缺席 + InkFonts 槽位在场三重断言，断言对象为源码文本。 */
    private fun assertGuarded(relative: String) {
        val file = File(resolveRepositoryRoot(), relative)
        assertTrue("源码文件必须可读: ${file.absolutePath}", file.isFile)
        val text = file.readText()
        assertFalse("不得残留 FontFamily.Serif: $relative", text.contains("FontFamily.Serif"))
        assertFalse("不得残留 FontFamily.SansSerif: $relative", text.contains("FontFamily.SansSerif"))
        assertTrue("必须引用 InkFonts. 槽位: $relative", text.contains("InkFonts."))
    }

    /** 候选：user.dir 逐级向上 + CI 工作区兜底；判定标记目录为 app/src/main/java。 */
    private fun resolveRepositoryRoot(): File {
        val candidates = LinkedHashSet<File>()
        val cwd = System.getProperty("user.dir")
        if (!cwd.isNullOrBlank()) {
            var dir: File? = File(cwd).absoluteFile
            while (dir != null) {
                candidates += dir
                dir = dir.parentFile
            }
        }
        candidates += File("/home/runner/work/legado/legado")
        candidates += File(".")
        return candidates.firstOrNull { File(it, "app/src/main/java").isDirectory }
            ?: error("未解析到仓根（候选须含 app/src/main/java）")
    }
}
