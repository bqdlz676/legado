package io.legado.app.help.audio.sound

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * D27 音效注册表完整性单测（纯 JVM）。
 *
 * 覆盖：规格表全量行覆盖、key 唯一、可发声条目绑定资产路径 / 无声条目不绑、
 * 每项携带音量 / 优先级 / 可叠加字段、反查往返、无声项集合、资产路径与枚举归宿一致。
 *
 * 项数口径：切片-23:76 口号「13 项」，表内 :15–28 为 14 行（12 键 + 2 无声）；
 * 按锚点 D27 §四裁决说明以表内 14 行为准，「13 项」差异回裁决层确认。
 */
class SoundRegistryTest {

    @Test
    fun registryCoversAllSpecRows() {
        val expectedKeys = setOf(
            "tap_button",
            "page_turn",
            "bubble_ink",
            "bubble_dismiss",
            "sheet_open",
            "sheet_close",
            "magnifier",
            "magnifier_hide",
            "tab_switch",
            "success",
            "error",
            "delete",
            "battle_clash",
            "river_cross",
        )
        assertEquals(expectedKeys, SoundRegistry.entries.map { it.eventKey }.toSet())
        assertEquals(14, SoundRegistry.entries.size)
    }

    @Test
    fun eventKeysAreUnique() {
        val keys = SoundRegistry.entries.map { it.eventKey }
        assertEquals(keys.size, keys.distinct().size)
    }

    @Test
    fun audibleEntriesBindAssetPathAndSilentDoNot() {
        SoundRegistry.entries.forEach { entry ->
            if (entry.silent) {
                assertNull(entry.assetPath)
                assertEquals(0, entry.durationMs)
            } else {
                assertTrue(entry.assetPath?.startsWith("ink_") == true)
            }
        }
    }

    @Test
    fun everyEntryCarriesVolumePriorityStackable() {
        SoundRegistry.entries.forEach { entry ->
            assertTrue(entry.volume in 0f..1f)
            assertTrue(entry.priority >= 1)
        }
        // 已知可叠加 / 不可叠加归宿：翻页与交战重击不与其他流叠加。
        assertEquals(false, SoundRegistry.entry("page_turn")?.stackable)
        assertEquals(false, SoundRegistry.entry("battle_clash")?.stackable)
        assertEquals(true, SoundRegistry.entry("tap_button")?.stackable)
    }

    @Test
    fun entryLookupRoundTrip() {
        SoundRegistry.entries.forEach { entry ->
            assertEquals(entry, SoundRegistry.entry(entry.eventKey))
        }
        assertNull(SoundRegistry.entry("not_registered_event"))
    }

    @Test
    fun silentEntriesAreBubbleDismissAndMagnifierHide() {
        assertEquals(
            setOf("bubble_dismiss", "magnifier_hide"),
            SoundRegistry.silentEntries().map { it.eventKey }.toSet(),
        )
    }

    @Test
    fun assetPathMatchesEffectRawResourceName() {
        SoundEffect.entries.forEach { effect ->
            assertEquals(
                effect.rawResourceName,
                SoundRegistry.entry(effect.eventKey)?.assetPath,
            )
        }
    }
}
