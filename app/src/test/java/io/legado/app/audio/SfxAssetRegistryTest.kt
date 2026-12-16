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
 * 把守口径（单轨收口后）：
 * ① `entryFor` 命中登记键时返回 `ALL` 里的同一实例（派生缓存不是第二份数据）；
 * ② 未知键 / 空键返回 null；
 * ③ `ALL` 键位互不重复（重复键会让 `associateBy` 静默塌成一条，属索引改造引入的真实风险）；
 * ④ 项数钉死：`PLAYABLE` 12 个、`SILENT` 2 个、注册表 `ALL` 14 行 = 12 可播 + 2 无声；
 * ⑤ 可播条目 `silent == false`、静音条目 `silent == true`，且不出现在可播集；
 * ⑥ 每条可播键经 [SfxAssetRegistry.assetPath] 解析出 `sfx/<suffix>.wav` 形态路径；
 * ⑦ 条目文案里不再残留旧 ogg 轨的文件名 / 槽位名第二套元数据。
 *
 * 不依赖 Android、不读文件系统；磁盘资产存在性由 `SfxAssetLandedTest` 守。
 */
class SfxAssetRegistryTest {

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
    fun `项数钉死：12 可播 + 2 无声 = 注册表 14 行`() {
        assertEquals("可播键必须为 12 个", 12, SfxAssetKeys.PLAYABLE.size)
        assertEquals("无声键必须为 2 个", 2, SfxAssetKeys.SILENT.size)
        assertEquals("注册表登记行必须为 14 行", 14, SfxAssetRegistry.ALL.size)
        assertEquals(
            "PLAYABLE + SILENT 必须与注册表全表键位一致",
            (SfxAssetKeys.PLAYABLE + SfxAssetKeys.SILENT).toSet(),
            SfxAssetRegistry.ALL.map { it.assetKey }.toSet(),
        )
    }

    @Test
    fun `两项静音键 silent 为真且不进入可播集`() {
        val silentEntries = SfxAssetRegistry.ALL.filter { it.silent }
        assertEquals(SfxAssetKeys.SILENT, silentEntries.map { it.assetKey })

        val playableKeys = SfxAssetRegistry.ALL.filterNot { it.silent }.map { it.assetKey }
        assertEquals("可播集必须为 12 个", 12, playableKeys.size)
        assertEquals(SfxAssetKeys.PLAYABLE, playableKeys)

        silentEntries.forEach { entry ->
            assertTrue("静音键必须标记 silent: ${entry.assetKey}", entry.silent)
            assertFalse("静音键不得出现在可播集: ${entry.assetKey}", entry.assetKey in playableKeys)
        }

        SfxAssetKeys.SILENT.forEach { key ->
            val entry = SfxAssetRegistry.entryFor(key)
            assertNotNull("静音键必须在注册表内: $key", entry)
            assertTrue("查表结果仍须为静音: $key", entry?.silent == true)
        }
    }

    @Test
    fun `可播键 assetPath 解析为 sfx 下的 wav 相对路径`() {
        SfxAssetKeys.PLAYABLE.forEach { key ->
            val path = SfxAssetRegistry.assetPath(key)
            assertNotNull("可播键必须解析出资产路径: $key", path)
            assertTrue("路径必须挂在 sfx/ 分量下: $path", path!!.startsWith("sfx/"))
            assertTrue("音效短轨必须走 wav: $path", path.endsWith(".wav"))
            assertFalse("路径不得回退到旧 ogg 轨: $path", path.endsWith(".ogg"))
        }
    }

    @Test
    fun `条目不再残留旧 ogg 轨文件名或 raw 槽位名`() {
        SfxAssetRegistry.ALL.forEach { entry ->
            val blob = listOf(entry.triggerPoint, entry.soundLabel, entry.durationLabel)
                .joinToString("|")
            assertFalse("条目文案不得出现 ink_ 槽位名: ${entry.assetKey}", blob.contains("ink_"))
            assertFalse("条目文案不得出现 .ogg 旧轨后缀: ${entry.assetKey}", blob.contains(".ogg"))
        }
    }
}
