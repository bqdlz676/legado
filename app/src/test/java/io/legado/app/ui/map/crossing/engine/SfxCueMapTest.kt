package io.legado.app.ui.map.crossing.engine

import io.legado.app.audio.SfxAssetKeys
import io.legado.app.ui.map.crossing.engine.SfxCueMap.Cue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [SfxCueMap] 纯映射单测（纯 JVM）。
 * 把守口径：非空输出必须回源到基线 [SfxAssetKeys.PLAYABLE]；未知 / 空输入 null 不抛；
 * 映射确定性；接战 / 终局胜 / 终局负三类有键映射固定；刻意静音语义固定为 null。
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
}
