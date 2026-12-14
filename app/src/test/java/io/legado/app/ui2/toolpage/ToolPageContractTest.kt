package io.legado.app.ui2.toolpage

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 四件低频工具页换皮契约（源码级断言，纯 JVM）。
 *
 * 口径：顶栏标题来源、三档浮层（加载 / 失败可重试 / 空态）挂钩点、色槽引用逐页核对；
 * 正文大件（WebView / 代码编辑器 / 播放器 Surface / 导入列表）保留原 View，解码器 / 编辑器生命周期不搬进 Compose。
 * 本类只读源码做字面量断言，不实例化 Activity。
 */
class ToolPageContractTest {

    @Test
    fun `web view page title comes from intent extra with loading fallback and keeps body webview`() {
        val source = File(repositoryRoot, WEBVIEW_PATH).readText()
        // 标题来源：Intent 附加 "title"，缺省回落既有 loading 文案；副标题来源 "sourceName"。
        assertTrue(source.contains("getStringExtra(\"title\")"))
        assertTrue(source.contains("R.string.loading"))
        assertTrue(source.contains("getStringExtra(\"sourceName\")"))
        // 正文大件保留：自绘 WebView 客户端 / 宿主仍在 Activity，未搬进 Compose。
        assertTrue(source.contains("WebViewClient"))
        // 壳已接线：attachToolPageShell 挂载壳，顶栏 / 三档浮层来自 ToolPageShell；正文 currentWebView 仍是旧 View。
        assertTrue(source.contains("attachToolPageShell"))
        assertTrue(source.contains("ToolPageShell"))
        assertTrue(source.contains("currentWebView"))
        // 三档真实可达：加载 / 失败可重试（refresh 回调）/ 空态均有触发点。
        assertTrue(source.contains("ToolPageState.Loading"))
        assertTrue(source.contains("ToolPageState.Error"))
        assertTrue(source.contains("ToolPageState.Empty"))
        assertTrue(source.contains("onRetry = { refresh() }"))
        // 色槽：进度指示取皮肤板 accent，不走裸 hex / Material 固定色。
        assertTrue(source.contains("SkinRegistry.default.palette"))
        assertFalse(source.contains("Color(0x"))
        assertFalse(source.contains("androidx.compose.material3"))
    }

    @Test
    fun `code edit page keeps safe editor and uses paper base with fail strings`() {
        val activity = File(repositoryRoot, CODE_EDIT_PATH).readText()
        val layout = File(repositoryRoot, CODE_EDIT_LAYOUT_PATH).readText()
        // 标题来源：既有 string edit_code（XML 顶栏口径）。
        assertTrue(layout.contains("@string/edit_code"))
        // 正文大件保留：sora CodeEditor 实例由 Activity 持有，生命周期 / 光标 / 输入法不进 Compose。
        assertTrue(activity.contains("CodeEditor"))
        // 壳已接线：attachToolPageShell 挂载壳；正文 editor（binding.editText）仍是旧 View。
        assertTrue(activity.contains("attachToolPageShell"))
        assertTrue(activity.contains("ToolPageShell"))
        assertTrue(activity.contains("binding.editText"))
        // 三档真实可达：加载 / 失败可重试（retryLoadEditor 回调）/ 空态均有触发点。
        assertTrue(activity.contains("ToolPageState.Loading"))
        assertTrue(activity.contains("ToolPageState.Error"))
        assertTrue(activity.contains("ToolPageState.Empty"))
        assertTrue(activity.contains("onRetry = { retryLoadEditor() }"))
        // 失败 / 读取失败文案沿用既有 string；底色取皮肤板 paperBase。
        assertTrue(activity.contains("R.string.safe_code_editor_load_failed"))
        assertTrue(activity.contains("R.string.safe_code_editor_read_failed"))
        assertTrue(activity.contains("paperBase"))
        assertFalse(activity.contains("Color(0x"))
        assertFalse(activity.contains("androidx.compose.material3"))
    }

    @Test
    fun `video player page title from video title extra and keeps surface plus error empty slots`() {
        val source = File(repositoryRoot, VIDEO_PATH).readText()
        // 标题来源：Intent 附加 "videoTitle"。
        assertTrue(source.contains("getStringExtra(\"videoTitle\")"))
        // 正文大件保留：GSY 播放器 Surface / 回调留在 Activity，解码器与全屏切换逻辑未动。
        assertTrue(source.contains("playerView"))
        // 壳已接线：renderCompose 挂 VideoPageShell；旧 XML 骨架经 AndroidView 挂正文槽，playerView 仍是旧 View。
        assertTrue(source.contains("override fun renderCompose()"))
        assertTrue(source.contains("VideoPageShell("))
        assertTrue(source.contains("AndroidView(factory = { legacyHost }"))
        assertTrue(source.contains("legacyHost.findViewById(R.id.playerView)"))
        // 三档真实可达：加载 / 失败可重试（startPlay 回调）/ 空态均有触发点。
        assertTrue(source.contains("VideoPageStage.LOADING"))
        assertTrue(source.contains("VideoPageStage.ERROR"))
        assertTrue(source.contains("VideoPageStage.EMPTY"))
        assertTrue(source.contains("VideoPlay.startPlay(playerView)"))
        // 失败可重试 / 空态挂钩点：stateError、btnRetry、emptyEpisode 在场。
        assertTrue(source.contains("stateError"))
        assertTrue(source.contains("btnRetry"))
        assertTrue(source.contains("emptyEpisode"))
        // 页面底色回落皮肤板 paperBase；播放器底色保持全屏黑底，不另换。
        assertTrue(source.contains("paperBase"))
        assertFalse(source.contains("Color(0x"))
        assertFalse(source.contains("androidx.compose.material3"))
    }

    @Test
    fun `remote book page keeps import list with empty message and refresh progress`() {
        val source = File(repositoryRoot, REMOTE_PATH).readText()
        // 标题来源：既有 string remote_book。
        assertTrue(source.contains("R.string.remote_book"))
        // 正文大件保留：导入列表 RecyclerView 由 Activity 持有，导入队列 / 文件解析未动。
        assertTrue(source.contains("recyclerView"))
        // 壳已接线：attachToolPageShell 挂载壳；正文 recyclerView 仍是旧 View。
        assertTrue(source.contains("attachToolPageShell"))
        assertTrue(source.contains("ToolPageShell"))
        // 三档真实可达：加载 / 失败可重试（upPath 回调）/ 空态均有触发点。
        assertTrue(source.contains("ToolPageState.Loading"))
        assertTrue(source.contains("ToolPageState.Error"))
        assertTrue(source.contains("ToolPageState.Empty"))
        assertTrue(source.contains("onRetry = { upPath() }"))
        // 空态文案 + 加载进度挂钩点在场。
        assertTrue(source.contains("tvEmptyMsg"))
        assertTrue(source.contains("refreshProgressBar"))
        assertFalse(source.contains("Color(0x"))
        assertFalse(source.contains("androidx.compose.material3"))
    }

    private val repositoryRoot: File by lazy {
        val userDir = requireNotNull(System.getProperty("user.dir"))
        generateSequence(File(userDir)) { it.parentFile }
            .first { File(it, "app/src/main").isDirectory }
    }

    private companion object {
        const val WEBVIEW_PATH =
            "app/src/main/java/io/legado/app/ui/browser/WebViewActivity.kt"
        const val CODE_EDIT_PATH =
            "app/src/main/java/io/legado/app/ui/code/CodeEditActivity.kt"
        const val CODE_EDIT_LAYOUT_PATH =
            "app/src/main/res/layout/activity_code_edit.xml"
        const val VIDEO_PATH =
            "app/src/main/java/io/legado/app/ui/video/VideoPlayerActivity.kt"
        const val REMOTE_PATH =
            "app/src/main/java/io/legado/app/ui/book/import/remote/RemoteBookActivity.kt"
    }
}
