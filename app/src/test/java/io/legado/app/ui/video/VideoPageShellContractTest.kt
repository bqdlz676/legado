package io.legado.app.ui.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 视频播放页墨壳契约断言（源码级回源）。
 *
 * 〔口径〕档位分类纯函数直调：缓冲中 / 失败可重试 / 空剧集 / 就绪；宿主装配与重试 / 起播 /
 * 全屏 / 倍速 / 播控回调逐条回源生产源码。色值只取 ComponentTokens，禁裸 hex 与 material3。
 * 文案与调用字面量逐字抄自生产屏，不在测试内另造口径。
 */
class VideoPageShellContractTest {

    @Test
    fun `stage prioritizes error then loading then empty then ready`() {
        // 失败 > 加载中 > 空态 > 就绪；同一时刻只显一档浮层。
        assertEquals(VideoPageStage.ERROR, VideoPageStage.classify(loading = false, hasError = true, empty = false))
        assertEquals(VideoPageStage.LOADING, VideoPageStage.classify(loading = true, hasError = false, empty = true))
        assertEquals(VideoPageStage.EMPTY, VideoPageStage.classify(loading = false, hasError = false, empty = true))
        assertEquals(VideoPageStage.READY, VideoPageStage.classify(loading = false, hasError = false, empty = false))
        // 错误与加载同时命中时优先失败档。
        assertEquals(VideoPageStage.ERROR, VideoPageStage.classify(loading = true, hasError = true, empty = false))
    }

    @Test
    fun `shell uses tokens and touch target contract without material3 or hex`() {
        val shell = source("app/src/main/java/io/legado/app/ui/video/VideoPageShell.kt")
        assertFalse(shell.contains("material3"))
        assertFalse(Regex("0x[0-9a-fA-F]{6}").containsMatchIn(shell))
        // 触达区统一引用组件系统参数最小触控档，不在壳内另写触控数值。
        assertTrue(shell.contains("ComponentSystemParams.MIN_TOUCH_TARGET_DP"))
        // 播控层入口齐备：返回 / 播放暂停 / 进度跳转 / 倍速 / 全屏 / 重试。
        assertTrue(shell.contains("onBack: () -> Unit"))
        assertTrue(shell.contains("onPlayPause: () -> Unit"))
        assertTrue(shell.contains("onSeek: (Float) -> Unit"))
        assertTrue(shell.contains("onSpeed: () -> Unit"))
        assertTrue(shell.contains("onFullscreen: () -> Unit"))
        assertTrue(shell.contains("onRetry: () -> Unit"))
        // 三档浮层真实挂接：加载 / 失败可重试 / 空剧集。
        assertTrue(shell.contains("VideoPageStage.LOADING"))
        assertTrue(shell.contains("VideoPageStage.ERROR"))
        assertTrue(shell.contains("VideoPageStage.EMPTY"))
        assertTrue(shell.contains("VideoPageStage.READY"))
    }

    @Test
    fun `activity hosts legacy surface in AndroidView and bridges to existing play chain`() {
        val activity = source("app/src/main/java/io/legado/app/ui/video/VideoPlayerActivity.kt")
        // Compose 宿主装配：renderCompose 入口 + setContent 挂 VideoPageShell。
        assertTrue(activity.contains("override fun renderCompose()"))
        assertTrue(activity.contains("setContent {"))
        assertTrue(activity.contains("VideoPageShell("))
        // 画面本体经 AndroidView 原样包裹；解码 / 渲染链不重写。
        assertTrue(activity.contains("AndroidView(factory = { legacyHost }"))
        assertTrue(activity.contains("LayoutInflater.from(this)"))
        // 播控回调回灌既有 GSY / VideoPlay 链路，不另立播放器实例。
        assertTrue(activity.contains("playerView.findViewById<View>(R.id.start)?.performClick()"))
        assertTrue(activity.contains("playerView.findViewById<View>(R.id.playback_speed)?.performClick()"))
        assertTrue(activity.contains("onFullscreen = { toggleFullScreen() }"))
        // 失败重试回灌既有 startPlay 解码链路。
        assertTrue(activity.contains("VideoPlay.startPlay(playerView)"))
        assertTrue(activity.contains("private fun retryPlay()"))
        // 失败档由 onErrorOverlay 抬起；起播成功回到就绪 / 空剧集档。
        assertTrue(activity.contains("pageStage = VideoPageStage.ERROR"))
        assertTrue(activity.contains("VideoPageStage.EMPTY"))
        assertTrue(activity.contains("VideoPageStage.READY"))
        // 旧 ViewBinding 链已摘除，不留兼容层。
        assertFalse(activity.contains("ActivityVideoPlayerBinding"))
        assertFalse(activity.contains("viewBinding("))
        assertFalse(activity.contains("material3"))
        assertFalse(Regex("0x[0-9a-fA-F]{6}").containsMatchIn(activity))
    }

    private fun source(relativePath: String): String {
        return File(repositoryRoot(), relativePath).readText()
    }

    private fun repositoryRoot(): File {
        val userDir = requireNotNull(System.getProperty("user.dir"))
        return generateSequence(File(userDir)) { it.parentFile }
            .first { File(it, "app/src/main").isDirectory }
    }
}
