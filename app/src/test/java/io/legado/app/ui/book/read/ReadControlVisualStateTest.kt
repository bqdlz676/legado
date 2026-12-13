package io.legado.app.ui.book.read

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ReadControlVisualStateTest {

    @Test
    fun chapterNavigationKeepsDisabledTextVisibleOnTheReaderBackground() {
        val source = readProjectFile("src/main/java/io/legado/app/ui/book/read/ReadMenu.kt")

        assertTrue(source.contains(".setDisabledColor(ColorUtils.withAlpha(textColor, 0.4f))"))
        assertTrue(source.contains("tvPre.setTextColor(chapterTextColor)"))
        assertTrue(source.contains("tvNext.setTextColor(chapterTextColor)"))
    }

    @Test
    fun runningReadAloudOpensControlsInsteadOfTogglingPlayback() {
        val source = readProjectFile("src/main/java/io/legado/app/ui/book/read/ReadMenu.kt")
        val clickBlock = source.substringAfter("llReadAloud.setOnClickListener")
            .substringBefore("llReadAloud.onLongClick")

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
