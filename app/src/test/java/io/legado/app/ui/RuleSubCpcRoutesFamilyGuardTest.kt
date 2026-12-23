package io.legado.app.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * SCREEN-SERIF-104 屏幕裸字体族收口守卫（纯 JVM 静态单测，不依赖 Android / Compose 运行时）。
 *
 * 覆盖两屏件：规则订阅屏 [io.legado.app.ui.rss.subscription.RuleSubScreen]、
 * 党史路线 Tab [io.legado.app.ui.tool.cpc.CpcRoutesTab]。
 *
 * 收口口径：裸 FontFamily.Serif / FontFamily.SansSerif 必须全部落到 InkFonts 槽位
 * （composeTitleFamily / composeFamily / composeSansFamily）；本测试双向拦新增裸族：
 * 两文件不得再出现 FontFamily.Serif / FontFamily.SansSerif，且必须引用 InkFonts。
 */
class RuleSubCpcRoutesFamilyGuardTest {

    /** 受管屏件清单（相对 sourceRoot 书写，不带 app/src/main/java/ 前缀以免路径翻倍）。 */
    private val managedFiles = listOf(
        "io/legado/app/ui/rss/subscription/RuleSubScreen.kt",
        "io/legado/app/ui/tool/cpc/CpcRoutesTab.kt",
    )

    @Test
    fun `受管屏件存在且无裸 Serif SansSerif 并引用 InkFonts`() {
        managedFiles.forEach { rel ->
            val file = File(sourceRoot, rel)
            assertTrue("受管文件必须存在：$rel", file.isFile)
            val source = readSource(rel)
            assertFalse("不得保留裸 FontFamily.Serif：$rel", source.contains("FontFamily.Serif"))
            assertFalse("不得保留裸 FontFamily.SansSerif：$rel", source.contains("FontFamily.SansSerif"))
            assertTrue("必须引用 InkFonts 槽位：$rel", source.contains("InkFonts."))
        }
    }

    /** 读源码为 String；断言只在返回字符串上做，严禁对 File 直接 .contains。 */
    private fun readSource(rel: String): String = File(sourceRoot, rel).readText()

    private val sourceRoot: File by lazy {
        sequenceOf(
            File("app/src/main/java"),
            File("src/main/java"),
            File("/home/runner/work/legado/legado/app/src/main/java"),
        ).first { it.isDirectory }
    }
}
