package io.legado.app.ui.map.crossing.engine

import io.legado.app.audio.SfxAssetKeys
import io.legado.app.audio.SfxAssetRegistry
import io.legado.app.ui.map.crossing.engine.SfxCueMap.Cue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [SfxCueMap] 纯映射单测（纯 JVM）。
 * 把守口径：非空输出必须回源到基线 [SfxAssetKeys.PLAYABLE]；未知 / 空输入 null 不抛；
 * 映射确定性；接战 / 终局胜 / 终局负三类有键映射固定；刻意静音语义固定为 null；
 * 设伏 / 攻城 / 溃散 / 撤退 / 部署五档新语义归并取舍固定，不串档、不新造键。
 */
class SfxCueMapTest {

    @Test
    fun `非空映射全部回源基线 PLAYABLE 且不沾静音键`() {
        Cue.entries.forEach { cue ->
            val key = SfxCueMap.keyFor(cue)
            if (key != null) {
                assertTrue("映射键不在 PLAYABLE: $cue -> $key", SfxAssetKeys.PLAYABLE.contains(key))
                assertFalse("映射键误落静音集: $cue -> $key", SfxAssetKeys.SILENT.contains(key))
            }
        }
    }

    @Test
    fun `未知与空输入返回 null 且不抛异常`() {
        assertNull(SfxCueMap.keyFor(null))
        assertNull(SfxCueMap.keyForLabel(null))
        assertNull(SfxCueMap.keyForLabel(""))
        assertNull(SfxCueMap.keyForLabel("   "))
        assertNull(SfxCueMap.keyForLabel("sfx.not_registered_key"))
    }

    @Test
    fun `同一语义两次查询结果相等（确定性）`() {
        Cue.entries.forEach { cue ->
            assertEquals(SfxCueMap.keyFor(cue), SfxCueMap.keyFor(cue))
        }
    }

    @Test
    fun `接战 终局胜 终局负 三类有键映射固定`() {
        assertEquals(SfxAssetKeys.SFX_BATTLE_CLASH, SfxCueMap.keyFor(Cue.ENGAGE))
        assertEquals(SfxAssetKeys.SFX_SUCCESS, SfxCueMap.keyFor(Cue.VICTORY))
        assertEquals(SfxAssetKeys.SFX_ERROR, SfxCueMap.keyFor(Cue.DEFEAT))
    }

    @Test
    fun `士气降档刻意静音固定为 null`() {
        // 理由：士气降档为渐变弱反馈，12 键内无低烈度氛围键；复用木鱼 / 金石会与界面点击混淆，
        // 故映射层留空，待专用氛围键入库再追加；此断言锁死该取舍，防止后续随手挂键。
        assertNull(SfxCueMap.keyFor(Cue.MORALE_DROP))
        assertNull(SfxCueMap.keyForLabel("morale_drop"))
    }

    @Test
    fun `标签兜底入口与枚举入口同键`() {
        assertEquals(SfxCueMap.keyFor(Cue.ENGAGE), SfxCueMap.keyForLabel("engage"))
        assertEquals(SfxCueMap.keyFor(Cue.DEFEAT), SfxCueMap.keyForLabel("defeat"))
    }

    /** 新增五档枚举名与既有七档互不重名；枚举内也不得出现第二条同名档。 */
    @Test
    fun `新五档枚举名与既有七档互不重复`() {
        val names = Cue.entries.map { it.name }
        assertEquals("枚举名不得重复", names.size, names.toSet().size)
        assertTrue(names.containsAll(listOf("AMBUSH", "ASSAULT", "ROUT", "RETREAT", "DEPLOY")))
    }

    /** 新五档凡有键映射，必须回源 PLAYABLE、不沾静音集，且能解析出 sfx 下 wav 路径。 */
    @Test
    fun `新五档非空映射回源 PLAYABLE 且解析出 wav 路径`() {
        val newCues = listOf(Cue.AMBUSH, Cue.ASSAULT, Cue.ROUT, Cue.RETREAT, Cue.DEPLOY)
        newCues.forEach { cue ->
            val key = SfxCueMap.keyFor(cue)
            if (key != null) {
                assertTrue("映射键不在 PLAYABLE: $cue -> $key", SfxAssetKeys.PLAYABLE.contains(key))
                assertFalse("映射键误落静音集: $cue -> $key", SfxAssetKeys.SILENT.contains(key))
                val path = SfxAssetRegistry.assetPath(key)
                assertNotNull("可播键必须解析出资产路径: $key", path)
                assertTrue("路径必须挂在 sfx 分量下: $path", path!!.startsWith("sfx/"))
                assertTrue("音效短轨必须走 wav: $path", path.endsWith(".wav"))
            }
        }
    }

    /** 五档归并取舍固定：伏击 / 攻城复用交战重鼓，溃散复用损兵爆墨，撤退复用机动水波，部署静音。 */
    @Test
    fun `设伏攻城溃散撤退部署取舍固定`() {
        assertEquals(SfxAssetKeys.SFX_BATTLE_CLASH, SfxCueMap.keyFor(Cue.AMBUSH))
        assertEquals(SfxAssetKeys.SFX_BATTLE_CLASH, SfxCueMap.keyFor(Cue.ASSAULT))
        assertEquals(SfxAssetKeys.SFX_BUBBLE_INK, SfxCueMap.keyFor(Cue.ROUT))
        assertEquals(SfxAssetKeys.SFX_RIVER_CROSS, SfxCueMap.keyFor(Cue.RETREAT))
        assertNull(SfxCueMap.keyFor(Cue.DEPLOY))
    }

    /** 新标签兜底入口与枚举入口同键；既有标签档位不被新档串掉。 */
    @Test
    fun `新标签兜底入口与枚举入口同键不串档`() {
        assertEquals(SfxCueMap.keyFor(Cue.AMBUSH), SfxCueMap.keyForLabel("ambush"))
        assertEquals(SfxCueMap.keyFor(Cue.AMBUSH), SfxCueMap.keyForLabel("trap"))
        assertEquals(SfxCueMap.keyFor(Cue.ASSAULT), SfxCueMap.keyForLabel("siege"))
        assertEquals(SfxCueMap.keyFor(Cue.ROUT), SfxCueMap.keyForLabel("routed"))
        assertEquals(SfxCueMap.keyFor(Cue.RETREAT), SfxCueMap.keyForLabel("retreat"))
        assertEquals(SfxCueMap.keyFor(Cue.DEPLOY), SfxCueMap.keyForLabel("deploy"))
        assertEquals(SfxCueMap.keyFor(Cue.ENGAGE), SfxCueMap.keyForLabel("engage"))
        assertEquals(SfxCueMap.keyFor(Cue.MARCH), SfxCueMap.keyForLabel("advance"))
        assertNull(SfxCueMap.keyForLabel("nonexistent_cue_label"))
    }

    /** 全表登记键位值一律 sfx 前缀且互不重复（本槽未新增常量，前缀口径仍守）。 */
    @Test
    fun `全表键位值前缀 sfx 且互不重复`() {
        val allKeys = SfxAssetKeys.PLAYABLE + SfxAssetKeys.SILENT
        allKeys.forEach { key ->
            assertTrue("键位值必须为 sfx 前缀: $key", key.startsWith("sfx."))
        }
        assertEquals("全表键位不得重复", allKeys.size, allKeys.toSet().size)
        assertEquals("可播计数冻结 14", 14, SfxAssetKeys.PLAYABLE.size)
        assertEquals("静音计数冻结 2", 2, SfxAssetKeys.SILENT.size)
        assertEquals("全表计数冻结 16", 16, allKeys.size)
    }
}
