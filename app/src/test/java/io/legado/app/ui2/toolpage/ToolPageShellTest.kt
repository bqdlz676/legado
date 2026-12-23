package io.legado.app.ui2.toolpage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 工具页壳契约测试（源码级断言）：
 * - 三档 + 就绪态机分类优先级（失败 > 加载 > 空态 > 就绪）；
 * - 顶栏 / 浮层取皮肤板与组件令牌，屏内无裸 hex、无 Material 固定色；
 * - 壳不持有正文大件生命周期，正文由各页保留 View 经 body 槽承接。
 */
class ToolPageShellTest {

    @Test
    fun `classify prioritizes error then loading then empty then ready`() {
        // 失败优先：即便同时在加载，也显失败可重试档。
        assertEquals(ToolPageState.Error, ToolPageState.classify(loading = true, hasError = true, empty = false))
        // 加载中：无错误、有加载信号。
        assertEquals(ToolPageState.Loading, ToolPageState.classify(loading = true, hasError = false, empty = false))
        // 空态：不在加载、无错误、列表为空。
        assertEquals(ToolPageState.Empty, ToolPageState.classify(loading = false, hasError = false, empty = true))
        // 就绪：无错误、不在加载、有内容。
        assertEquals(ToolPageState.Ready, ToolPageState.classify(loading = false, hasError = false, empty = false))
    }

    @Test
    fun `chrome colors come from skin palette and component tokens without hex`() {
        val source = File(repositoryRoot, SHELL_PATH).readText()
        // 壳正文区透明，不替旧正文 View 铺底色；纸底由各页落到旧根 View（见四页契约断言）。
        // 顶栏 / 浮层全部复用组件库令牌件，不造色值。
        assertTrue(source.contains("InkTitleBar"))
        assertTrue(source.contains("InkDynamicSlot"))
        assertTrue(source.contains("InkEmptyState"))
        // 禁裸 hex：不允许 Color(0x...) 字面量。
        assertFalse(source.contains("Color(0x"))
        // 禁 Material 固定色 / MaterialTheme。
        assertFalse(source.contains("MaterialTheme"))
        assertFalse(source.contains("androidx.compose.material3"))
    }

    private val repositoryRoot: File by lazy {
        val userDir = requireNotNull(System.getProperty("user.dir"))
        generateSequence(File(userDir)) { it.parentFile }
            .first { File(it, "app/src/main").isDirectory }
    }

    private companion object {
        const val SHELL_PATH =
            "app/src/main/java/io/legado/app/ui2/toolpage/ToolPageShell.kt"
    }
}
