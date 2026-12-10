package io.legado.app.core.host.drumrackblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 空态兜底测试：六类坏输入各归一场景，安全值确定、不返回 null、不崩；另测幂等与汇总。
 */
class DrumrackBlankHostTest {

    private val host = DrumrackBlankHost()
    private val summarizer = DrumrackBlankStatsSummarizer()

    @Test
    fun `空架长归入空架长场景`() {
        val model = host.resolve(0.0, 400.0, 8)
        assertEquals(DrumrackBlankScenario.EMPTY_LENGTH.code, model.scenarioCode)
        assertTrue(model.isFallback)
    }

    @Test
    fun `零枚数归入零枚数场景`() {
        val model = host.resolve(2000.0, 400.0, 0)
        assertEquals(DrumrackBlankScenario.ZERO_COUNT.code, model.scenarioCode)
    }

    @Test
    fun `负架高归入负架高场景`() {
        val model = host.resolve(2000.0, -30.0, 8)
        assertEquals(DrumrackBlankScenario.NEGATIVE_HEIGHT.code, model.scenarioCode)
    }

    @Test
    fun `长度为 NaN 归入全 NaN 场景`() {
        val model = host.resolve(Double.NaN, 400.0, 8)
        assertEquals(DrumrackBlankScenario.ALL_NAN.code, model.scenarioCode)
    }

    @Test
    fun `架长极巨归入极巨场景并压到上限`() {
        val model = host.resolve(2.0e10, 400.0, 8)
        assertEquals(DrumrackBlankScenario.EXTREME_HUGE.code, model.scenarioCode)
        assertEquals(DrumrackBlankModel.MAX_DIMENSION_MM, model.safeLengthMm, 1.0e-9)
    }

    @Test
    fun `尺寸极微归入极微场景并抬到下限`() {
        val model = host.resolve(0.001, 400.0, 8)
        assertEquals(DrumrackBlankScenario.EXTREME_MICRO.code, model.scenarioCode)
        assertEquals(DrumrackBlankModel.MIN_DIMENSION_MM, model.safeLengthMm, 1.0e-9)
    }

    @Test
    fun `正常入参不归兜底`() {
        val model = host.resolve(2000.0, 400.0, 8)
        assertEquals(DrumrackBlankScenario.NORMAL.code, model.scenarioCode)
        assertFalse(model.isFallback)
    }

    @Test
    fun `六类分支返回对象均非空`() {
        val cases = listOf(
            host.resolve(0.0, 400.0, 8),
            host.resolve(2000.0, 400.0, 0),
            host.resolve(2000.0, -30.0, 8),
            host.resolve(Double.NaN, Double.NaN, 8),
            host.resolve(2.0e10, 400.0, 8),
            host.resolve(0.001, 0.001, 8)
        )
        cases.forEach { assertNotNull(it) }
        assertEquals(6, cases.size)
    }

    @Test
    fun `同批坏值两次兜底结果一致即幂等`() {
        val first = host.resolve(0.0, -30.0, 0)
        val second = host.resolve(0.0, -30.0, 0)
        assertEquals(first, second)
    }

    @Test
    fun `空批次汇总全零且不崩`() {
        val stats = summarizer.summarize(emptyList())
        assertEquals(0, stats.total)
        assertEquals(0, stats.fallbackCount)
        assertTrue(stats.countByScenario.isEmpty())
    }

    @Test
    fun `混合批次按场景计数正确`() {
        val list = host.resolveAll(
            listOf(
                Triple(2000.0, 400.0, 8),
                Triple(0.0, 400.0, 8),
                Triple(2000.0, 400.0, 0),
                Triple(2000.0, -30.0, 8)
            )
        )
        val stats = summarizer.summarize(list)
        assertEquals(4, stats.total)
        assertEquals(3, stats.fallbackCount)
        assertEquals(1, stats.normalCount)
        // 命中 NORMAL/EMPTY_LENGTH/ZERO_COUNT/NEGATIVE_HEIGHT 共 4 个场景码（DrumrackBlankStats:35）
        assertEquals(4, stats.countByScenario.size)
    }

    @Test
    fun `NaN 优先于零枚数判定为全 NaN`() {
        val model = host.resolve(Double.NaN, 400.0, 0)
        assertEquals(DrumrackBlankScenario.ALL_NAN.code, model.scenarioCode)
    }

    @Test
    fun `极巨枚数压到枚数上限`() {
        val model = host.resolve(2000.0, 400.0, 99999)
        assertEquals(DrumrackBlankScenario.EXTREME_HUGE.code, model.scenarioCode)
        assertEquals(DrumrackBlankModel.MAX_COUNT, model.safeCount)
    }

    @Test
    fun `负架高时安全高度回默认规格`() {
        val model = host.resolve(2000.0, -30.0, 8)
        assertEquals(DrumrackBlankModel.DEFAULT_HEIGHT_MM, model.safeHeightMm, 1.0e-9)
    }

    @Test
    fun `兜底比例等于兜底条数除以总条数`() {
        val list = host.resolveAll(
            listOf(
                Triple(2000.0, 400.0, 8),
                Triple(0.0, 400.0, 8)
            )
        )
        val stats = summarizer.summarize(list)
        assertEquals(0.5, stats.fallbackRatio, 1.0e-9)
    }

    @Test
    fun `主导场景取兜底条数最多者`() {
        val list = host.resolveAll(
            listOf(
                Triple(0.0, 400.0, 8),
                Triple(0.0, 400.0, 8),
                Triple(2000.0, -30.0, 8)
            )
        )
        val stats = summarizer.summarize(list)
        assertEquals(DrumrackBlankScenario.EMPTY_LENGTH, summarizer.dominantScenario(stats))
    }

    @Test
    fun `场景标签回查正常描述与安全三元组`() {
        assertEquals("空架长", host.labelOf(DrumrackBlankScenario.EMPTY_LENGTH.code))
        assertEquals("正常", host.labelOf(99))
        val normal = host.resolve(2000.0, 400.0, 8)
        assertTrue(host.describe(normal).contains("规格有效"))
        val (len, hgt, cnt) = host.safeValues(normal)
        assertEquals(2000.0, len, 1e-9)
        assertEquals(400.0, hgt, 1e-9)
        assertEquals(8, cnt)
        assertTrue(host.isSafe(normal))
    }

    @Test
    fun `场景计数存在性与标签清单`() {
        val list = host.resolveAll(
            listOf(
                Triple(2000.0, 400.0, 8),
                Triple(0.0, 400.0, 8),
                Triple(0.0, 400.0, 8)
            )
        )
        val stats = summarizer.summarize(list)
        assertEquals(2, summarizer.countOf(stats, DrumrackBlankScenario.EMPTY_LENGTH))
        assertTrue(summarizer.hasAnyFallback(stats))
        // 标签按场景码升序：NORMAL(0) 先于 EMPTY_LENGTH(1)（DrumrackBlankStats:68-69）
        assertEquals(listOf("正常", "空架长"), summarizer.scenarioLabels(stats))
    }

    @Test
    fun `兜底评语三档与最严重场景`() {
        val allNormal = summarizer.summarize(host.resolveAll(listOf(Triple(2000.0, 400.0, 8))))
        assertEquals("全部入参有效", summarizer.fallbackComment(allNormal))
        val allFallback = summarizer.summarize(host.resolveAll(listOf(Triple(0.0, 400.0, 8))))
        assertEquals("全部走兜底", summarizer.fallbackComment(allFallback))
        val mixed = summarizer.summarize(
            host.resolveAll(listOf(Triple(2000.0, 400.0, 8), Triple(0.0, 400.0, 8)))
        )
        assertEquals("存在 1 条兜底", summarizer.fallbackComment(mixed))
        val severe = summarizer.summarize(
            host.resolveAll(listOf(Triple(Double.NaN, 400.0, 8), Triple(0.0, 400.0, 8)))
        )
        assertEquals(DrumrackBlankScenario.ALL_NAN, summarizer.mostSevereScenario(severe))
    }
}
