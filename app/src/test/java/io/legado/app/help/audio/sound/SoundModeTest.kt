package io.legado.app.help.audio.sound

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [SoundMode] 三态档位单测（纯 JVM，无 Android 依赖）。
 *
 * 三组断言：
 *  - 值域：恰好 3 个枚举常量，`DEFAULT` 是别名不是第 4 档；
 *  - 循环：三态循环三步回到自身，且与切片-23:36 的顺序一致；
 *  - 解析：未知 / null / 大小写不符回落默认全响（切片-23:40）。
 */
class SoundModeTest {

    @Test
    fun `entries are exactly three`() {
        assertEquals(3, SoundMode.entries.size)
        assertEquals(
            listOf("ALL_ON", "SOUND_ONLY", "MUTED"),
            SoundMode.entries.map { it.name },
        )
    }

    @Test
    fun `default is alias of all_on not a fourth entry`() {
        assertSame(SoundMode.ALL_ON, SoundMode.DEFAULT)
        assertTrue(SoundMode.entries.none { it.name == "DEFAULT" })
    }

    @Test
    fun `next cycles through three states and returns`() {
        assertEquals(SoundMode.SOUND_ONLY, SoundMode.ALL_ON.next())
        assertEquals(SoundMode.MUTED, SoundMode.SOUND_ONLY.next())
        assertEquals(SoundMode.ALL_ON, SoundMode.MUTED.next())
        assertEquals(SoundMode.ALL_ON, SoundMode.ALL_ON.next().next().next())
    }

    @Test
    fun `unknown stored value falls back to default`() {
        assertEquals(SoundMode.DEFAULT, SoundMode.fromStored(null))
        assertEquals(SoundMode.DEFAULT, SoundMode.fromStored(""))
        assertEquals(SoundMode.DEFAULT, SoundMode.fromStored("LOUD"))
        assertEquals(SoundMode.DEFAULT, SoundMode.fromStored("all_on"))
    }

    @Test
    fun `known stored value round trips by name`() {
        SoundMode.entries.forEach {
            assertSame(it, SoundMode.fromStored(it.name))
        }
    }

    @Test
    fun `labels are distinct and non blank`() {
        val labels = SoundMode.entries.map { it.label }
        assertEquals(labels.size, labels.toSet().size)
        assertTrue(labels.all { it.isNotBlank() })
    }
}
