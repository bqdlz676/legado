package io.legado.app.ui.book.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class AudioEpisodeUnitTest {

    @Test
    fun audioAndReadAloudKeepSeparateChineseCountUnits() {
        assertEquals("正在朗读（还剩 %d 章）", chineseString("read_aloud_timer_chapter"))
        assertEquals("正在播放（还剩 %d 集）", chineseString("playing_timer_chapter"))
        assertEquals("%d 章", chineseString("sleep_timer_chapters"))
        assertEquals("听完 %d 集", chineseString("audio_stop_chapters"))
        assertEquals("按集数", chineseString("sleep_timer_by_episode"))
        assertEquals("Chapters", defaultString("sleep_timer_by_episode"))
        assertEquals("第 %1\$d 集 · 共 %2\$d 集", chineseString("audio_chapter_progress"))
        assertEquals("Chapter %1\$d / %2\$d", defaultString("audio_chapter_progress"))
    }

    @Test
    fun audioPlayerUsesEpisodeLabelsWhileReadAloudKeepsChapterLabels() {
        val activity = projectFile(
            "src/main/java/io/legado/app/ui/book/audio/AudioPlayActivity.kt"
        ).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
        val readAloudDialog = projectFile(
            "src/main/java/io/legado/app/ui/book/read/config/ReadAloudDialog.kt"
        ).readText()
        val dialog = projectFile(
            "src/main/java/io/legado/app/ui/widget/dialog/SleepTimerDialog.kt"
        ).readText()
        val viewModel = projectFile(
            "src/main/java/io/legado/app/ui/book/audio/AudioPlayViewModel.kt"
        ).readText()

        assertTrue(activity.contains("R.string.audio_stop_chapters"))
        assertTrue(activity.contains("R.string.audio_chapter_progress"))
        assertTrue(activity.contains("AudioPlay.durChapterIndex + 1"))
        // 2026-12-14：Activity 侧改多行调用，断言语义不变，改跨行正则（原单行字面量已不存在）
        assertTrue(
            Regex("chapterIndexState = getString\\s*\\(\\s*R.string.audio_chapter_progress,")
                .containsMatchIn(activity),
        )
        assertTrue(activity.contains("chapterIndexState = null"))
        assertEquals(
            1,
            Regex("AudioPlay\\.upData\\(book, preserveProgress = true\\)")
                .findAll(viewModel).count(),
        )
        assertEquals(
            1,
            Regex("AudioPlay\\.upData\\(book, preserveProgress = false\\)")
                .findAll(viewModel).count(),
        )
        assertTrue(
            Regex(
                "SleepTimerDialog\\.newInstance\\(\\s*" +
                    "AudioPlayService\\.timeMinute,\\s*" +
                    "AudioPlayService\\.chapterToStop,\\s*" +
                    "useEpisodes = true,\\s*\\)"
            ).containsMatchIn(activity)
        )
        assertTrue(
            Regex(
                "SleepTimerDialog\\.newInstance\\(\\s*" +
                    "BaseReadAloudService\\.timeMinute,\\s*" +
                    "BaseReadAloudService\\.chapterToStop,\\s*\\)"
            ).containsMatchIn(readAloudDialog)
        )
        assertTrue(
            Regex(
                "if \\(useEpisodes\\)\\s*R\\.string\\.sleep_timer_by_episode\\s*" +
                    "else R\\.string\\.sleep_timer_by_chapter"
            ).containsMatchIn(dialog)
        )
        assertTrue(
            Regex(
                "if \\(useEpisodes\\)\\s*R\\.string\\.audio_stop_chapters\\s*" +
                    "else R\\.string\\.sleep_timer_chapters"
            ).containsMatchIn(dialog)
        )
    }

    @Test
    fun lyricPlayerWaitsForLayoutBeforeLoading() {
        val source = projectFile(
            "src/main/java/io/legado/app/ui/book/audio/AudioPlayActivity.kt"
        ).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
        val upLyric = source.substringAfter("override fun upLyric(lyric: String?)")
            .substringBefore("override fun upLyricP(position: Int)")
        val invisible = upLyric.indexOf("view.invisible()")
        val layout = upLyric.indexOf("view.doOnLayout")
        val widthGuard = upLyric.indexOf("target.width <= 32.dpToPx()")
        val retry = upLyric.indexOf("target.doOnNextLayout(::loadLyricWhenWide)")
        val load = upLyric.indexOf("view.loadLyric(lyricEntries)")
        val visible = upLyric.indexOf("view.visible()")

        assertTrue(invisible >= 0)
        assertTrue(layout > invisible)
        assertTrue(widthGuard >= 0)
        assertTrue(retry > widthGuard)
        assertTrue(load > widthGuard)
        assertTrue(visible > load)
        assertTrue(upLyric.indexOf("upLyricP(AudioPlay.durChapterPos)") > load)
    }

    @Test
    fun lyricPlayerHidesEmptyParsedLyricsAndRejectsStaleResults() {
        val source = projectFile(
            "src/main/java/io/legado/app/ui/book/audio/AudioPlayActivity.kt"
        ).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
        val upLyric = source.substringAfter("override fun upLyric(lyric: String?)")
            .substringBefore("override fun upLyricP(position: Int)")
        val hide = upLyric.indexOf("lyricView?.gone()")
        val background = upLyric.indexOf("withContext(Default)")
        val parse = upLyric.indexOf("LyricUtil.parseLrc(arrayOf(lyric, null))")
        val emptyOrStale = upLyric.indexOf(
            "if (oldLyric != lyric || lyricEntries.isNullOrEmpty()) return@launch"
        )
        val layout = upLyric.indexOf("fun loadLyricWhenWide(target:")
        val staleLayout = upLyric.indexOf("if (oldLyric != lyric) return", layout)
        val load = upLyric.indexOf("view.loadLyric(lyricEntries)")

        assertTrue(hide >= 0)
        assertTrue(background > hide)
        assertTrue(parse > background)
        assertTrue(emptyOrStale > parse)
        assertTrue(upLyric.indexOf("view.invisible()") > emptyOrStale)
        assertTrue(staleLayout > layout)
        assertTrue(load > staleLayout)
        assertTrue(upLyric.contains("setLabel(\"\")"))
    }

    private fun chineseString(name: String) = stringValue("values-zh", name)

    // 英文侧在 values-en（X28 资源归位后）；默认 values/ 是中文镜像，不再充当英文取值目录。
    private fun defaultString(name: String) = stringValue("values-en", name)

    private fun stringValue(directory: String, name: String): String {
        val document = DocumentBuilderFactory.newInstance()
            .newDocumentBuilder()
            .parse(projectFile("src/main/res/$directory/strings.xml"))
        return document.getElementsByTagName("string").let { nodes ->
            (0 until nodes.length)
                .map { nodes.item(it) as Element }
                .single { it.getAttribute("name") == name }
                .textContent
        }
    }

    private fun projectFile(pathInApp: String): File {
        return listOf(File(pathInApp), File("app/$pathInApp"))
            .firstOrNull { it.isFile }
            ?: error("Missing project file: $pathInApp")
    }
}
