package io.legado.app.ui.book.read

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 「回到朗读位置」动作契约（旧 `view_read_aloud_float_bar.xml` 浮条布局已退役，断言搬迁到 Compose 承接件）。
 *
 * 旧浮条 View 绑定：`ll_back_to_speech` 点击接线到 Activity `backToSpeakingPosition()`。
 * 新实现：浮条为 Compose [ReadAloudControls]，回到朗读位置条目 `onClick = ::onBackToSpeech`，
 * 回调经宿主出口 `onAloudBarBackToSpeech()` 接到既有 `backToSpeakingPosition()`；朗读对话框本身
 * 不重复绑定回到朗读位置动作。
 */
class ReadAloudBackToSpeechActionTest {

    @Test
    fun `floating bar owns back to speaking position control`() {
        val controls = readProjectFile(
            "src/main/java/io/legado/app/ui/book/read/ReadAloudControls.kt"
        )
        val dialog = readProjectFile(
            "src/main/java/io/legado/app/ui/book/read/config/ReadAloudDialog.kt"
        )

        // 旧：浮条布局含 `ll_back_to_speech` 条目与回到朗读位置文案；新：Compose 条目接 onBackToSpeech。
        assertTrue(controls.contains("::onBackToSpeech"))
        assertTrue(controls.contains("R.string.back_to_speaking_position"))
        assertFalse(dialog.contains("iv_back_to_speech"))
    }

    @Test
    fun `read aloud dialog does not bind a duplicate back action`() {
        val dialogKt = readProjectFile(
            "src/main/java/io/legado/app/ui/book/read/config/ReadAloudDialog.kt"
        )

        assertFalse(dialogKt.contains("ivBackToSpeech"))
        assertFalse(dialogKt.contains("callBack?.backToSpeakingPosition()"))
    }

    @Test
    fun `floating back action restores follow and requests jump`() {
        val controls = readProjectFile(
            "src/main/java/io/legado/app/ui/book/read/ReadAloudControls.kt"
        )
        val activityKt = readProjectFile(
            "src/main/java/io/legado/app/ui/book/read/ReadBookActivity.kt"
        )
        val controllerKt = readProjectFile(
            "src/main/java/io/legado/app/ui/book/read/ReadAloudController.kt"
        )

        // 旧：浮条点击监听器调 Activity 回到朗读位置；新：Compose 条目回调 → 宿主出口 → 控制器既有覆写方法。
        assertTrue(controls.contains("::onBackToSpeech"))
        assertTrue(activityKt.contains("fun onAloudBarBackToSpeech() = readAloudController.onAloudBarBackToSpeech()"))
        assertTrue(controllerKt.contains("fun onAloudBarBackToSpeech() = backToSpeakingPosition()"))
        assertTrue(activityKt.contains("override fun backToSpeakingPosition()"))
        assertTrue(controllerKt.contains("ReadAloud.restoreReadAloudFollow()"))
    }

    @Test
    fun `cross chapter jump opens the speaking chapter at the spoken position`() {
        val controllerKt = readProjectFile(
            "src/main/java/io/legado/app/ui/book/read/ReadAloudController.kt"
        )

        // Cross-chapter must be precise: open the speaking chapter AT the spoken char position,
        // not just the chapter start.
        assertTrue(controllerKt.contains("ReadBook.openChapter(speakingChapterIndex,"))
    }

    @Test
    fun `back to speaking position strings are localized`() {
        // 英文文案在 values-en；values/ 为中文默认镜像，values-zh 为中文镜像复核。
        val enStrings = readProjectFile("src/main/res/values-en/strings.xml")
        val zhStrings = readProjectFile("src/main/res/values-zh/strings.xml")

        assertTrue(enStrings.contains("<string name=\"back_to_speaking_position\">Back to speaking position</string>"))
        assertTrue(zhStrings.contains("<string name=\"back_to_speaking_position\">回到朗读位置</string>"))
    }

    private fun readProjectFile(pathInApp: String): String {
        val candidates = listOf(
            File(pathInApp),
            File("app/$pathInApp")
        )
        return candidates.first { it.isFile }.readText()
    }
}
