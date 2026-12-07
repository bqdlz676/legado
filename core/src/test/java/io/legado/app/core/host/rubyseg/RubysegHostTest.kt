package io.legado.app.core.host.rubyseg

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** rubyseg 注音切分纯 JVM 单测；断言均为具体值，改坏行为即变红。 */
class RubysegHostTest {

    @Test
    fun `aligned one to one offsets consecutive`() {
        val h = RubysegHost()
        h.dispatch(RubysegEvent.Seg("你好", "ni", 1000L))
        assertEquals(RubysegStage.Ready, h.stage)
        assertEquals(RubySegMark.ALIGNED, h.lastMark)
        assertEquals(0, h.state.segments[0].textStart)
        assertEquals(1, h.state.segments[0].textEnd)
        assertEquals(0, h.state.segments[0].rubyStart)
        assertEquals(1, h.state.segments[0].rubyEnd)
        assertEquals(1, h.state.segments[1].rubyStart)
        assertEquals(2, h.state.segments[1].rubyEnd)
    }

    @Test
    fun `ruby longer spreads remainder to first units`() {
        val h = RubysegHost()
        h.dispatch(RubysegEvent.Seg("你好", "abcde", 1000L))
        assertEquals(RubysegStage.Degraded, h.stage)
        assertEquals(RubySegMark.SPREAD, h.lastMark)
        assertEquals(3, h.state.segments[0].rubyChars)
        assertEquals(2, h.state.segments[1].rubyChars)
        assertEquals(0, h.state.segments[0].rubyStart)
        assertEquals(3, h.state.segments[0].rubyEnd)
        assertEquals(3, h.state.segments[1].rubyStart)
        assertEquals(5, h.state.segments[1].rubyEnd)
    }

    @Test
    fun `ruby shorter first units carry ruby trailing empty`() {
        val h = RubysegHost()
        h.dispatch(RubysegEvent.Seg("你好呀", "ab", 1000L))
        assertEquals(RubySegMark.SPLIT, h.lastMark)
        assertEquals(1, h.state.segments[0].rubyChars)
        assertEquals(1, h.state.segments[1].rubyChars)
        assertEquals(0, h.state.segments[2].rubyChars)
        assertEquals(2, h.state.segments[2].rubyStart)
        assertEquals(2, h.state.segments[2].rubyEnd)
    }

    @Test
    fun `allocation sum equals ruby length without integer loss`() {
        val h = RubysegHost()
        h.dispatch(RubysegEvent.Seg("甲乙丙丁", "gfedcba", 1000L))
        assertEquals(7, h.state.totalRuby)
        assertEquals(7, h.state.segments.sumOf { it.rubyChars })
        assertEquals(4, h.state.totalText)
    }

    @Test
    fun `text offsets are consecutive half open`() {
        val h = RubysegHost()
        h.dispatch(RubysegEvent.Seg("春夏秋冬", "春", 1000L))
        for (i in h.state.segments.indices) {
            assertEquals(i, h.state.segments[i].textStart)
            assertEquals(i + 1, h.state.segments[i].textEnd)
            if (i > 0) assertEquals(h.state.segments[i - 1].textEnd, h.state.segments[i].textStart)
        }
    }

    @Test
    fun `both empty lands empty`() {
        val h = RubysegHost()
        h.dispatch(RubysegEvent.Seg("", "", 1000L))
        assertEquals(RubysegStage.Empty, h.stage)
        assertTrue(h.state.segments.isEmpty())
        assertEquals(0, h.state.totalRuby)
    }

    @Test
    fun `text empty but ruby nonempty fails`() {
        val h = RubysegHost()
        h.dispatch(RubysegEvent.Seg("", "abc", 1000L))
        assertEquals(RubysegStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `ruby empty text nonempty degrades with zero ruby slices`() {
        val h = RubysegHost()
        h.dispatch(RubysegEvent.Seg("天地", "", 1000L))
        assertEquals(RubysegStage.Degraded, h.stage)
        assertEquals(RubySegMark.SPLIT, h.lastMark)
        assertTrue(h.state.segments.all { it.rubyChars == 0 && it.rubyStart == 0 && it.rubyEnd == 0 })
    }

    @Test
    fun `reset returns to empty`() {
        val h = RubysegHost()
        h.dispatch(RubysegEvent.Seg("你好", "abcde", 1000L))
        h.dispatch(RubysegEvent.Reset)
        assertEquals(RubysegStage.Empty, h.stage)
        assertTrue(h.state.segments.isEmpty())
        assertEquals(0L, h.state.nowMs)
    }

    @Test
    fun `spread event increments spread stats`() {
        val h = RubysegHost()
        h.dispatch(RubysegEvent.Seg("你好", "abcde", 1000L))
        assertEquals(1, h.stats.spreadUnits)
        assertEquals(0, h.stats.splitUnits)
        assertEquals(0, h.stats.alignedUnits)
    }

    @Test
    fun `split event increments split stats`() {
        val h = RubysegHost()
        h.dispatch(RubysegEvent.Seg("你好呀", "ab", 1000L))
        assertEquals(1, h.stats.splitUnits)
        assertEquals(0, h.stats.spreadUnits)
    }

    @Test
    fun `stats snapshot baseline zeros and records event`() {
        val h = RubysegHost()
        h.dispatch(RubysegEvent.Seg("你好", "ni", 1000L))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["alignedUnits"])
        assertTrue(RubysegStats.Empty.snapshot().values.all { it == 0 })
    }

    @Test
    fun `failed host rejects following dispatch`() {
        val h = RubysegHost()
        h.dispatch(RubysegEvent.Seg("", "abc", 1000L))
        h.dispatch(RubysegEvent.Seg("正常", "ab", 2000L))
        assertEquals(RubysegStage.Failed, h.stage)
        assertEquals(RubySegMark.REJECTED, h.lastMark)
        assertEquals(2, h.stats.rejectedCount)
    }

    @Test
    fun `ruby slices are gapless and cover whole ruby span`() {
        val h = RubysegHost()
        h.dispatch(RubysegEvent.Seg("金木水火", "jiamushuihuo", 1000L))
        assertEquals(0, h.state.segments.first().rubyStart)
        assertEquals(12, h.state.segments.last().rubyEnd)
        for (i in h.state.segments.indices) {
            if (i > 0) assertEquals(h.state.segments[i - 1].rubyEnd, h.state.segments[i].rubyStart)
        }
    }

    @Test
    fun `remainder widens only first remainder units`() {
        val h = RubysegHost()
        h.dispatch(RubysegEvent.Seg("abcd", "1234567", 1000L))
        assertEquals(2, h.state.segments[0].rubyChars)
        assertEquals(2, h.state.segments[1].rubyChars)
        assertEquals(2, h.state.segments[2].rubyChars)
        assertEquals(1, h.state.segments[3].rubyChars)
        assertEquals(7, h.state.segments.last().rubyEnd)
    }
}
