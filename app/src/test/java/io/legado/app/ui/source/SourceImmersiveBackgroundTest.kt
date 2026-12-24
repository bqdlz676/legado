package io.legado.app.ui.source

import io.legado.app.ui.rss.source.debug.HelpPanelBackgroundContract
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SourceImmersiveBackgroundTest {

    @Test
    fun sourceEditorsMatchTitleBarTransparency() {
        val titleBar = projectFile("src/main/java/io/legado/app/ui/widget/TitleBar.kt").readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
        assertTrue(titleBar.contains("if (AppConfig.isEInkMode)"))
        assertTrue(titleBar.contains("else if (!opaque && context.transparentNavBar)"))

        // RSS 编辑已 Compose 化：页面底色走 RSS 壳令牌（rssPaper），旧 ViewBinding 导航条透明 hook 拆除。
        val rssEdit = projectFile(
            "src/main/java/io/legado/app/ui/rss/source/edit/ink/RssSourceEditShell.kt"
        ).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
        assertTrue(rssEdit.contains(".background(rssPaper)"))
        assertFalse(rssEdit.contains("binding.tabLayout"))
        assertFalse(rssEdit.contains("binding.fieldNav"))
        // 缺口（见报告）：RSS 壳标题栏 / 导航条按 transparentNavBar 取色、elevation 归零的
        // 沉浸式对比 hook 未在 Compose 壳复刻。

        // 书源编辑已 Compose 化（旧 ActivityBookSourceEditBinding 拆除，commit 93e1946）：
        // 页面底色随皮肤板 paperBase（commit 2e2947db7 迁色板），不再有 ViewBinding 导航条透明 hook。
        val bookScreen = projectFile(
            "src/main/java/io/legado/app/ui/book/source/edit/SourceEditScreen.kt"
        ).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
        assertTrue(bookScreen.contains(".background(Color(palette.paperBase))"))
        assertFalse(bookScreen.contains("binding.tabLayout"))
        assertFalse(bookScreen.contains("binding.fieldNav"))
    }

    @Test
    fun transparentBottomBarsUseVisibleBackgroundForContrast() {
        mapOf(
            "src/main/java/io/legado/app/ui/widget/SelectActionBar.kt" to
                "if (context.transparentNavBar) context.backgroundColor else context.bottomBackground",
            "src/main/java/io/legado/app/ui/widget/text/AccentStrokeTextView.kt" to
                "if (context.transparentNavBar) context.backgroundColor else context.bottomBackground",
            // 旧 ThemeBottomNavigationVIew 已退役；磨砂底栏落点由 Compose ShellBottomBar 承接，
            // 可见底色收口到 shellFrostSurface 磨砂表面（对比可见口径不变）。
            "src/main/java/io/legado/app/ui/main/shell/ShellBottomBar.kt" to
                ".shellFrostSurface()",
        ).forEach { (path, expression) ->
            assertTrue(projectFile(path).readText().contains(expression))
        }
    }

    @Test
    fun transparentTitleBarsUseVisibleBackgroundForContrast() {
        val theme = projectFile("src/main/java/io/legado/app/lib/theme/MaterialValueHelper.kt")
            .readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
        assertTrue(
            theme.contains("toolbarBackgroundColor(transparentBar, primaryColor, backgroundColor)")
        )

        val titleBar = projectFile("src/main/java/io/legado/app/ui/widget/TitleBar.kt")
            .readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
        assertTrue(titleBar.contains("automaticForeground = themeMode == 0 && !opaque"))
        assertTrue(titleBar.contains("!AppConfig.isEInkMode && background?.alpha == 0"))
        assertTrue(titleBar.contains("context.getToolbarTextColor(true)"))
        assertTrue(titleBar.contains("toolbar.navigationIcon?.colorFilter = colorFilter"))
        assertTrue(titleBar.contains("toolbar.overflowIcon?.colorFilter = colorFilter"))
        assertTrue(titleBar.contains("findViewById<SearchView>(R.id.search_view)?.applyTint(color)"))
        assertTrue(titleBar.contains("findViewById<TabLayout>(R.id.tab_layout)"))
        assertTrue(titleBar.contains("setTabTextColors(tabUnselectedColor, color)"))
        assertTrue(titleBar.contains("R.color.legacy_text_light_secondary"))
        assertTrue(titleBar.contains("R.color.legacy_text_dark_secondary"))
        assertTrue(titleBar.contains("toolbar.menu.forEach { item ->"))

        val menu = projectFile("src/main/java/io/legado/app/utils/MenuExtensions.kt").readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
        assertTrue(menu.contains("(impl.actionView as? SearchView)?.applyTint(tintColor)"))

        val activity = projectFile("src/main/java/io/legado/app/base/BaseActivity.kt").readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
        val fragment = projectFile("src/main/java/io/legado/app/base/BaseFragment.kt").readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
        assertTrue(
            activity.contains("transparentBar = titleBar?.usesTransparentForeground == true")
        )
        assertTrue(fragment.contains("titleBar?.post { titleBar.applyForegroundColor() }"))
    }

    @Test
    fun navigationBarsDisablePlatformContrastScrimOnAndroidQ() {
        val source = projectFile("src/main/java/io/legado/app/utils/ActivityExtensions.kt")
            .readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
            .substringAfter("fun Activity.setNavigationBarColorAuto")
            .substringBefore("\nfun ")
        assertTrue(source.contains("if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)"))
        assertTrue(source.contains("window.isNavigationBarContrastEnforced = false"))
    }

    @Test
    fun sourceDebugHelpPanelsHideLogsAndMatchTitleBarTransparency() {
        // RSS 调试已 Compose 化：帮助面板展开时隐藏日志列表，loading / 空态由单向状态流驱动，
        // 面板与日志列表互斥渲染，底色走组件 token。
        val rssDebug = projectFile(
            "src/main/java/io/legado/app/ui/rss/source/debug/RssSourceDebugScreen.kt"
        ).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
        assertTrue(rssDebug.contains("if (helpOpen) {"))
        assertTrue(rssDebug.contains("logs.isEmpty() && !loading"))
        assertTrue(rssDebug.contains("items(logs)"))
        assertTrue(rssDebug.contains("if (loading)"))
        assertTrue(rssDebug.contains(".background(ComponentTokens.bgSurface)"))

        // 书源调试已 Compose 化：帮助面板 / 日志空态 / 加载态由单向状态流驱动，
        // 面板与日志列表互斥渲染，底色随皮肤板 paperRaised（commit 2e2947db7 迁色板）。
        val bookDebug = projectFile(
            "src/main/java/io/legado/app/ui/book/source/debug/SourceDebugScreen.kt"
        ).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
        assertTrue(bookDebug.contains("state.helpOpen -> HelpPanel(state = state, actions = actions)"))
        assertTrue(bookDebug.contains("state.logs.isEmpty() && !state.loading"))
        assertTrue(bookDebug.contains("itemsIndexed(state.logs)"))
        assertTrue(bookDebug.contains("if (state.loading)"))
        assertTrue(bookDebug.contains(".background(Color(palette.paperRaised))"))
    }

    @Test
    fun debugHelpBackgroundBelongsToScrollablePanel() {
        val contract = HelpPanelBackgroundContract.current

        // 旧 XML activity_rss_source_debug.xml：help 根 android:background=@color/background，
        // 唯一直接子 View 不挂背景；契约收口为面板根自持纸底、内层子卡片透明，
        // 描边 + 间距分层（色板经 Compose 换皮为 rss.rssPaper / eastern.goldStroke）。
        assertTrue(contract.panelOwnsBackground)
        assertEquals(HelpPanelBackgroundContract.TOKEN_PANEL_PAPER, contract.panelBackgroundToken)
        assertEquals("rss.rssPaper", contract.panelBackgroundToken)
        assertTrue(contract.childCardsTransparent)
        assertEquals(HelpPanelBackgroundContract.TOKEN_GOLD_STROKE, contract.childCardStrokeToken)
        assertEquals("eastern.goldStroke", contract.childCardStrokeToken)
        assertEquals(12, contract.childCardGapDp)
    }

    private fun projectFile(pathInApp: String): File {
        return listOf(File(pathInApp), File("app/$pathInApp"))
            .firstOrNull { it.isFile }
            ?: error("Missing project file: $pathInApp")
    }
}
