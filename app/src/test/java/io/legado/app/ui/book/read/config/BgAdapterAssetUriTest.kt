package io.legado.app.ui.book.read.config

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 背景图条目契约（旧 `BgAdapter.kt` 已随阅读配置 Compose 化删除，断言搬迁到新落点）。
 *
 * 旧 BgAdapter 是 RecyclerView 条目适配器：预览缩略图走 Glide 仓内 asset URI，条目名去扩展名，
 * 点选经 `setCurBg(1, ...)` 落库并发 `UP_CONFIG` 刷新。新实现分层：
 *  - 纯展示面板 [BgTextConfigPanel]：只收 `bgImages` 快照与 `onSelectBgImage` 回调，不持 Context /
 *    SP / DAO / 位图；
 *  - 宿主 [BgTextConfigDialog]：列出 `assets/bg` 条目，点选写 `durConfig.setCurBg(1, name)` 并刷新；
 *  - 落库 / 解码链 [ReadBookConfig]：bgType 1 走 `decodeAssetsBitmap` 仓内 asset 通道。
 *
 * 断言意图逐条对齐旧适配器：预览走 asset 通道、预览面不碰 asset 字节 / 不持 java.io.File、
 * 条目名渲染、点选落库与刷新事件。
 */
class BgAdapterAssetUriTest {

    @Test
    fun `background previews resolve from the asset channel without reading bytes on the preview surface`() {
        val panel = readProjectFile(
            "src/main/java/io/legado/app/ui/book/read/config/BgTextConfigPanel.kt"
        )
        val host = readProjectFile(
            "src/main/java/io/legado/app/ui/book/read/config/BgTextConfigDialog.kt"
        )
        val config = readProjectFile(
            "src/main/java/io/legado/app/help/config/ReadBookConfig.kt"
        )

        // 旧：预览条目以 `file:///android_asset/bg/<item>` 交 Glide 加载；
        // 新：bgType 1 背景在落库配置侧经仓内 asset 路径解码，asset 通道仍由预设 asset 目录承接。
        assertTrue(config.contains("\"bg\" + File.separator + curBgStr"))
        assertTrue(config.contains("decodeAssetsBitmap(appCtx, path, width, height)"))
        assertTrue(host.contains("assets.list(\"bg\")"))

        // 旧：适配器预览面不打开 asset 流、不读字节、不引 java.io.File（字节解码交由后台通道）。
        // 新：纯展示面板同样不得出现 asset 流 / 字节读取 / java.io.File 触点。
        assertFalse(panel.contains("assets.open("))
        assertFalse(panel.contains(".readBytes()"))
        assertFalse(panel.contains("java.io.File"))
        assertFalse(panel.contains("decodeAssetsBitmap"))
    }

    @Test
    fun `background names and selection behavior remain unchanged`() {
        val panel = readProjectFile(
            "src/main/java/io/legado/app/ui/book/read/config/BgTextConfigPanel.kt"
        )
        val host = readProjectFile(
            "src/main/java/io/legado/app/ui/book/read/config/BgTextConfigDialog.kt"
        )

        // 旧：条目名渲染到名称视图；新：面板渲染条目快照 label。
        assertTrue(panel.contains("image.label"))
        assertTrue(panel.contains("state.bgImages"))

        // 旧：点选 asset 条目写 `ReadBookConfig.durConfig.setCurBg(1, it)` 并刷新配置项 1。
        assertTrue(host.contains("ReadBookConfig.durConfig.setCurBg(1, name)"))
        assertTrue(host.contains("postEvent(EventBus.UP_CONFIG, arrayListOf(1))"))
    }

    private fun readProjectFile(pathInApp: String): String {
        val file = sequenceOf(File(pathInApp), File("app/$pathInApp"))
            .firstOrNull(File::isFile)
        requireNotNull(file) { "Project file not found: $pathInApp" }
        return file.readText()
    }
}
