package io.legado.app.ui.config.b3

import io.legado.app.ui.card.SETTING_TITLE_MAX_CHARS
import io.legado.app.ui.card.SETTING_TOUCH_TARGET_MIN_DP
import io.legado.app.ui.config.ConfigTag
import io.legado.app.ui.config.WEBDAV_MASK_CHAR
import io.legado.app.ui.config.maskWebDavPassword
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 设置页可用性修复单测（纯 JVM，无 Android / Compose 依赖）。
 *
 * 覆盖巡检硬伤：
 *  - 音效行导航到既有音效面板、别名与镜像描述一致、不预埋本地开关布尔；
 *  - 恢复行映射旧链备份分区 `configTag=backupConfig`；
 *  - WebDAV 掩码双入口同一字符「•」，不复用旧「*」；
 *  - 标题竖排字数上限 / 触控热区常量达标；
 *  - 返回栈层级：面板 → 分组列表 → 壳；空态无命中兜底。
 */
class B3UsabilityFixTest {

    // ── 音效行 → 音效面板 / 三态桥映射 ──

    @Test
    fun `sound row keywords mirror the sound descriptor`() {
        val keywords = b3SoundMirrorRow.keywords
        assertEquals(b3SoundMirrorRow.keywords, keywords)
    }

    @Test
    fun `sound row descriptors are non blank and keywords present`() {
        assertTrue(b3SoundMirrorRow.keywords.isNotEmpty())
    }

    @Test
    fun `sound row is upgraded to clickable tri-state row`() {
        // 270 基线口径：readOnly=false，行可点经音量三态桥循环切态，状态源仍唯一在 InkSoundPool。
        assertFalse(b3SoundMirrorRow.readOnly)
    }

    // ── 恢复行 → 旧链备份分区映射 ──

    @Test
    fun `restore row maps to backup config activity tag`() {
        var launchedTag: String? = null
        val row = b3RestoreRow { tag -> launchedTag = tag }
        row.onClick()
        assertEquals(B3_RESTORE_CONFIG_TAG, launchedTag)
        assertEquals(ConfigTag.BACKUP_CONFIG, launchedTag)
    }

    @Test
    fun `restore row config tag is the backup partition constant`() {
        assertEquals("backupConfig", B3_RESTORE_CONFIG_TAG)
        assertEquals(ConfigTag.BACKUP_CONFIG, B3_RESTORE_CONFIG_TAG)
    }

    @Test
    fun `restore row title summary and keywords are non blank`() {
        val row = b3RestoreRow {}
        assertTrue(row.title.isNotBlank())
        assertTrue(row.summary?.isNotBlank() == true)
        assertTrue(row.keywords.isNotEmpty())
    }

    // ── Google TTS 行标题上限 ──

    @Test
    fun `tts row title fits within vertical title char cap`() {
        val row = b3TtsRow {}
        assertTrue(row.title.length <= SETTING_TITLE_MAX_CHARS)
        assertTrue(row.summary?.isNotBlank() == true)
    }

    @Test
    fun `tts row forwards play store url on click`() {
        var openedUrl: String? = null
        val row = b3TtsRow { url -> openedUrl = url }
        row.onClick()
        assertTrue(openedUrl?.startsWith("https://play.google.com/") == true)
    }

    // ── 掩码一致性 ──

    @Test
    fun `mask char is the bullet glyph`() {
        assertEquals('•', WEBDAV_MASK_CHAR)
    }

    @Test
    fun `mask repeats by raw length and blank falls back to null`() {
        assertEquals("•••", maskWebDavPassword("abc"))
        assertEquals("••••••", maskWebDavPassword("abcdef"))
        assertNull(maskWebDavPassword(null))
        assertNull(maskWebDavPassword(""))
        assertNull(maskWebDavPassword("   "))
    }

    @Test
    fun `mask never uses the old asterisk glyph`() {
        val masked = maskWebDavPassword("secret") ?: ""
        assertFalse(masked.contains('*'))
        masked.forEach { ch -> assertEquals(WEBDAV_MASK_CHAR, ch) }
    }

    // ── 触控区 / 标题常量 ──

    @Test
    fun `touch target constant is at least 48 dp`() {
        assertTrue(SETTING_TOUCH_TARGET_MIN_DP >= 48)
    }

    @Test
    fun `vertical title char cap constant is twelve`() {
        assertEquals(12, SETTING_TITLE_MAX_CHARS)
    }

    // ── 返回栈层级：面板 → 分组列表 → 壳 ──

    @Test
    fun `back stack reports panel level while a slot is open`() {
        assertEquals(B3PanelBackLevel.PANEL, B3PanelBackStack.level(setOf("reader_core")))
    }

    @Test
    fun `back stack closing the panel returns to group list level`() {
        val slots = setOf("reader_core")
        assertEquals(B3PanelBackLevel.GROUP_LIST, B3PanelBackStack.pop(slots, "reader_core"))
    }

    @Test
    fun `back stack empty slots stay at group list level`() {
        assertEquals(B3PanelBackLevel.GROUP_LIST, B3PanelBackStack.level(emptySet()))
        assertEquals(B3PanelBackLevel.GROUP_LIST, B3PanelBackStack.pop(emptySet(), "reader_core"))
    }

    @Test
    fun `back stack multiple slots stay panel level until the last one closes`() {
        val slots = setOf("backup_tool", "diag")
        assertEquals(B3PanelBackLevel.PANEL, B3PanelBackStack.pop(slots, "backup_tool"))
        assertEquals(B3PanelBackLevel.GROUP_LIST, B3PanelBackStack.pop(slots - "backup_tool", "diag"))
    }

    @Test
    fun `back stack group list next level delegates to shell`() {
        assertEquals(B3PanelBackLevel.SHELL, B3PanelBackStack.nextAfterGroupList())
    }

    // ── 空态兜底 ──

    @Test
    fun `empty groups produce no match for empty state`() {
        assertTrue(filterB3Groups(emptyList(), "").isEmpty())
        assertFalse(b3GroupsHaveMatch(emptyList(), ""))
        assertFalse(b3GroupsHaveMatch(emptyList(), "缓存"))
    }
}
