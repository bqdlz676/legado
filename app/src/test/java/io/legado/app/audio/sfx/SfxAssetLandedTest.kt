package io.legado.app.audio.sfx

import io.legado.app.audio.SfxAssetRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * D27 音效资产落档守护（纯 JVM）。
 *
 * 把守口径：12 个可播条目必须真有随包资产（fileName 落档成 `ink_*.ogg`，与
 * `SfxAssetMapping` 槽位名一一对应，且 12 个文件名互不重复）；两项静音条目
 * 按规格本就没有音频，fileName 必须为 null —— 这不是"缺资产"。
 *
 * 对应资产文件：`app/src/main/res/raw/ink_*.ogg`（12 段，合计 45.5 KiB，
 * 生成脚本 `patch2xx-音效可听/repro/gen_sfx.py`）。
 */
class SfxAssetLandedTest {

    @Test
    fun `十二可播条目均落档，文件名与槽位名一一对应`() {
        val playable = SfxAssetRegistry.ALL.filterNot { it.silent }
        assertEquals(12, playable.size)

        playable.forEach { entry ->
            val slot = SfxAssetMapping.descriptorFor(entry.assetKey)?.rawSlotName
            assertTrue("槽位名未登记: ${entry.assetKey}", slot != null)
            assertEquals("落档文件名必须与槽位同名: ${entry.assetKey}", "$slot.ogg", entry.fileName)
            assertTrue("落档条目必须 bound: ${entry.assetKey}", SfxAssetMapping.descriptorFor(entry.assetKey)?.bound == true)
        }

        val names = playable.map { it.fileName }
        assertEquals("12 个落档文件名不得重复", 12, names.toSet().size)
    }

    @Test
    fun `两项静音条目按规格不挂资产`() {
        val silent = SfxAssetRegistry.ALL.filter { it.silent }
        assertEquals(2, silent.size)
        silent.forEach { entry ->
            assertNull("静音项不得挂音频: ${entry.assetKey}", entry.fileName)
            assertNull("静音项不入槽位表: ${entry.assetKey}", SfxAssetMapping.descriptorFor(entry.assetKey)?.rawSlotName)
        }
    }
}
