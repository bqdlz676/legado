package io.legado.app.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * BattleCard 字体族收口护栏（纯 JVM 源码静态单测：仅 junit + java.io.File，
 * 不依赖 Android / Compose 运行时 / robolectric / mockk / Assume）。
 *
 * 发现页战役横卡三处文本的族选择一律走 [io.legado.app.ui.book.read.ink.InkFonts] 角色槽：
 * 标题走 composeTitleFamily，副标题 / 描述走 composeFamily；组件内不得再内联平台
 * Serif / SansSerif 族字面量。本测试以源码文本做负向 + 正向双向守护：
 * ① 源码不再出现 Serif / SansSerif 字面量；② 源码引用 InkFonts 角色槽。
 */
class BattleCardFamilyGuardTest {

    // sourceRoot 先于引用它的 helper 声明：CI 与本地 cwd 可能落在仓库根或 app 目录，候选依次兜底。
    private val sourceRoot: File by lazy {
        sequenceOf(File("src/main/java"), File("app/src/main/java"))
            .first { it.isDirectory }
    }

    private fun readSource(relative: String): String {
        val file = File(sourceRoot, relative)
        assertTrue("源码缺失：$relative", file.isFile)
        return file.readText()
    }

    @Test
    fun `battle card resolves family through InkFonts slots`() {
        val source = readSource(BATTLE_CARD_RELATIVE)
        assertFalse("BattleCard.kt 不得内联 Serif 族字面量", source.contains("FontFamily.Serif"))
        assertFalse("BattleCard.kt 不得内联 SansSerif 族字面量", source.contains("FontFamily.SansSerif"))
        assertFalse("BattleCard.kt 不得残留裸 Serif 字样", source.contains("Serif"))
        assertTrue("BattleCard.kt 必须经 InkFonts 角色槽取族", source.contains("InkFonts."))
    }

    private companion object {
        const val BATTLE_CARD_RELATIVE = "io/legado/app/ui/card/BattleCard.kt"
    }
}
