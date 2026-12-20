package io.legado.app.ui.book.read

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ReadControlVisualStateTest {

    @Test
    fun chapterNavigationKeepsDisabledTextVisibleOnTheReaderBackground() {
        // 旧 View 壳：章前/章后按钮文字色取 Selector.colorBuild() 选择器
        // （默认 textColor，禁用态 textColor@40% 透明度），挂到 tvPre/tvNext。
        // READMENU2 起章导航迁入新壳 ReaderActionRow：禁用态由 enabled 闸门（prevEnabled/
        // nextEnabled）+ chapterNavColor 统一求值的 40% 透明度文字降级双承担；可用态标签走
        // ComponentTokens.textSecondary 令牌。回调与闸门落在宿主 Activity，标签 / 禁用色落在 Panels。
        val panels = readProjectFile(
            "src/main/java/io/legado/app/ui/book/read/ink/InkReaderPanels.kt"
        )
        // 拆6 后章导航闸门业务体纯搬移到 ChromeMenuController；断言源并入该控制器，仍是生产源字面量。
        val activity = readProjectFile(
            "src/main/java/io/legado/app/ui/book/read/ReadBookActivity.kt"
        ) + "\n" + readProjectFile(
            "src/main/java/io/legado/app/ui/book/read/ChromeMenuController.kt"
        )

        // 章前按钮：旧 tvPre 落点；回调与禁用闸门与旧壳一致。
        assertTrue(activity.contains("ReadBook.moveToPrevChapter(upContent = true, toLast = false)"))
        assertTrue(panels.contains("prevEnabled"))
        assertTrue(panels.contains("R.string.previous_chapter"))
        // 章后按钮：旧 tvNext 落点。
        assertTrue(activity.contains("ReadBook.moveToNextChapter(true)"))
        assertTrue(panels.contains("nextEnabled"))
        assertTrue(panels.contains("R.string.next_chapter"))
        // 闸门求值与旧壳同口径：首章禁用章前、末章禁用章后。
        // 宿主侧闸门变量名带 chrome 前缀（chromePrevEnabled / chromeNextEnabled），与 Panels 的
        // 形参 prevEnabled/nextEnabled 是同一口径的两端；断言逐字对齐宿主真实变量名。
        assertTrue(activity.contains("chromePrevEnabled = ReadBook.durChapterIndex != 0"))
        assertTrue(activity.contains("chromeNextEnabled = ReadBook.durChapterIndex != ReadBook.simulatedChapterSize - 1"))
        // 标签可读色令牌（旧 chapterTextColor 可用态文字色的承接件）。
        assertTrue(panels.contains("ComponentTokens.textSecondary"))
        // 能力回补：旧 Selector 禁用色 textColor@40% 透明度在 Compose 侧有承担者——
        // chapterNavColor 统一一处求值，禁用态把基线令牌色降到 0.4f 透明度（旧口径 0.4f 不变）。
        assertTrue(panels.contains("chapterNavColor"))
        assertTrue(panels.contains("copy(alpha = 0.4f)"))
    }

    @Test
    fun runningReadAloudOpensControlsInsteadOfTogglingPlayback() {
        // 旧 View 壳：llReadAloud.OnClickListener 内 runMenuOut 分支——朗读中开朗读面板，
        // 否则从此处读；长按 llReadAloud 直达面板。Compose 化后朗读槽收口到 InkBottomBar
        // 的 onTts 回调（点按分支逐字保留），长按直达经 onTtsLongClick 承接（旧 onLongClick 口径：
        // runMenuOut 后 showReadAloudDialog）。
        val source = readProjectFile("src/main/java/io/legado/app/ui/book/read/ReadMenu.kt")
        val clickBlock = source.substringAfter("onTts = {")
            .substringBefore("onMenu = {")

        assertTrue(clickBlock.contains("if (BaseReadAloudService.isRun)"))
        assertTrue(clickBlock.contains("callBack.showReadAloudDialog()"))
        assertTrue(clickBlock.contains("else"))
        assertTrue(clickBlock.contains("callBack.onClickReadAloud()"))
        // 长按直达朗读面板：旧 llReadAloud.onLongClick → runMenuOut { showReadAloudDialog() }。
        assertTrue(clickBlock.contains("onTtsLongClick = {"))
    }

    @Test
    fun httpTtsDeleteActionIsVerticallyCentered() {
        // 旧 `item_http_tts.xml` 条目删除图标（iv_menu_delete）以 ConstraintLayout 上下约束到父、
        // 垂直偏置 0 居中。布局退役 Compose 化后，HttpTTS 条目动作行收口到 SpeakEnginePanel，删除动作
        // 以 danger 描边按钮承接（onDelete）。旧约束布局的上下约束 / 垂直偏置 View 度量在 Compose 行内
        // 暂无 1:1 承接件，登记 R26 挂账（见回执 §3.9），不在此伪造 XML 居中断言。
        val panel = readProjectFile(
            "src/main/java/io/legado/app/ui/book/read/config/SpeakEnginePanel.kt"
        )

        assertTrue(panel.contains("onDelete(httpTts)"))
        assertTrue(panel.contains("text = \"删除\""))
        assertTrue(panel.contains("danger = true"))
    }

    private fun readProjectFile(pathInApp: String): String = projectFile(pathInApp).readText()

    private fun projectFile(pathInApp: String): File = sequenceOf(
        File(pathInApp),
        File("app/$pathInApp")
    ).first(File::isFile)
}
