package io.legado.app.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * AUDIO-SFX-01 声音事件键位注册表测试。
 * 断言：收藏成功 / 点击星宿事件键已登记进可播表；静音键不进可播表；全表计数一致；缺资产静默 no-op 口径。
 * 纯 JVM。
 */
class SfxAssetKeysTest {

    @Test
    fun `favorite and star click are playable`() {
        assertTrue(SfxAssetKeys.PLAYABLE.contains(SfxAssetKeys.SFX_FAVORITE))
        assertTrue(SfxAssetKeys.PLAYABLE.contains(SfxAssetKeys.SFX_STAR_CLICK))
    }

    @Test
    fun `silent keys are not playable`() {
        SfxAssetKeys.SILENT.forEach { silent ->
            assertFalse(SfxAssetKeys.PLAYABLE.contains(silent))
        }
        assertEquals(2, SfxAssetKeys.SILENT.size)
    }

    @Test
    fun `all table counts match playable plus silent`() {
        assertEquals(SfxAssetKeys.PLAYABLE.size + SfxAssetKeys.SILENT.size, SfxAssetKeys.ALL.size)
        assertEquals(14, SfxAssetKeys.PLAYABLE.size)
        assertEquals(16, SfxAssetKeys.ALL.size)
    }

    @Test
    fun `event keys carry sfx prefix`() {
        assertTrue(SfxAssetKeys.SFX_FAVORITE.startsWith("sfx."))
        assertTrue(SfxAssetKeys.SFX_STAR_CLICK.startsWith("sfx."))
    }
}
