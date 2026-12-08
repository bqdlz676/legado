package io.legado.app.core.host.lipchipblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 六种兜底宿主单测：覆盖六类场景对象确定性、字段零值、分发一致性、空态统计与幂等。
 */
class LipChipBlankHostTest {

    @Test
    fun `空洗身返回确定对象与对应错误码`() {
        val blank = LipChipBlankHost.emptyBody()
        assertEquals(BlankCase.EMPTY_BODY, blank.caseCode)
        assertEquals(BlankErrorCode.EMPTY_BODY, blank.errorCode)
        assertTrue(blank.note.isNotBlank())
    }

    @Test
    fun `零口径兜底对象派生量为零`() {
        val blank = LipChipBlankHost.zeroMouth()
        assertEquals(0.0, blank.capacityMl, 1e-9)
        assertEquals(0, blank.brushCount)
        assertEquals(0.0, blank.rimSlope, 1e-9)
    }

    @Test
    fun `负洗深留痕负值`() {
        val blank = LipChipBlankHost.negativeDepth()
        assertTrue(blank.depth < 0.0)
        assertEquals(BlankErrorCode.NEGATIVE_DEPTH, blank.errorCode)
    }

    @Test
    fun `全 NaN 清洗为零值字段`() {
        val blank = LipChipBlankHost.allNaN()
        assertEquals(0.0, blank.mouth, 1e-9)
        assertEquals(0.0, blank.depth, 1e-9)
        assertEquals(0.0, blank.belly, 1e-9)
        assertEquals(BlankErrorCode.ALL_NAN, blank.errorCode)
    }

    @Test
    fun `极巨兜底标记超上限`() {
        val blank = LipChipBlankHost.oversize()
        assertTrue(blank.mouth > BlankSpec.MOUTH_MAX)
        assertEquals(BlankErrorCode.OVERSIZE, blank.errorCode)
    }

    @Test
    fun `极微兜底标记低于下限`() {
        val blank = LipChipBlankHost.undersize()
        assertTrue(blank.mouth < BlankSpec.MOUTH_MIN)
        assertEquals(BlankErrorCode.UNDERSIZE, blank.errorCode)
    }

    @Test
    fun `按场景枚举分发与工厂一致`() {
        BlankCase.values().forEach { case ->
            val byResolve = LipChipBlankHost.resolve(case)
            assertEquals(case, byResolve.caseCode)
        }
    }

    @Test
    fun `兜底对象文本字段不留空`() {
        val blank = LipChipBlankHost.resolve(BlankCase.OVERSIZE)
        assertTrue(blank.note.isNotBlank())
    }

    @Test
    fun `六类兜底均可安全回收`() {
        val all = BlankCase.values().map { LipChipBlankHost.resolve(it) }
        assertTrue(all.all { LipChipBlankHost.isRecovered(it) })
    }

    @Test
    fun `兜底对象不出现体积泄漏`() {
        val all = BlankCase.values().map { LipChipBlankHost.resolve(it) }
        assertFalse(LipChipBlankStats.anyDerivativeLeak(all))
    }

    @Test
    fun `空列表统计返回零值`() {
        val stats = LipChipBlankStats.summarize(emptyList())
        assertEquals(0, stats.totalCount)
        assertEquals(0.0, stats.blankRate, 1e-9)
        assertEquals(0, stats.distinctCases)
    }

    @Test
    fun `批次按场景计数`() {
        val blanks = listOf(
            LipChipBlankHost.emptyBody(),
            LipChipBlankHost.zeroMouth(),
            LipChipBlankHost.zeroMouth()
        )
        val stats = LipChipBlankStats.summarize(blanks)
        assertEquals(3, stats.totalCount)
        assertEquals(1, LipChipBlankStats.countOf(blanks, BlankCase.EMPTY_BODY))
        assertEquals(2, LipChipBlankStats.countOf(blanks, BlankCase.ZERO_MOUTH))
    }

    @Test
    fun `同场景重复调用幂等一致`() {
        val first = LipChipBlankHost.oversize()
        val second = LipChipBlankHost.oversize()
        assertEquals(first, second)
    }

    @Test
    fun `错误码与场景一一对应`() {
        assertEquals(BlankErrorCode.ZERO_MOUTH, LipChipBlankHost.zeroMouth().errorCode)
        assertEquals(BlankErrorCode.UNDERSIZE, LipChipBlankHost.undersize().errorCode)
    }

    @Test
    fun `六类场景齐全判定`() {
        val all = BlankCase.values().map { LipChipBlankHost.resolve(it) }
        assertTrue(LipChipBlankStats.coversAllCases(all))
    }

    @Test
    fun `回收率在非空批次为一`() {
        val blanks = BlankCase.values().map { LipChipBlankHost.resolve(it) }
        val stats = LipChipBlankStats.summarize(blanks)
        assertEquals(blanks.size, stats.recoveredCount)
        assertEquals(1.0, stats.blankRate, 1e-9)
    }

    @Test
    fun `坡度兜底恒为零`() {
        val blank = LipChipBlankHost.negativeDepth()
        assertEquals(0.0, blank.rimSlope, 1e-9)
    }
}
