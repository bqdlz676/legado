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
 * 路径解析：候选含 app/src/main/java（CI cwd 为仓库根 /home/runner/work/legado/legado），
 * 同时兼容 cwd 落在 app/ 子目录的本地情形；不引用 android、不使用 Assume。
 */
class RssReplaceEditFamilyGuardTest {

    private val replaceEditScreen = projectFile(
        "src/main/java/io/legado/app/ui/replace/edit/ReplaceEditScreen.kt"
    )
    private val ruleSubScreen = projectFile(
        "src/main/java/io/legado/app/ui/rss/subscription/RuleSubScreen.kt"
    )

    @Test
    fun `replaceEditScreen 不再直写 serif 裸族且已接入 InkFonts 槽位`() {
        assertFalse(
            "ReplaceEditScreen 不得残留 FontFamily.Serif",
            replaceEditScreen.contains("FontFamily.Serif"),
        )
        assertFalse(
            "ReplaceEditScreen 不得残留 FontFamily.SansSerif",
            replaceEditScreen.contains("FontFamily.SansSerif"),
        )
        assertTrue(
            "ReplaceEditScreen 必须引用 InkFonts. 字体槽位",
            replaceEditScreen.contains("InkFonts."),
        )
    }

    @Test
    fun `ruleSubScreen 不再直写 serif 裸族且已接入 InkFonts 槽位`() {
        assertFalse(
            "RuleSubScreen 不得残留 FontFamily.Serif",
            ruleSubScreen.contains("FontFamily.Serif"),
        )
        assertFalse(
            "RuleSubScreen 不得残留 FontFamily.SansSerif",
            ruleSubScreen.contains("FontFamily.SansSerif"),
        )
        assertTrue(
            "RuleSubScreen 必须引用 InkFonts. 字体槽位",
            ruleSubScreen.contains("InkFonts."),
        )
    }

    /**
     * 按候选根解析源码文件；候选顺序：仓库根（app/src/main/java/...）、
     * cwd 即 app/（src/main/java/...）、父目录 app/（../app/src/main/java/...）。
     */
    private fun projectFile(pathInApp: String): File {
        val candidates = listOf(
            File("app/$pathInApp"),
            File(pathInApp),
            File("../app/$pathInApp"),
        )
        return candidates.first { it.isFile }
    }
}
