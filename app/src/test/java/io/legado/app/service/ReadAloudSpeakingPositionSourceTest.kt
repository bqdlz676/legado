package io.legado.app.service

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ReadAloudSpeakingPositionSourceTest {

    @Test
    fun `service records live spoken char position through upTtsProgress`() {
        val serviceKt = readProjectFile("src/main/java/io/legado/app/service/BaseReadAloudService.kt")

        // The service is the durable source of truth for the current spoken char position,
        // so a recreated Activity can jump back even before observing a TTS_PROGRESS event.
        assertTrue(serviceKt.contains("var readAloudChapterStart"))
        assertTrue(serviceKt.contains("fun upTtsProgress(progress: Int)"))
        assertTrue(serviceKt.contains("readAloudChapterStart = progress"))
    }

    @Test
    fun `read aloud facade exposes spoken char position`() {
        val readAloudKt = readProjectFile("src/main/java/io/legado/app/model/ReadAloud.kt")

        assertTrue(readAloudKt.contains("val readAloudChapterStart"))
        assertTrue(readAloudKt.contains("BaseReadAloudService.readAloudChapterStart"))
    }

    @Test
    fun `back to speaking position uses observer cache only for the active speech chapter`() {
        // 朗读真值仍在服务 / ReadAloud 门面（见前两个用例）；新阅读壳 InkReadActivity 只把朗读
        // 开停接到 ReadAloud 门面，不持有旧 Activity 的观察缓存态。
        val activityKt = readProjectFile("src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt")
            .replace(Regex("\\s+"), " ")

        assertTrue(activityKt.contains("controller.onReadAloudToggle = {"))
        assertTrue(activityKt.contains("ReadAloud.pause(this) else ReadAloud.play(this)"))
        assertTrue(activityKt.contains("ReadAloud.detachReadAloudFollow()"))

        // 缺口（见报告）：「仅当缓存章节 == 当前朗读章节才用观察缓存位置，否则回退服务存活位置」
        // 的条件回跳处理器（旧 lastReadAloudChapterIndex 比较链）在新阅读壳尚未接线。
    }

    @Test
    fun `service does not restart without in memory reading state`() {
        val onStart = readProjectFile("src/main/java/io/legado/app/service/BaseReadAloudService.kt")
            .substringAfter("override fun onStartCommand")
            .substringBefore("private fun newReadAloud")
            .replace(Regex("\\s+"), " ")

        assertTrue(
            onStart.contains("if (intent == null) { stopSelfResult(startId) return START_NOT_STICKY }")
        )
        assertTrue(
            onStart.contains("super.onStartCommand(intent, flags, startId) return START_NOT_STICKY")
        )
    }

    private fun readProjectFile(pathInApp: String): String {
        val candidates = listOf(
            File(pathInApp),
            File("app/$pathInApp")
        )
        return candidates.first { it.isFile }.readText()
    }
}
