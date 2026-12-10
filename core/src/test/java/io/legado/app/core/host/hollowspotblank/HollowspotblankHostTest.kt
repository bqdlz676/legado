package io.legado.app.core.host.hollowspotblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 六种兜底包测试（hollowspotblank）。
 * 覆盖：空磨石、零厚度、负粒度、全 NaN、极巨、极微六类输入的确定回落，
 * 分发优先级、确定性校验、幂等、计数汇总与回收率。
 */
class HollowspotblankHostTest {

    // 兜底一：空磨石按基准形制补位，字段全为默认值且确定性合格。
    @Test
    fun `空磨石回落到基准形制`() {
        val r = HollowspotblankHost.fromNull()
        assertEquals(BlankCase.EMPTY_STONE, r.case)
        assertTrue(r.recovered)
        assertEquals(BLANK_DEFAULT_LENGTH, r.lengthMm, 1e-9)
        assertEquals(BLANK_DEFAULT_GRIT, r.gritMesh, 1e-9)
        assertTrue(HollowspotblankHost.isDeterminate(r))
    }

    // 兜底二：零厚度抬到基准厚度，其余字段照常截断。
    @Test
    fun `零厚度抬到基准厚度`() {
        val r = HollowspotblankHost.zeroThickness(120.0, 60.0, 800.0)
        assertEquals(BlankCase.ZERO_THICKNESS, r.case)
        assertEquals(BLANK_DEFAULT_THICK, r.thicknessMm, 1e-9)
        assertTrue(HollowspotblankHost.isDeterminate(r))
    }

    // 兜底三：负目数取基准中值目数，不保留负值。
    @Test
    fun `负粒度取基准目数`() {
        val r = HollowspotblankHost.negativeGrit(100.0, 50.0, 10.0, -200.0)
        assertEquals(BlankCase.NEGATIVE_GRIT, r.case)
        assertEquals(BLANK_DEFAULT_GRIT, r.gritMesh, 1e-9)
        assertTrue(r.gritMesh > 0.0)
    }

    // 兜底四：全 NaN 四项全部基准化。
    @Test
    fun `全NaN全部回落基准`() {
        val r = HollowspotblankHost.allNaN()
        assertEquals(BlankCase.ALL_NAN, r.case)
        assertEquals(BLANK_DEFAULT_LENGTH, r.lengthMm, 1e-9)
        assertEquals(BLANK_DEFAULT_WIDTH, r.widthMm, 1e-9)
        assertEquals(BLANK_DEFAULT_THICK, r.thicknessMm, 1e-9)
        assertEquals(BLANK_DEFAULT_GRIT, r.gritMesh, 1e-9)
    }

    // 兜底五：极巨输入截断到上限，不保留超界值。
    @Test
    fun `极巨输入截断到上限`() {
        val r = HollowspotblankHost.huge(9999.0, 8000.0, 500.0, 99999.0)
        assertEquals(BlankCase.HUGE, r.case)
        assertEquals(BLANK_LENGTH_MAX, r.lengthMm, 1e-9)
        assertEquals(BLANK_GRIT_MAX, r.gritMesh, 1e-9)
        assertTrue(HollowspotblankHost.isDeterminate(r))
    }

    // 兜底六：极微输入抬到下限，负值不再出现。
    @Test
    fun `极微输入抬到下限`() {
        val r = HollowspotblankHost.tiny(-5.0, -3.0, 0.0, -10.0)
        assertEquals(BlankCase.TINY, r.case)
        assertEquals(BLANK_LENGTH_MIN, r.lengthMm, 1e-9)
        assertTrue(r.lengthMm > 0.0)
        assertTrue(HollowspotblankHost.isDeterminate(r))
    }

    // 分发：四项全 null 识别为空磨石。
    @Test
    fun `分发全空识别空磨石`() {
        val r = HollowspotblankHost.sanitize(null, null, null, null)
        assertEquals(BlankCase.EMPTY_STONE, r.case)
    }

    // 分发：四项全脏识别为全 NaN，优先级高于单项越界。
    @Test
    fun `分发全脏识别全NaN`() {
        val r = HollowspotblankHost.sanitize(
            Double.NaN, Double.NaN, Double.POSITIVE_INFINITY, Double.NaN
        )
        assertEquals(BlankCase.ALL_NAN, r.case)
    }

    // 分发：负目数识别为负粒度档。
    @Test
    fun `分发负粒度归负粒度档`() {
        val r = HollowspotblankHost.sanitize(100.0, 50.0, 10.0, -50.0)
        assertEquals(BlankCase.NEGATIVE_GRIT, r.case)
    }

    // 分发：厚度显式为零识别为零厚度档。
    @Test
    fun `分发零厚度归零厚度档`() {
        val r = HollowspotblankHost.sanitize(100.0, 50.0, 0.0, 1000.0)
        assertEquals(BlankCase.ZERO_THICKNESS, r.case)
    }

    // 合法输入：不标记 recovered，档位为 NONE。
    @Test
    fun `合法输入不触发兜底`() {
        val r = HollowspotblankHost.sanitize(120.0, 60.0, 12.0, 800.0)
        assertEquals(BlankCase.NONE, r.case)
        assertFalse(r.recovered)
    }

    // 确定性：六类结果字段全部有限且在区间内，无 null 风险。
    @Test
    fun `六类结果全部确定性合格`() {
        val all = listOf(
            HollowspotblankHost.fromNull(),
            HollowspotblankHost.zeroThickness(100.0, 50.0, 1000.0),
            HollowspotblankHost.negativeGrit(100.0, 50.0, 10.0, -1.0),
            HollowspotblankHost.allNaN(),
            HollowspotblankHost.huge(9999.0, 9999.0, 999.0, 99999.0),
            HollowspotblankHost.tiny(-1.0, -1.0, -1.0, -1.0)
        )
        assertTrue(all.all { HollowspotblankHost.isDeterminate(it) })
    }

    // 幂等：同一输入分发两次，字段与档位逐项相等。
    @Test
    fun `重复兜底结果一致`() {
        val first = HollowspotblankHost.sanitize(9999.0, 50.0, 10.0, -30.0)
        val second = HollowspotblankHost.sanitize(9999.0, 50.0, 10.0, -30.0)
        assertEquals(first.case, second.case)
        assertEquals(first.lengthMm, second.lengthMm, 1e-9)
        assertEquals(first.gritMesh, second.gritMesh, 1e-9)
    }

    // 计数汇总：七档齐全，总数与各档计数相符。
    @Test
    fun `计数表按档位累加`() {
        val results = listOf(
            HollowspotblankHost.fromNull(),
            HollowspotblankHost.allNaN(),
            HollowspotblankHost.sanitize(120.0, 60.0, 12.0, 800.0)
        )
        val tally = HollowspotblankStats.tally(results)
        assertEquals(3, tally.total)
        assertEquals(1, HollowspotblankStats.countOf(results, BlankCase.EMPTY_STONE))
        assertEquals(1, HollowspotblankStats.countOf(results, BlankCase.ALL_NAN))
        assertEquals(1, HollowspotblankStats.pristineCount(results))
    }

    // 回收率：两件回落一件正常，回收率 2/3；空表回 0。
    @Test
    fun `回收率按回落比例计算`() {
        val results = listOf(
            HollowspotblankHost.fromNull(),
            HollowspotblankHost.allNaN(),
            HollowspotblankHost.sanitize(120.0, 60.0, 12.0, 800.0)
        )
        assertEquals(2.0 / 3.0, HollowspotblankStats.recoveryRate(results), 1e-9)
        assertEquals(0.0, HollowspotblankStats.recoveryRate(emptyList()), 1e-9)
    }

    // 批量确定性校验：全部合格返回 true。
    @Test
    fun `批量确定性校验通过`() {
        val results = listOf(
            HollowspotblankHost.huge(9999.0, 50.0, 10.0, 1000.0),
            HollowspotblankHost.tiny(0.5, 50.0, 10.0, 1000.0)
        )
        assertTrue(HollowspotblankStats.allDeterminate(results))
    }

    // 基准值一致率：全 NaN 与空磨石都命中基准四项。
    @Test
    fun `基准值命中计数`() {
        val results = listOf(
            HollowspotblankHost.fromNull(),
            HollowspotblankHost.allNaN(),
            HollowspotblankHost.sanitize(120.0, 60.0, 12.0, 800.0)
        )
        assertEquals(2, HollowspotblankStats.baselineMatchCount(results))
    }

    // 对账 · 档位占比与种类数：两件回落一档正常，三种档位各占三分之一。
    @Test
    fun `share and distinct cases`() {
        val results = listOf(
            HollowspotblankHost.fromNull(),
            HollowspotblankHost.allNaN(),
            HollowspotblankHost.sanitize(120.0, 60.0, 12.0, 800.0)
        )
        assertEquals(3, HollowspotblankStats.distinctCases(results))
        assertEquals(1.0 / 3.0, HollowspotblankStats.shareOf(results, BlankCase.EMPTY_STONE), 1e-9)
    }

    // 对账 · 回落来源标记与审计汇总：基准补位记 baseline，截断类记 clamp；不合格数为零。
    @Test
    fun `source marker and audit summary`() {
        val results = listOf(
            HollowspotblankHost.fromNull(),
            HollowspotblankHost.huge(9999.0, 50.0, 10.0, 1000.0)
        )
        assertEquals(BLANK_SOURCE_BASELINE, HollowspotblankHost.sourceOf(BlankCase.EMPTY_STONE))
        assertEquals(BLANK_SOURCE_CLAMP, HollowspotblankHost.sourceOf(BlankCase.HUGE))
        val summary = HollowspotblankStats.audit(results)
        assertEquals(2, summary.total)
        assertEquals(2, summary.fallbackCount)
        assertEquals(0, summary.indeterminateCount)
    }
}
