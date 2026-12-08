package io.legado.app.service

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 后台封面取用的源身份一致性契约守卫（源码静态闸门）。
 *
 * 守的边界：音频 / 朗读 / 视频 / 导出各端封面都带展示封面与封面源起源；视频快照与封面不回退到静态播放源，
 * 保证封面加载走与书籍匹配的书源，不串源。
 */
class BackgroundCoverSourceContractTest {

    @Test
    fun `background cover consumers keep the matching source identity`() {
        val loader = source("app/src/main/java/io/legado/app/help/glide/ImageLoader.kt")
        assertTrue(loader.contains("sourceOrigin: String? = null"))
        assertTrue(loader.contains("OkHttpModelLoader.sourceOriginOption"))

        val audio = source("app/src/main/java/io/legado/app/service/AudioPlayService.kt")
        val audioCover = audio.substringAfter("val book = AudioPlay.book")
            .substringBefore(".submit()")
        assertTrue(audioCover.contains("book?.getDisplayCover()"))
        assertTrue(audioCover.contains("book?.getCoverSourceOrigin()"))

        val readAloud = source("app/src/main/java/io/legado/app/service/BaseReadAloudService.kt")
        val readAloudCover = readAloud.substringAfter("val book = ReadBook.book")
            .substringBefore(".submit()")
        assertTrue(readAloudCover.contains("book?.getDisplayCover()"))
        assertTrue(readAloudCover.contains("book?.getCoverSourceOrigin()"))

        val video = source("app/src/main/java/io/legado/app/service/VideoPlayService.kt")
        val videoSnapshot = video.substringAfter("val book = VideoPlay.book")
            .substringBefore("execute {")
        assertTrue(videoSnapshot.contains("val coverPath ="))
        assertTrue(videoSnapshot.contains("book?.getDisplayCover() ?: VideoPlay.getDisplayCover()"))
        assertTrue(videoSnapshot.contains("if (book != null)"))
        assertTrue(videoSnapshot.contains("book.getCoverSourceOrigin()"))
        assertTrue(videoSnapshot.contains("VideoPlay.source?.getKey()"))
        assertFalse(videoSnapshot.contains("book.getCoverSourceOrigin() ?:"))

        val videoCover = video.substringAfter("execute {")
            .substringBefore(".submit()")
        assertTrue(videoCover.contains("coverPath"))
        assertTrue(videoCover.contains("sourceOrigin"))
        assertFalse(videoCover.contains("VideoPlay."))

        val export = source("app/src/main/java/io/legado/app/service/ExportBookService.kt")
        val exportCover = export.substringAfter("private fun setCover")
            .substringBefore("private suspend fun setEpubContent")
        assertTrue(exportCover.contains("book.getCoverSourceOrigin()"))
        assertTrue(exportCover.contains("OkHttpModelLoader.sourceOriginOption"))
    }

    private fun source(relativePath: String): String {
        return File(repositoryRoot(), relativePath).readText()
    }

    private fun repositoryRoot(): File {
        val userDir = requireNotNull(System.getProperty("user.dir")) { "工作目录系统属性应存在" }
        return generateSequence(File(userDir)) { it.parentFile }
            .first { File(it, "app/src/main").isDirectory }
    }
}
