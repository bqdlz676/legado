package io.legado.app.help.audio.sound

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 资产缺失降级单测（纯 JVM）：缺失显式标 [SoundAssetStatus.MISSING]，不抛异常；
 * 无声项恒为 [SoundAssetStatus.SILENT]，不计入缺失清单。
 */
class SoundAssetStatusTest {

    private val presentAll = SoundAssetResolver { true }
    private val missingAll = SoundAssetResolver { false }

    private fun entry(key: String): SoundRegistryEntry =
        checkNotNull(SoundRegistry.entry(key))

    @Test
    fun presentWhenResolverFindsResource() {
        assertEquals(
            SoundAssetStatus.PRESENT,
            SoundRegistry.resolveStatus(entry("tap_button"), presentAll),
        )
    }

    @Test
    fun missingWhenResolverFindsNothing() {
        assertEquals(
            SoundAssetStatus.MISSING,
            SoundRegistry.resolveStatus(entry("tap_button"), missingAll),
        )
    }

    @Test
    fun silentEntryIsNeverMissingEvenWithoutResource() {
        assertEquals(
            SoundAssetStatus.SILENT,
            SoundRegistry.resolveStatus(entry("bubble_dismiss"), missingAll),
        )
        assertEquals(
            SoundAssetStatus.SILENT,
            SoundRegistry.resolveStatus(entry("magnifier_hide"), missingAll),
        )
    }

    @Test
    fun missingListExcludesSilentAndPresent() {
        val missing = SoundRegistry.missingEntries(missingAll).map { it.eventKey }.toSet()
        assertEquals(
            setOf(
                "tap_button", "page_turn", "bubble_ink", "sheet_open", "sheet_close",
                "magnifier", "tab_switch", "success", "error", "delete",
                "battle_clash", "river_cross",
            ),
            missing,
        )
        assertTrue("无声项不计入缺失", "bubble_dismiss" !in missing)
        assertTrue("无声项不计入缺失", "magnifier_hide" !in missing)
    }

    @Test
    fun missingListEmptyWhenAllAssetsPresent() {
        assertTrue(SoundRegistry.missingEntries(presentAll).isEmpty())
    }
}
