package io.legado.app.audio.sfx

import io.legado.app.audio.SfxAssetKeys
import io.legado.app.audio.SfxAssetRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [SfxAssetMapping] 资源槽位映射单测（纯 JVM）。
 *
 * 把守口径：十二可播键逐个有槽位登记；资产落档后 bound 恒 true（fileName 已回填）；
 * 两项静音键不入槽位表；未知键返回 null。
 */
class SfxAssetMappingTest {

    @Test
    fun `十二可播键槽位描述与注册表可播键对齐`() {
        val descriptors = SfxAssetMapping.playableDescriptors()
        assertEquals(12, descriptors.size)
        assertEquals(
            SfxAssetKeys.PLAYABLE,
            descriptors.map { it.assetKey },
        )
        assertEquals(
            SfxAssetRegistry.ALL.filterNot { it.silent }.map { it.assetKey },
            descriptors.map { it.assetKey },
        )
    }

    @Test
    fun `可播键槽位名非空且资产已落档`() {
        SfxAssetMapping.playableDescriptors().forEach { descriptor ->
            assertTrue(descriptor.rawSlotName != null)
            // 12 段随包资产（res/raw/ink_*.ogg）已落档，fileName 非空 → bound 必须为 true。
            assertTrue("可播键必须已绑定资产: ${descriptor.assetKey}", descriptor.bound)
        }
    }

    @Test
    fun `静音键有登记条目但不挂槽位且未绑定`() {
        SfxAssetKeys.SILENT.forEach { silentKey ->
            val descriptor = SfxAssetMapping.descriptorFor(silentKey)
            assertTrue(descriptor != null)
            assertNull(descriptor?.rawSlotName)
            assertFalse(descriptor?.bound ?: true)
        }
    }

    @Test
    fun `未知键返回空描述`() {
        assertNull(SfxAssetMapping.descriptorFor("sfx.not_registered_key"))
    }

    @Test
    fun `槽位名反查键位可往返`() {
        val descriptor = SfxAssetMapping.descriptorFor(SfxAssetKeys.SFX_TAP_BUTTON)
        val slot = descriptor?.rawSlotName ?: ""
        assertEquals("ink_tap", slot)
        assertEquals(SfxAssetKeys.SFX_TAP_BUTTON, SfxAssetMapping.keyForSlot(slot))
    }

    @Test
    fun `未登记槽位名反查为空`() {
        assertNull(SfxAssetMapping.keyForSlot("ink_not_registered"))
    }
}
