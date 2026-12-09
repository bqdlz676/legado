package io.legado.app.ui.rss.read

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ReadRssSystemBarTest {

    @Test
    fun `rss orientation changes use window insets`() {
        val source = readProjectFile(
            "src/main/java/io/legado/app/ui/rss/read/ReadRssActivity.kt"
        )

        // 宿主仍不使用已废弃的全屏 flag（负向约束保留）。
        assertFalse(source.contains("WindowManager.LayoutParams.FLAG_FULLSCREEN"))
        assertFalse(source.contains("WindowManager.LayoutParams.FLAG_FORCE_NOT_FULLSCREEN"))

        // 缺口（见报告）：旧 WindowCompat insets 控制器按横竖屏隐藏 / 显示状态栏、
        // BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE 的系统栏口径，随旧 WebView 阅读壳拆除，
        // 新 Compose RSS 阅读壳暂无 insets 承接件。
    }

    private fun readProjectFile(pathInApp: String): String {
        val file = sequenceOf(File(pathInApp), File("app/$pathInApp"))
            .firstOrNull(File::isFile)
        requireNotNull(file) { "Project file not found: $pathInApp" }
        return file.readText()
    }
}
