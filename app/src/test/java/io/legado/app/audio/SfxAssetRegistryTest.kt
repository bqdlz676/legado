package io.legado.app.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [SfxAssetRegistry] 纯 JVM 单测（T-07）。
 *
 * 把守口径：
 * ① `entryFor` 命中登记键时返回 `ALL` 里的同一实例（派生缓存不是第二份数据）；
 * ② 未知键返回 null；
 * ③ `ALL` 键位互不重复（重复键会让 `associateBy` 静默塌成一条，属索引改造引入的真实风险）；
 * ④ 两项静音键 `silent == true`，且不出现在可播集；
 * ⑤ 可播条目数与 `res/raw/` 下随包 `ink_*.ogg` 实计个数一致（12 段）。
 *
 * 不依赖 Android、不读文件系统、不 sleep；条目数与文件名单均由源码与 res/raw/ 实计得出。
 */
class SfxAssetRegistryTest {

    /** res/raw/ 下 `ls ink_*.ogg` 实计的 12 个随包资产（清点于 2026-12-10）。 */
    private val expectedRawFiles = setOf(
        "ink_battle.ogg",
        "ink_bubble.ogg",
        "ink_delete.ogg",
        "ink_error.ogg",
        "ink_magnifier.ogg",
        "ink_page_turn.ogg",
        "ink_river.ogg",
        "ink_sheet_close.ogg",
        "ink_sheet_open.ogg",
        "ink_success.ogg",
        "ink_tab.ogg",
        "ink_tap.ogg",
    )

    @Test
    fun `entryFor 命中登记键返回 ALL 中的同一实例，索引是派生缓存不复制数据`() {
        SfxAssetRegistry.ALL.forEach { entry ->
            val looked = SfxAssetRegistry.entryFor(entry.assetKey)
            assertNotNull("登记键必须命中: ${entry.assetKey}", looked)
            assertSame("索引必须返回 ALL 里的同一实例: ${entry.assetKey}", entry, looked)
        }
    }

    @Test
    fun `未知键与空键返回 null`() {
        assertNull(SfxAssetRegistry.entryFor("sfx.not_registered_key"))
        assertNull(SfxAssetRegistry.entryFor(""))
    }

    @Test
    fun `ALL 键位互不重复，associateBy 不会静默塌成一条`() {
        val keys = SfxAssetRegistry.ALL.map { it.assetKey }
        keys.forEach { key -> assertTrue("键位不得为空: $key", key.isNotBlank()) }
        assertEquals("重复键会让索引塌成一条", keys.size, keys.toSet().size)
    }

    @Test
    fun `两项静音键 silent 为真且不进入可播集`() {
        val silentEntries = SfxAssetRegistry.ALL.filter { it.silent }
        assertEquals(SfxAssetKeys.SILENT, silentEntries.map { it.assetKey })

        val playableKeys = SfxAssetRegistry.ALL.filterNot { it.silent }.map { it.assetKey }
        silentEntries.forEach { entry ->
            assertTrue("静音键必须标记 silent: ${entry.assetKey}", entry.silent)
            assertFalse("静音键不得出现在可播集: ${entry.assetKey}", entry.assetKey in playableKeys)
            assertNull("静音键按规格不挂音频资产: ${entry.assetKey}", entry.fileName)
        }

        SfxAssetKeys.SILENT.forEach { key ->
            val entry = SfxAssetRegistry.entryFor(key)
            assertNotNull("静音键必须在注册表内: $key", entry)
            assertTrue("查表结果仍须为静音: $key", entry?.silent == true)
        }
    }

    @Test
    fun `可播条目数与随包 ink_*.ogg 资产一一对应共十二段`() {
        val playable = SfxAssetRegistry.ALL.filterNot { it.silent }
        assertEquals("res/raw/ 实计 12 个 ink_*.ogg", expectedRawFiles.size, playable.size)

        playable.forEach { entry ->
            val name = entry.fileName
            assertNotNull("可播条目必须落档文件名: ${entry.assetKey}", name)
            assertTrue(
                "落档文件名必须为 ink_*.ogg: $name",
                name != null && name.startsWith("ink_") && name.endsWith(".ogg"),
            )
        }

        val names = playable.mapNotNull { it.fileName }
        assertEquals("12 个落档文件名不得重复", playable.size, names.toSet().size)
        assertEquals("落档文件名集合必须与 res/raw/ 实计资产一致", expectedRawFiles, names.toSet())
    }
}
