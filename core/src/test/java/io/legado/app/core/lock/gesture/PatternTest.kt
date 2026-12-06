package io.legado.app.core.lock.gesture

import io.legado.app.core.lock.gesture.pattern.PatternPoint
import io.legado.app.core.lock.gesture.pattern.PatternValidator
import io.legado.app.core.lock.gesture.pattern.PatternVerdict
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [PatternValidator] 九点手势点序校验单测（纯 JVM，无时钟 / 无随机）。
 *
 * 断言回源生产件规则：合法强手势、不足 4 点判弱并留因、空序列非法、非相邻重复非法、
 * 跨点中间点须先选中（横 / 竖 / 对角）、越界钳制留痕、相邻重复折叠、确定性、
 * 几何助手与钳制助手边界。每条命名带规则口径，非法态断言理由非空白。
 */
class PatternTest {

    private fun validate(raw: List<Int>): PatternVerdict = PatternValidator.validate(raw)

    @Test
    fun `合法强手势：1→2→3→6→9 判强且回显序列`() {
        val v = validate(listOf(1, 2, 3, 6, 9))
        assertTrue(v is PatternVerdict.Valid)
        val valid = v as PatternVerdict.Valid
        assertEquals(PatternVerdict.Strength.STRONG, valid.strength)
        assertEquals(listOf(1, 2, 3, 6, 9), valid.dots)
    }

    @Test
    fun `不足 4 点判弱：1→2→3 合法但弱，留弱因`() {
        // 红点：短手势被当非法拒绝，Valid 分支不命中即红；弱因必须非空可回源。
        val v = validate(listOf(1, 2, 3))
        assertTrue(v is PatternVerdict.Valid)
        val valid = v as PatternVerdict.Valid
        assertEquals(PatternVerdict.Strength.WEAK, valid.strength)
        assertNotNull(valid.weakReason)
        assertTrue(valid.reason.contains("弱"))
    }

    @Test
    fun `空序列：非法结论且理由非空白`() {
        val v = validate(emptyList())
        assertTrue(v is PatternVerdict.Invalid)
        assertTrue(v.reason.isNotBlank())
    }

    @Test
    fun `非相邻重复点：1→2→1 非法`() {
        // 红点：回点被放行，Invalid 不命中即红。
        val v = validate(listOf(1, 2, 1))
        assertTrue(v is PatternVerdict.Invalid)
    }

    @Test
    fun `横向跨点未过中间点：1→3 非法并点名中间点 2`() {
        val v = validate(listOf(1, 3))
        assertTrue(v is PatternVerdict.Invalid)
        assertTrue(v.reason.contains("2"))
    }

    @Test
    fun `先过中点再跨点：1→2→3 合法`() {
        val v = validate(listOf(1, 2, 3))
        assertTrue(v is PatternVerdict.Valid)
    }

    @Test
    fun `对角跨点：1→9 未过 5 非法；1→5→9 合法`() {
        val direct = validate(listOf(1, 9))
        assertTrue(direct is PatternVerdict.Invalid)
        val viaCenter = validate(listOf(1, 5, 9))
        assertTrue(viaCenter is PatternVerdict.Valid)
    }

    @Test
    fun `越界钳制：0 钳到 1、99 钳到 9，钳制留痕 2 次`() {
        val v = validate(listOf(0, 2, 3, 6, 99))
        assertTrue(v is PatternVerdict.Valid)
        val valid = v as PatternVerdict.Valid
        assertEquals(2, valid.clampedCount)
        assertEquals(listOf(1, 2, 3, 6, 9), valid.dots)
    }

    @Test
    fun `相邻重复折叠：1→1→2→3→4 折叠 1 次，序列归并为 1,2,3,4`() {
        val v = validate(listOf(1, 1, 2, 3, 4))
        assertTrue(v is PatternVerdict.Valid)
        val valid = v as PatternVerdict.Valid
        assertEquals(1, valid.collapsedCount)
        assertEquals(listOf(1, 2, 3, 4), valid.dots)
    }

    @Test
    fun `竖向跨点：1→7 未过 4 非法；1→4→7 合法`() {
        val direct = validate(listOf(1, 7))
        assertTrue(direct is PatternVerdict.Invalid)
        val viaMiddle = validate(listOf(1, 4, 7))
        assertTrue(viaMiddle is PatternVerdict.Valid)
    }

    @Test
    fun `中段回点：1→2→3→2 非法`() {
        val v = validate(listOf(1, 2, 3, 2))
        assertTrue(v is PatternVerdict.Invalid)
    }

    @Test
    fun `确定性：同输入两次结论类型与序列逐项相等`() {
        val first = validate(listOf(1, 4, 7, 8, 9))
        val second = validate(listOf(1, 4, 7, 8, 9))
        assertEquals(first::class, second::class)
        assertEquals((first as PatternVerdict.Valid).dots, (second as PatternVerdict.Valid).dots)
    }

    @Test
    fun `中点助手：1→3 中点 2，1→9 中点 5，相邻 1→2 无中点`() {
        assertEquals(2, PatternPoint.middleBetween(1, 3))
        assertEquals(5, PatternPoint.middleBetween(1, 9))
        assertEquals(null, PatternPoint.middleBetween(1, 2))
    }

    @Test
    fun `钳制助手：-3 归 1，12 归 9`() {
        assertEquals(1, PatternPoint.clamp(-3))
        assertEquals(9, PatternPoint.clamp(12))
    }
}
