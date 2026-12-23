package io.legado.app.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * SCREEN-SERIF-109 守卫：设置弹层与词典规则页的裸 FontFamily.Serif / SansSerif 已收口到
 * InkFonts 槽位（composeTitleFamily / composeFamily / composeSansFamily）。
 *
 * 纯 JVM 单测：仅 junit + java.io.File，不引安卓框架、替身框架或静态假设 API。
 * sourceRoot 同时兼容模块目录 cwd（src/main/java）与 CI 仓库根 cwd（app/src/main/java）；
 * relPath 相对 sourceRoot 书写，不带 app/src/main/java/ 前缀以免路径翻倍。
 */
class SettingSheetsDictRuleFamilyGuardTest {

    private val sourceRoot: File by lazy {
        sequenceOf(File("src/main/java"), File("app/src/main/java"))
            .first { it.isDirectory }
    }

    private val settingsFile = File(
        sourceRoot,
        "io/legado/app/ui/config/settings/SettingSheets.kt"
    )
    private val dictRuleFile = File(
        sourceRoot,
        "io/legado/app/ui/dict/rule/DictRuleScreen.kt"
    )

    @Test
    fun `target files exist and use InkFonts slots`() {
        assertTrue("SettingSheets.kt 必须存在于源码树", settingsFile.isFile)
        assertTrue("DictRuleScreen.kt 必须存在于源码树", dictRuleFile.isFile)

        val settingsSource = sourceText(settingsFile)
        val dictRuleSource = sourceText(dictRuleFile)

        listOf("SettingSheets.kt" to settingsSource, "DictRuleScreen.kt" to dictRuleSource).forEach { (name, source) ->
            assertTrue("$name 必须引用 InkFonts 槽位", source.contains("InkFonts."))
            assertFalse("$name 不得残留裸 FontFamily.Serif", source.contains("FontFamily.Serif"))
            assertFalse("$name 不得残留裸 FontFamily.SansSerif", source.contains("FontFamily.SansSerif"))
        }
    }

    /** 读取源码文本：helper 必须返回 String，禁止对 File 直接 .contains。 */
    private fun sourceText(file: File): String = file.readText()
}
