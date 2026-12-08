package io.legado.app.model

import io.legado.app.data.entities.ReadRecord
import io.legado.app.data.entities.Book
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 音频阅读时长追踪的区间归属与结算契约守卫。
 *
 * 守的边界：重复 start/stop 每个播放区间只计一次；活动区间归属原书，同名不同作者开独立记录；
 * 切书数据不改前一书作者 / 章节 / 封面；服务只记实际播放态；代际失效先结算旧播放再停播放器。
 */
class AudioReadTimeTrackerTest {

    @Test
    fun `duplicate starts and stops count each playing interval once`() {
        val tracker = AudioReadTimeTracker()
        tracker.setRecord(ReadRecord(bookName = "book", readTime = 100))

        tracker.start(1_000)
        tracker.start(1_500)
        val first = requireNotNull(tracker.stop(2_000, 10_000)) { "结束区间应返回已结算记录" }
        assertEquals(1_100L, first.first.readTime)
        assertEquals(1_000L, first.second)
        assertNull(tracker.stop(2_500, 11_000))

        tracker.start(3_000)
        val next = requireNotNull(tracker.stop(3_500, 12_000)) { "结束区间应返回已结算记录" }
        assertEquals(1_600L, next.first.readTime)
        assertEquals(500L, next.second)
    }

    @Test
    fun `an active interval remains assigned to its original book`() {
        val tracker = AudioReadTimeTracker()
        tracker.setRecord(ReadRecord(bookName = "first"))
        tracker.start(100)
        tracker.setRecord(ReadRecord(bookName = "second"))

        assertEquals("first", tracker.stop(200, 1_000)?.first?.bookName)
        tracker.start(300)
        assertEquals("second", tracker.stop(450, 2_000)?.first?.bookName)
    }

    @Test
    fun `same title with another author starts a separate record without reassigning the active interval`() {
        val tracker = AudioReadTimeTracker()
        tracker.setRecord(ReadRecord(bookName = "book", author = "A", readTime = 100))
        tracker.start(100)
        tracker.setRecord(ReadRecord(bookName = "book", author = "B", readTime = 500))
        val a = requireNotNull(tracker.stop(200, 1_000)) { "结束区间应返回已结算记录" }.first
        assertEquals("A", a.author)
        assertEquals(200L, a.readTime)
        tracker.start(300)
        val b = requireNotNull(tracker.stop(450, 2_000)) { "结束区间应返回已结算记录" }.first
        assertEquals("B", b.author)
        assertEquals(650L, b.readTime)
    }

    @Test
    fun `switching book data cannot change the previous authors chapter or cover`() {
        val tracker = AudioReadTimeTracker()
        val original = ReadRecord(bookName = "book", author = "A", lastChapterTitle = "A chapter", coverUrl = "A cover")
        tracker.setRecord(original)
        tracker.start(100)
        val other = Book(bookUrl = "B", name = "book", author = "B",
            durChapterTitle = "B chapter", coverUrl = "B cover")
        tracker.updateSnapshot(other, 9, 50)
        val saved = requireNotNull(tracker.stop(200, 1000)) { "结束区间应返回已结算记录" }.first
        assertEquals("A", saved.author)
        assertEquals("A chapter", saved.lastChapterTitle)
        assertEquals("A cover", saved.coverUrl)
    }

    @Test
    fun `service records only actual playing state`() {
        val source = projectFile(
            "src/main/java/io/legado/app/service/AudioPlayService.kt"
        ).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
        val callback = source.substringAfter("private fun handleIsPlayingChanged(")
            .substringBefore("override fun onSharedPreferenceChanged")
            .replace(Regex("\\s+"), " ")

        assertTrue(
            callback.contains(
                "if (isPlaying) { AudioPlay.markReadTimeStart() } else { AudioPlay.upReadTime() }"
            )
        )

        val preferenceCallback = source.substringAfter("override fun onSharedPreferenceChanged(")
            .substringBefore("private fun upMediaMetadata")
            .replace(Regex("\\s+"), " ")
        assertTrue(preferenceCallback.contains("key != PreferKey.enableReadRecord"))
        assertTrue(
            preferenceCallback.contains(
                "if (AppConfig.enableReadRecord && exoPlayer.isPlaying)"
            )
        )

        val model = projectFile("src/main/java/io/legado/app/model/AudioPlay.kt")
            .readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
            .replace(Regex("\\s+"), " ")
        assertTrue(model.contains("@Synchronized fun upReadTime()"))
        assertTrue(model.contains("executor.execute { record.saveWithCover(snapshotBook, elapsed) }"))

        val viewModel = projectFile(
            "src/main/java/io/legado/app/ui/book/audio/AudioPlayViewModel.kt"
        ).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
        assertTrue(viewModel.contains("AudioPlay.replaceBook(book)"))
    }

    @Test
    fun `generation invalidation settles old playback before stopping the player`() {
        val model = projectFile("src/main/java/io/legado/app/model/AudioPlay.kt").readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
        val stopRequest = model.substringAfter("private fun stopPlayAndGetGeneration()")
            .substringBefore("fun stopPlay()")
        val stopAction = stopRequest.indexOf("IntentAction.stopPlay")
        assertTrue(stopRequest.indexOf("invalidatePlayback()") in 0..<stopAction)

        val service = projectFile(
            "src/main/java/io/legado/app/service/AudioPlayService.kt"
        ).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
        val stopBranch = service.substringAfter("IntentAction.stopPlay -> {")
            .substringBefore("IntentAction.pause ->")
        val clearPlaying = stopBranch.indexOf("isPlaying = false")
        val settleReadTime = stopBranch.indexOf("AudioPlay.upReadTime()")
        val playerStop = stopBranch.indexOf("exoPlayer.stop()")
        assertTrue(clearPlaying in 0..<settleReadTime)
        assertTrue(settleReadTime in 0..<playerStop)
    }

    private fun projectFile(pathInApp: String): File {
        return listOf(File(pathInApp), File("app/$pathInApp"))
            .firstOrNull { it.isFile }
            ?: error("Missing project file: $pathInApp")
    }
}
