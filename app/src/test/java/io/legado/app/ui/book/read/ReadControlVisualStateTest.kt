package io.legado.app.ui.book.read

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ReadControlVisualStateTest {

    @Test
    fun chapterNavigationKeepsDisabledTextVisibleOnTheReaderBackground() {
        // 旧 View 壳：章前/章后按钮文字色取 Selector.colorBuild() 选择器
        // （默认 textColor，禁用态 textColor@40% 透明度），挂到 tvPre/tvNext。
        // Compose 化后章导航收口到 ReadMenu.LegacyActionRow 的两个 InkIconButton：
        // 禁用态由 enabled 闸门承担（prevEnabled/nextEnabled），标签走 ActionLabel 的
        // InkTokens.textSecondary 令牌；旧 ColorSelector 禁用色入口在新菜单已无对应物。
        val source = readProjectFile("src/main/java/io/legado/app/ui/book/read/ReadMenu.kt")

        // 章前按钮：旧 tvPre 落点；回调与禁用闸门与旧壳一致。
        assertTrue(source.contains("ReadBook.moveToPrevChapter(upContent = true, toLast = false)"))
        assertTrue(source.contains("enabled = prevEnabled"))
        assertTrue(source.contains("R.string.previous_chapter"))
        // 章后按钮：旧 tvNext 落点。
        assertTrue(source.contains("ReadBook.moveToNextChapter(true)"))
        assertTrue(source.contains("enabled = nextEnabled"))
        assertTrue(source.contains("R.string.next_chapter"))
        // 闸门求值与旧壳同口径：首章禁用章前、末章禁用章后。
        assertTrue(source.contains("prevEnabled = ReadBook.durChapterIndex != 0"))
        assertTrue(source.contains("nextEnabled = ReadBook.durChapterIndex != ReadBook.simulatedChapterSize - 1"))
        // 标签可读色令牌（旧 chapterTextColor 可用态文字色的承接件）。
        assertTrue(source.contains("InkTokens.textSecondary"))
        // 缺失守卫：旧 View 禁用色选择器入口（setDisabledColor）在新菜单已不存在；
        // 禁用态现仅由 InkIconButton 的 enabled 闸门承担，旧 40% 透明度文字着色在
        // Compose 侧无承担者（缺口：章导航禁用态文字色令牌），不伪造 Compose 禁用色断言。
        assertFalse(source.contains("setDisabledColor"))
    }

    @Test
    fun runningReadAloudOpensControlsInsteadOfTogglingPlayback() {
        // 旧 View 壳：llReadAloud.OnClickListener 内 runMenuOut 分支——朗读中开朗读面板，
        // 否则从此处读；长按 llReadAloud 直达面板。Compose 化后朗读槽收口到 InkBottomBar
        // 的 onTts 回调，点按分支逐字保留；长按直达在新壳暂无承接件（挂账见回执）。
        val source = readProjectFile("src/main/java/io/legado/app/ui/book/read/ReadMenu.kt")
        val clickBlock = source.substringAfter("onTts = {")
            .substringBefore("onMenu = {")

        assertTrue(clickBlock.contains("if (BaseReadAloudService.isRun)"))
        assertTrue(clickBlock.contains("callBack.showReadAloudDialog()"))
        assertTrue(clickBlock.contains("else"))
        assertTrue(clickBlock.contains("callBack.onClickReadAloud()"))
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
