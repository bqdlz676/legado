package io.legado.app.ui.book.read

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * READMENU2 迁移源码级断言：旧 ReadMenu 遗留条目（上下章 / 搜索 / 自动翻页 / 替换规则 / 备忘 /
 * 亮度 / 章节链接 / 书源动作 / 自定义按钮）迁入新壳 [InkReaderChrome] / [InkReaderPanels] 后，
 * 每条至少一条源码断言。字面量从生产源逐一比对抄入，不做自比（不断言测试自身构造的串）。
 *
 * 〔旧断言退役说明〕
 * 1. ReadControlVisualStateTest#chapterNavigationKeepsDisabledTextVisibleOnTheReaderBackground
 *    旧断言读 ReadMenu.kt 内 `ReadBook.moveToPrevChapter(...)` / `enabled = state.prevEnabled` /
 *    `R.string.previous_chapter` 等——视图迁移后这些落点已不在 ReadMenu.kt，原断言退役；
 *    同口径断言改由本类：章导航回调与闸门落 Activity 源、标签与禁用色落 Panels 源。
 * 2. ReadMenuActionRowSeamTest（androidTest）直接挂载旧 ReadMenuActionRow 保留件，未随本单退役；
 *    旧件在 ReadMenu 内保留供 interlock，新壳动作行以 ReaderActionRow 为准。
 */
class ReaderMenuShellMigrationTest {

    // ── 1. 上一章 ──────────────────────────────────────────────────────────────
    @Test
    fun prevChapterMovedToShellWithModelCallAndGate() {
        val panels = panelsSource()
        val activity = activitySource()

        // 新壳标签落点（旧 tvPre / R.string.previous_chapter）。
        assertTrue(panels.contains("R.string.previous_chapter"))
        // 业务链透传：模型翻页调用原样留在宿主。
        assertTrue(activity.contains("ReadBook.moveToPrevChapter(upContent = true, toLast = false)"))
        // 闸门求值照旧壳：首章禁用章前。
        assertTrue(activity.contains("chromePrevEnabled = ReadBook.durChapterIndex != 0"))
    }

    // ── 2. 下一章 ──────────────────────────────────────────────────────────────
    @Test
    fun nextChapterMovedToShellWithModelCallAndGate() {
        val panels = panelsSource()
        val activity = activitySource()

        assertTrue(panels.contains("R.string.next_chapter"))
        assertTrue(activity.contains("ReadBook.moveToNextChapter(true)"))
        // 闸门照旧壳：末章禁用章后。
        assertTrue(activity.contains("chromeNextEnabled = ReadBook.durChapterIndex != ReadBook.simulatedChapterSize - 1"))
    }

    // ── 3. 搜索 ───────────────────────────────────────────────────────────────
    @Test
    fun searchEntryMovedToShellAndRoutesOpenSearch() {
        val panels = panelsSource()
        val activity = activitySource()

        assertTrue(panels.contains("R.string.search"))
        assertTrue(activity.contains("openSearchActivity(null)"))
    }

    // ── 4. 自动翻页 ────────────────────────────────────────────────────────────
    @Test
    fun autoPageEntryMovedToShellAndRoutesToggle() {
        val panels = panelsSource()
        val activity = activitySource()

        // 活动态文案在起 / 停两串间切换（旧 auto_next_page / auto_next_page_stop 口径）。
        assertTrue(panels.contains("R.string.auto_next_page"))
        assertTrue(panels.contains("R.string.auto_next_page_stop"))
        assertTrue(activity.contains("autoPage()"))
    }

    // ── 5. 替换规则 ────────────────────────────────────────────────────────────
    @Test
    fun replaceRuleEntryMovedToShellAndRoutesCallback() {
        val panels = panelsSource()
        val activity = activitySource()

        assertTrue(panels.contains("R.string.menu_replace_rule"))
        assertTrue(activity.contains("openReplaceRule()"))
    }

    // ── 6. 备忘 ────────────────────────────────────────────────────────────────
    @Test
    fun memoEntryMovedToShellWithTestTagAndPreferenceGate() {
        val panels = panelsSource()
        val activity = activitySource()

        // 旧 ll_memo 节点 tag 随动作行迁到新壳。
        assertTrue(panels.contains("testTag(\"ll_memo\")"))
        assertTrue(panels.contains("R.string.book_memo"))
        assertTrue(activity.contains("showBookMemo()"))
        // 备忘在场态照旧壳 showBookMemo 偏好门控。
        assertTrue(activity.contains("getPrefBoolean(PreferKey.showBookMemo, false)"))
    }

    // ── 7. 亮度条 ──────────────────────────────────────────────────────────────
    @Test
    fun brightnessPanelMovedToShellWithAutoToggleAndSliderPersist() {
        val panels = panelsSource()
        val activity = activitySource()

        // 取值上限照旧 seek_brightness max 255。
        assertTrue(panels.contains("BRIGHTNESS_MAX = 255"))
        assertTrue(panels.contains("R.drawable.ic_brightness_auto"))
        assertTrue(panels.contains("R.string.brightness_auto"))
        assertTrue(panels.contains("R.drawable.ic_swap_horiz"))
        assertTrue(panels.contains("R.string.adjust_pos"))
        // 拖动改屏亮、松手落盘偏好；自动亮度偏好键照旧壳 "brightnessAuto"。
        assertTrue(activity.contains("setScreenBrightness(progress.toFloat())"))
        assertTrue(activity.contains("AppConfig.readBrightness = progress"))
        assertTrue(activity.contains("putPrefBoolean(\"brightnessAuto\""))
    }

    // ── 8. 章节链接 ────────────────────────────────────────────────────────────
    @Test
    fun chapterUrlEntryMovedToTopRowWithBrowserOrWebViewRouting() {
        val chrome = chromeSource()
        val activity = activitySource()

        assertTrue(chrome.contains("chapterUrl"))
        // 点按：浏览器开 / 站内 WebView 承接（旧 onClickChapterUrl 口径）。
        assertTrue(activity.contains("openUrl(url.substringBefore(\",{\"))"))
        assertTrue(activity.contains("WebViewActivity"))
        assertTrue(activity.contains("AppConfig.readUrlInBrowser"))
        // 长按：切换浏览器打开偏好（旧 onLongClickChapterUrl 口径）。
        assertTrue(activity.contains("R.string.use_browser_open"))
    }

    // ── 9. 书源动作 ────────────────────────────────────────────────────────────
    @Test
    fun sourceActionEntryMovedToTopRowWithPopupMenu() {
        val chrome = chromeSource()
        val activity = activitySource()

        assertTrue(chrome.contains("sourceLabel"))
        assertTrue(activity.contains("popupActionMenu(activity)"))
        // 轻菜单四项照旧壳：登录 / 本章付费 / 编辑书源 / 禁用书源。
        assertTrue(activity.contains("R.string.login"))
        assertTrue(activity.contains("R.string.chapter_pay"))
        assertTrue(activity.contains("R.string.edit_book_source"))
        assertTrue(activity.contains("R.string.disable_book_source"))
    }

    // ── 10. 自定义按钮 ─────────────────────────────────────────────────────────
    @Test
    fun customButtonEntryMovedToTopRowWithSourceCallback() {
        val chrome = chromeSource()
        val activity = activitySource()

        assertTrue(chrome.contains("customVisible"))
        // 点按 / 长按收口 SourceCallBack.callBackBtn，事件常量照旧壳。
        assertTrue(activity.contains("SourceCallBack.CLICK_CUSTOM_BUTTON"))
        assertTrue(activity.contains("SourceCallBack.LONG_CLICK_CUSTOM_BUTTON"))
        assertTrue(activity.contains("SourceCallBack.callBackBtn("))
    }

    // ── 禁用色承接（旧 Selector 40% 透明度的 Compose 承担者）────────────────────
    @Test
    fun chapterNavDisabledColorKeptAtFortyPercent() {
        val panels = panelsSource()
        assertTrue(panels.contains("chapterNavColor"))
        assertTrue(panels.contains("copy(alpha = 0.4f)"))
    }

    private fun panelsSource() = readProjectFile(
        "src/main/java/io/legado/app/ui/book/read/ink/InkReaderPanels.kt"
    )

    private fun chromeSource() = readProjectFile(
        "src/main/java/io/legado/app/ui/book/read/ink/InkReaderChrome.kt"
    )

    // 拆6 后壳菜单/亮度域业务体纯搬移到 ChromeMenuController；拆7 后书源脚本回调搬到 SourceCallbackController。
    // 断言源合并三处，仍是读生产源字面量、不做自比。
    private fun activitySource(): String = readProjectFile(
        "src/main/java/io/legado/app/ui/book/read/ReadBookActivity.kt"
    ) + "\n" + readProjectFile(
        "src/main/java/io/legado/app/ui/book/read/ChromeMenuController.kt"
    ) + "\n" + readProjectFile(
        "src/main/java/io/legado/app/ui/book/read/SourceCallbackController.kt"
    )

    private fun readProjectFile(pathInApp: String): String = projectFile(pathInApp).readText()

    private fun projectFile(pathInApp: String): File = sequenceOf(
        File(pathInApp),
        File("app/$pathInApp")
    ).first(File::isFile)
}
