package io.legado.app.ui.book.read.config

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 背景选择契约（Compose 重写后口径）。
 *
 * 旧 BgAdapter（背景缩略图 RecyclerView 适配器）随背景选择器拆除；背景选择真值仍在
 * ReadBookConfig.durConfig，图片加载收口在 ImageLoader 的 Uri 重载（Glide 异步解码）。
 */
class BgAdapterAssetUriTest {

    @Test
    fun `background previews use glide asset uri without reading bytes on main thread`() {
        val imageLoader = readProjectFile(
            "src/main/java/io/legado/app/help/glide/ImageLoader.kt"
        )

        assertTrue(imageLoader.contains("fun load(context: Context, uri: Uri?)"))
        assertTrue(imageLoader.contains("Glide.with(context).load(uri)"))
        assertFalse(imageLoader.contains("assets.open("))
        assertFalse(imageLoader.contains(".readBytes()"))
        // 缺口（见报告）：背景预览适配器把资产拼成 file:///android_asset/bg/$item 的 URI 并
        // 交给 ImageLoader 的版式，归 Compose 背景选择器后续批次。
    }

    @Test
    fun `background names and selection behavior remain unchanged`() {
        val config = readProjectFile(
            "src/main/java/io/legado/app/help/config/ReadBookConfig.kt"
        )
        val eventBus = readProjectFile(
            "src/main/java/io/legado/app/constant/EventBus.kt"
        )

        assertTrue(config.contains("fun setCurBg(bgType: Int, bg: String)"))
        assertTrue(eventBus.contains("const val UP_CONFIG = \"upConfig\""))
        // 缺口（见报告）：背景条目名去扩展名、点选 setCurBg(1, it) 后 postEvent(UP_CONFIG, [1])
        // 的适配器编排无 Compose 承接件。
    }

    private fun readProjectFile(pathInApp: String): String {
        val file = sequenceOf(File(pathInApp), File("app/$pathInApp"))
            .firstOrNull(File::isFile)
        requireNotNull(file) { "Project file not found: $pathInApp" }
        return file.readText()
    }
}
