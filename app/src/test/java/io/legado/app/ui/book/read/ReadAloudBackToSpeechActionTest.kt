package io.legado.app.ui.book.read

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ReadAloudBackToSpeechActionTest {

    // 已退役四例（旧 ReadBookActivity / ReadAloudDialog 随 08fd6668b 删除，新壳无朗读回到说话位置链路）：
    //  1. `floating bar owns back to speaking position control`
    //     → 旧 view_read_aloud_float_bar.xml 的 ll_back_to_speech 条目；布局为无宿主引用的残留资源。
    //  2. `read aloud dialog does not bind a duplicate back action`
    //     → 旧 ReadAloudDialog.kt 不绑 ivBackToSpeech/backToSpeakingPosition 的负向结构断言。
    //  3. `floating back action restores follow and requests jump`
    //     → 旧 Activity llBackToSpeech 点击 → backToSpeakingPosition() → ReadAloud.restoreReadAloudFollow()。
    //  4. `cross chapter jump opens the speaking chapter at the spoken position`
    //     → 旧 Activity 跨章 ReadBook.openChapter(speakingChapterIndex, ...) 落到朗读字符位置而非章首。
    // 模型侧 ReadAloud.restoreReadAloudFollow/detachReadAloudFollow 与跨章开章能力仍存活，宿主回跳链路待补
    // （缺口 B-回到朗读位置）。

    @Test
    fun `back to speaking position strings are localized`() {
        val defaultStrings = readProjectFile("src/main/res/values/strings.xml")
        val zhStrings = readProjectFile("src/main/res/values-zh/strings.xml")

        assertTrue(defaultStrings.contains("<string name=\"back_to_speaking_position\">Back to speaking position</string>"))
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
