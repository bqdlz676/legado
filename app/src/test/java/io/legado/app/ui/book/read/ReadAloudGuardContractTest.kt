package io.legado.app.ui.book.read

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 朗读链 17 条复审修复的源码契约把关：不编译 APK，逐文件核对守卫写法落位、旧口径已清除。
 * 新增守卫逻辑的纯函数回归见 service/ReadAloudIndexGuardTest.kt。
 */
class ReadAloudGuardContractTest {

    private fun projectFile(pathInApp: String): File {
        return listOf(File(pathInApp), File("app/$pathInApp"))
            .firstOrNull { it.isFile }
            ?: error("Missing project file: $pathInApp")
    }

    private fun source(pathInApp: String): String = projectFile(pathInApp).readText()

    @Test
    fun `tts service guards paragraph and content list indexes`() {
        val tts = source("src/main/java/io/legado/app/service/TTSReadAloudService.kt")
        assertTrue(tts.contains("paragraphs.getOrNull(i)"))
        assertTrue(tts.contains("contentList.getOrNull(nowSpeak)"))
        assertTrue(tts.contains(".coerceIn(0, paragraphText.length)"))
        assertFalse(tts.contains("paragraphs[i]"))
        assertFalse(tts.contains("contentList[nowSpeak]"))
    }

    @Test
    fun `http service guards playback position and clips stale offsets`() {
        val http = source("src/main/java/io/legado/app/service/HttpReadAloudService.kt")
        assertTrue(http.contains("contentList.getOrNull(nowSpeak)?.length"))
        assertTrue(http.contains("contentList.getOrNull(nowSpeak) ?: return"))
        assertTrue(http.contains("paragraphStartPos.coerceIn(0, text.length)"))
        assertTrue(http.contains("silentSoundNames.contains"))
        assertTrue(http.contains("runBlocking"))
        assertTrue(http.contains("ensureSessionActive"))
    }

    @Test
    fun `base service clamps cursor, keeps default cover on failure, drops dead condition`() {
        val base = source("src/main/java/io/legado/app/service/BaseReadAloudService.kt")
        assertTrue(base.contains("while (nowSpeak > 0 && current.matches("))
        assertTrue(base.contains("clampSpeechIndex("))
        assertTrue(base.contains("朗读封面加载失败"))
        assertTrue(base.contains("?: \"\""))
        assertFalse(base.contains("\"null\""))
        assertFalse(base.contains("timeMinute >= 0"))
        assertFalse(base.contains("paragraphs[nowSpeak]"))
    }

    @Test
    fun `text chapter caches regex once and clips read offset`() {
        val chapter = source("src/main/java/io/legado/app/ui/book/read/page/entities/TextChapter.kt")
        assertTrue(chapter.contains("SPEECH_STRIP_REGEX"))
        assertTrue(chapter.contains("pages[index].text.replace(SPEECH_STRIP_REGEX, \" \")"))
        assertTrue(chapter.contains("startPos.coerceIn(0, stringBuilder.length)"))
        assertFalse(chapter.contains("if (isCompleted) pageParagraphs"))
        assertFalse(chapter.contains("if (isCompleted) paragraphs"))
    }

    @Test
    fun `read aloud entries all route through unified start compat`() {
        val readAloud = source("src/main/java/io/legado/app/model/ReadAloud.kt")
        assertTrue(readAloud.contains("private fun startCompat(context: Context, intent: Intent)"))
        // 1 个定义 + 13 个朗读控制入口调用。
        assertEquals(14, readAloud.countOccurrences("startCompat("))
        // 直启服务只允许出现在 startCompat 内部一次，入口不再各自直启。
        assertEquals(1, readAloud.countOccurrences("context.startForegroundServiceCompat(intent)"))
    }

    @Test
    fun `book info view model drops non null assertions on book data`() {
        val info = source("src/main/java/io/legado/app/ui/book/info/BookInfoViewModel.kt")
        assertFalse(info.contains("bookData.value!!"))
        assertFalse(info.contains("downloadUrls!!"))
        assertTrue(info.contains("bookData.value ?: "))
    }

    @Test
    fun `search content keeps processor nullable and does not rewrite entity title`() {
        val search = source("src/main/java/io/legado/app/ui/book/searchContent/SearchContentViewModel.kt")
        assertFalse(search.contains("contentProcessor!!"))
        assertFalse(search.contains("chapter.title ="))
        assertTrue(search.contains("contentProcessor ?: return searchResultsWithinChapter"))
    }

    @Test
    fun `change source view model drops source and pool non null assertions`() {
        val change = source("src/main/java/io/legado/app/ui/book/changesource/ChangeBookSourceViewModel.kt")
        assertFalse(change.contains("oldBook!!"))
        assertFalse(change.contains("source!!"))
        assertFalse(change.contains("searchPool!!"))
        assertTrue(change.contains("searchPool ?: Dispatchers.Default"))
    }

    @Test
    fun `highlight style lookup guards ragged styles shape`() {
        val view = source("src/main/java/io/legado/app/ui/book/read/page/ContentTextView.kt")
        assertTrue(view.contains("styles.getOrNull(lineIndex)?.getOrNull(columnIndex)"))
    }

    @Test
    fun `read book falls back to zero chapter position instead of max value`() {
        val book = source("src/main/java/io/legado/app/model/ReadBook.kt")
        assertTrue(book.contains("prevTextChapter?.lastReadLength ?: 0"))
        assertFalse(book.contains("lastReadLength ?: Int.MAX_VALUE"))
    }

    private fun String.countOccurrences(needle: String): Int {
        var index = 0
        var count = 0
        while (true) {
            index = index.indexOf(needle, index)
            if (index < 0) break
            count++
            index += needle.length
        }
        return count
    }
}
