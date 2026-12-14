package io.legado.app.ui.book.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Document
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * 音频播放页 Compose 装配契约（旧 View 九页第一页样板）。
 *
 * 旧 XML 布局已随 Compose 壳退役；本件承接两类断言：
 * 1. 屏状态机三档（空态 / 加载态 / 无播放态）+ 就绪态，纯 JVM 解析 [resolveAudioPlayStage]；
 * 2. 旧控件清点清单逐条落槽：[AudioPlayControls.inventory] 条数与旧 id 集合对账。
 */
class AudioPlayLayoutTest {

    @Test
    fun stateMachineResolvesEmptyLoadingIdleReady() {
        // 加载态优先：不论有无书，正在加载都出 LOADING。
        assertEquals(
            AudioPlayStage.LOADING,
            resolveAudioPlayStage(hasBook = true, chapterCount = 8, loading = true, active = true),
        )
        // 空态：无书 / 无章节。
        assertEquals(
            AudioPlayStage.EMPTY,
            resolveAudioPlayStage(hasBook = false, chapterCount = 0, loading = false, active = false),
        )
        assertEquals(
            AudioPlayStage.EMPTY,
            resolveAudioPlayStage(hasBook = true, chapterCount = 0, loading = false, active = false),
        )
        // 无播放态：有书但会话停止。
        assertEquals(
            AudioPlayStage.IDLE,
            resolveAudioPlayStage(hasBook = true, chapterCount = 8, loading = false, active = false),
        )
        // 就绪态：会话活动。
        assertEquals(
            AudioPlayStage.READY,
            resolveAudioPlayStage(hasBook = true, chapterCount = 8, loading = false, active = true),
        )
    }

    @Test
    fun inventoryCoversEveryLegacyControl() {
        val legacyIds = AudioPlayControls.inventory.map { it.legacyId }

        // 20 个页面控件 + 11 个菜单动作。
        assertEquals(31, legacyIds.size)
        assertEquals(legacyIds.size, legacyIds.distinct().size)

        val requiredSurface = listOf(
            "iv_bg", "vw_bg", "title_bar", "tv_timer", "tv_speed", "iv_cover",
            "lyricViewX", "tv_sub_title", "tv_chapter_index", "tv_dur_time",
            "player_progress", "tv_all_time", "iv_timer", "iv_speed_control",
            "iv_skip_previous", "fab_play_stop", "progress_loading",
            "iv_skip_next", "iv_play_mode", "iv_chapter",
        )
        val requiredMenu = listOf(
            "menu_custom_btn", "menu_change_source", "menu_login", "menu_wake_lock",
            "menu_copy_audio_url", "menu_audio_cache_folder", "menu_audio_cache_range",
            "menu_clear_current_audio_cache", "menu_edit_source", "menu_skip_credits",
            "menu_log",
        )
        requiredSurface.forEach { assertTrue("缺少页面控件 $it", it in legacyIds) }
        requiredMenu.forEach { assertTrue("缺少菜单动作 $it", it in legacyIds) }
    }

    @Test
    fun playIconsKeepVectorTokenFill() {
        // 向量填色仍走 token（纸白），不允许写死 #FFFFFFFF；与旧页图标口径一致。
        assertEquals("@color/ink_bg_page", vectorFillColor("ic_play_24dp.xml"))
        assertEquals("@color/ink_bg_page", vectorFillColor("ic_pause_24dp.xml"))
    }

    @Test
    fun screenSourceUsesSkinTokensOnly() {
        val screen = projectFile(
            "src/main/java/io/legado/app/ui/book/audio/AudioPlayScreen.kt"
        ).readText()

        assertTrue("画面必须取 LocalSkin 色板", screen.contains("LocalSkin.current.palette"))
        assertTrue("画面必须取 ComponentTokens", screen.contains("ComponentTokens."))
        assertFalse("不许引入 MaterialTheme / M3", screen.contains("androidx.compose.material3"))
        assertFalse("画面层不许内联 hex 字面量", Regex("#[0-9A-Fa-f]{6,8}").containsMatchIn(screen))
    }

    private fun vectorFillColor(fileName: String): String {
        val document = parseProjectXml("src/main/res/drawable/$fileName")
        val path = document.getElementsByTagName("path").item(0) as Element
        return path.getAttributeNS(androidNamespace, "fillColor")
    }

    private fun parseProjectXml(pathInApp: String): Document {
        val file = listOf(File(pathInApp), File("app/$pathInApp"))
            .firstOrNull { it.isFile }
            ?: error("Missing project file: $pathInApp")
        return DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
        }.newDocumentBuilder().parse(file)
    }

    private fun projectFile(pathInApp: String): File {
        return listOf(File(pathInApp), File("app/$pathInApp"))
            .firstOrNull { it.isFile }
            ?: error("Missing project file: $pathInApp")
    }

    private companion object {
        const val androidNamespace = "http://schemas.android.com/apk/res/android"
    }
}
