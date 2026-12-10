package io.legado.app.core.host.lipchipblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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

    // 原始三径检测：六类短路顺序 + 正常放行。
    @Test
    fun `原始三径检测分流`() {
        assertEquals(BlankCase.ALL_NAN, LipChipBlankHost.detect(Double.NaN, 1.0, 1.0))
        assertEquals(BlankCase.ZERO_MOUTH, LipChipBlankHost.detect(0.0, 8.0, 10.0))
        assertEquals(BlankCase.NEGATIVE_DEPTH, LipChipBlankHost.detect(12.0, -6.0, 14.0))
        assertEquals(BlankCase.OVERSIZE, LipChipBlankHost.detect(42.0, 8.0, 10.0))
        assertEquals(BlankCase.UNDERSIZE, LipChipBlankHost.detect(0.2, 0.8, 0.8))
        assertNull(LipChipBlankHost.detect(12.0, 8.0, 14.0))
    }

    @Test
    fun `三径上限闭端放行正常`() {
        // mouth=30/DEPTH=20/BELLY=40 为各上限闭端，不越上限，detect 放行返 null。
        assertNull(LipChipBlankHost.detect(30.0, 20.0, 40.0))
    }

    @Test
    fun `三径下限闭端放行正常`() {
        // mouth/depth/belly=0.5 为各下限闭端，不低于下限，detect 放行返 null。
        assertNull(LipChipBlankHost.detect(0.5, 0.5, 0.5))
    }

    @Test
    fun `紧邻口径上界外第一值判极巨`() {
        // 30.01 > MOUTH_MAX=30.0，越出闭区间上限，归极巨。
        assertEquals(BlankCase.OVERSIZE, LipChipBlankHost.detect(30.01, 8.0, 10.0))
    }

    @Test
    fun `紧邻口径下界外第一值判极微`() {
        // 0.49 < MOUTH_MIN=0.5，越出闭区间下限，归极微。
        assertEquals(BlankCase.UNDERSIZE, LipChipBlankHost.detect(0.49, 0.8, 0.8))
    }

    // 检测后出兜底对象：未命中回空洗身占位；NaN 清洗为零。
    @Test
    fun `检测后兜底对象与清洗`() {
        val normal = LipChipBlankHost.resolveRaw(12.0, 8.0, 14.0)
        assertEquals(BlankCase.EMPTY_BODY, normal.caseCode)
        val nan = LipChipBlankHost.resolveRaw(Double.NaN, Double.NaN, Double.NaN)
        assertEquals(BlankCase.ALL_NAN, nan.caseCode)
        assertEquals(0.0, nan.mouth, 1e-9)
    }

    // 通用构造：脏值清洗留痕，错误码与文案随场景。
    @Test
    fun `通用构造清洗与场景文案`() {
        val b = LipChipBlankHost.fromRaw(BlankCase.ZERO_MOUTH, Double.NaN, 8.0, 10.0)
        assertEquals(0.0, b.mouth, 1e-9)
        assertEquals(BlankErrorCode.ZERO_MOUTH, b.errorCode)
        assertTrue(b.note.contains("零口径"))
    }

    // 错误码回查与默认留痕三元组。
    @Test
    fun `错误码回查与默认留痕`() {
        assertEquals(BlankErrorCode.NEGATIVE_DEPTH, LipChipBlankHost.errorCodeOf(BlankCase.NEGATIVE_DEPTH))
        val (m, d, belly) = LipChipBlankHost.defaultRecorded(BlankCase.OVERSIZE)
        assertEquals(42.0, m, 1e-9)
        assertEquals(25.0, d, 1e-9)
        assertEquals(55.0, belly, 1e-9)
    }

    // 派生量零值自检。
    @Test
    fun `派生量全部回退零值`() {
        assertTrue(LipChipBlankHost.hasZeroDerived(LipChipBlankHost.oversize()))
    }

    // 批次占比 / 覆盖清单 / 均值 / 专项计数。
    @Test
    fun `批次分布与专项计数`() {
        val blanks = listOf(
            LipChipBlankHost.emptyBody(),
            LipChipBlankHost.zeroMouth(),
            LipChipBlankHost.negativeDepth()
        )
        val share = LipChipBlankStats.caseShare(blanks)
        assertEquals(1.0 / 3.0, share[BlankCase.EMPTY_BODY] ?: -1.0, 1e-9)
        assertEquals(0.0, share[BlankCase.OVERSIZE] ?: -1.0, 1e-9)
        val checklist = LipChipBlankStats.coverageChecklist(blanks)
        assertTrue(checklist[BlankCase.ZERO_MOUTH] == true)
        assertTrue(checklist[BlankCase.OVERSIZE] == false)
        assertEquals(4.0, LipChipBlankStats.averageRecordedMouth(blanks), 1e-9)
        assertEquals(8.0, LipChipBlankStats.averageRecordedBelly(blanks), 1e-9)
        assertEquals(2, LipChipBlankStats.nonEmptyBodyCount(blanks))
        assertEquals(1, LipChipBlankStats.negativeDepthCount(blanks))
        assertEquals(3, LipChipBlankStats.distinctErrorCodes(blanks))
        assertTrue(LipChipBlankStats.recordedDescriptions(blanks).any { it.contains("零口径") })
    }

    // 空批次统计边界：均值零、占比零、清单全 false。
    @Test
    fun `空批次分布边界`() {
        val empty = emptyList<LipChipBlank>()
        assertEquals(0.0, LipChipBlankStats.averageRecordedMouth(empty), 1e-9)
        assertEquals(0.0, LipChipBlankStats.averageRecordedDepth(empty), 1e-9)
        assertEquals(0.0, LipChipBlankStats.averageRecordedBelly(empty), 1e-9)
        assertEquals(0, LipChipBlankStats.nonEmptyBodyCount(empty))
        assertTrue(LipChipBlankStats.coverageChecklist(empty).all { !it.value })
    }
}
