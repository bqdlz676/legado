package io.legado.app.core.campaign

import io.legado.app.core.campaign.EraTimelineContract.DynastySpan
import io.legado.app.core.campaign.EraTimelineContract.EraAction
import io.legado.app.core.campaign.EraTimelineContract.EraGranularity
import io.legado.app.core.campaign.EraTimelineContract.EraState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * D17 年代滑条契约单测（纯 JVM，不依赖 Android / Compose 运行时）。
 *
 * 锁定四类口径：边界夹取（越界回区间内）、十年 / 朝代粒度吸附、缺年降级到最近已知年份、
 * 空数据集降级不崩；不允许出现无数据年份的空白态。
 */
class EraTimelineContractTest {

    private fun state(
        startYear: Int = 1925,
        endYear: Int = 1949,
        dynasties: List<DynastySpan> = listOf(DynastySpan("黔北", 1934, 1936)),
        year: Int = 1935,
        granularity: EraGranularity = EraGranularity.YEAR,
        knownYears: Set<Int> = setOf(1934, 1935, 1936),
    ) = EraState(
        startYear = startYear,
        endYear = endYear,
        dynasties = dynasties,
        year = year,
        granularity = granularity,
        knownYears = knownYears,
        degraded = false,
        fallbackYear = null,
    )

    @Test
    fun `seek below start year clamps to start boundary`() {
        // 边界夹取：落点早于战役下界，回收到 startYear，不出现区间外年份。
        val next = EraTimelineReducer.reduce(state(), EraAction.Seek(1900))
        assertEquals("越界早年夹取下界", 1925, next.year)
        assertTrue("夹取后落区间内但仍无该年数据，标降级", next.degraded)
    }

    @Test
    fun `seek above end year clamps to end boundary`() {
        val next = EraTimelineReducer.reduce(state(), EraAction.Seek(1999))
        assertEquals("越界晚年夹取上界", 1949, next.year)
    }

    @Test
    fun `decade granularity snaps to nearest decade tie goes earlier`() {
        // 1935 距 1930 / 1940 并列，按口径取更早十年 1930。
        val next = EraTimelineReducer.reduce(
            state(granularity = EraGranularity.DECADE),
            EraAction.Seek(1935),
        )
        assertEquals("十年吸附到 1930", 1930, next.year)
    }

    @Test
    fun `known year seek resolves directly without fallback`() {
        val next = EraTimelineReducer.reduce(state(), EraAction.Seek(1935))
        assertEquals("直取当年", 1935, next.year)
        assertFalse("有直接数据不标降级", next.degraded)
        assertNull("有直接数据无兜底年份", next.fallbackYear)
    }

    @Test
    fun `missing year falls back to nearest known year and flags degraded`() {
        // 缺年降级：1935 无数据，并列最近取更早的 1934；降级标志置真，兜底年份落 1934。
        val next = EraTimelineReducer.reduce(
            state(knownYears = setOf(1934, 1936)),
            EraAction.Seek(1935),
        )
        assertTrue("缺年标降级", next.degraded)
        assertEquals("兜底到最近已知年份（并列取更早）", 1934, next.fallbackYear)
    }

    @Test
    fun `empty known years degrades without crash or blank state`() {
        // 空数据集：保留夹取后的年份、标降级、兜底 null；视觉侧渲染基线层，不许崩屏留白。
        val next = EraTimelineReducer.reduce(state(knownYears = emptySet()), EraAction.Seek(1935))
        assertTrue("空数据集标降级", next.degraded)
        assertNull("无可用兜底年份", next.fallbackYear)
        assertEquals("年份仍夹取在区间内", 1935, next.year)
    }

    @Test
    fun `select dynasty jumps to its start year`() {
        val next = EraTimelineReducer.reduce(state(), EraAction.SelectDynasty("黔北"))
        assertEquals("跳到朝代起始年", 1934, next.year)
        assertFalse("起始年有直接数据不标降级", next.degraded)
    }

    @Test
    fun `unknown dynasty name keeps current year`() {
        // 同名消歧失败的时间轴口径：找不到朝代不抛、不跳，保持当前年。
        val next = EraTimelineReducer.reduce(state(), EraAction.SelectDynasty("蜀汉"))
        assertEquals("未命中朝代保持原年", 1935, next.year)
    }
}
