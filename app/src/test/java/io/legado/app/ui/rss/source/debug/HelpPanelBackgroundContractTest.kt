package io.legado.app.ui.rss.source.debug

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * R68 帮助面板背景归属契约断言：面板根挂一次纸底、内层可点行透明，描边 + 间距分层。
 * 纯 JVM 契约 / 源码对照，不实例化 Android 组件，不触达 Room / DAO。
 */
class HelpPanelBackgroundContractTest {

    @Test
    fun panelOwnsOneBackgroundAndSectionRowsStayTransparent() {
        val contract = HelpPanelBackgroundContract.current

        assertTrue(contract.panelOwnsBackground)
        assertTrue(contract.childCardsTransparent)
        assertEquals("rss.rssPaper", contract.panelBackgroundToken)
        assertEquals("eastern.goldStroke", contract.childCardStrokeToken)
        assertTrue(contract.childCardGapDp > 0)
    }

    @Test
    fun helpPanelRootUsesRssPaperAndRowsUseGoldStrokeOnly() {
        val screen = projectFile(
            "src/main/java/io/legado/app/ui/rss/source/debug/RssSourceDebugScreen.kt"
        ).readText()
        val helpPanel = screen.substringAfter("private fun HelpPanel")

        // 面板根挂 RSS 壳纸底（对应旧 XML help 根 @color/background）。
        assertTrue(helpPanel.contains(".background(rssPaper)"))
        // 内层可点行只挂暖金细描边，不叠 bgSurface 卡片底。
        // 为什么改断言：面板描边已从旧 EasternTokens.goldStroke 迁到组件库 brandGold 45% 派生，断言必须跟真实表达式对齐，否则旧名残留会让测试永远假红。
        assertTrue(helpPanel.contains("ComponentTokens.brandGold.copy(alpha = 0.45f)"))
        assertFalse(helpPanel.contains(".background(ComponentTokens.bgSurface)"))
    }

    private fun projectFile(pathInApp: String): File {
        return listOf(File(pathInApp), File("app/$pathInApp"))
            .firstOrNull { it.isFile }
            ?: error("Missing project file: $pathInApp")
    }
}
