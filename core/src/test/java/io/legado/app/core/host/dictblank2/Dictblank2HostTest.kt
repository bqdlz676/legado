package io.legado.app.core.host.dictblank2

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 空态文案单测：逐条对照派单判据，断言均为具体值——改坏归类 / 文案键 / 建议规则即变红。
 */
class Dictblank2HostTest {

    private fun host() = Dictblank2Host()

    @Test
    fun `blank text classifies no word`() {
        val h = host()
        val r = h.assess("", listOf("释义一"), 1000L)
        assertEquals(Blank2Kind.NoWord, r.kind)
        assertEquals("dict.blank.no_word", r.copyKey)
        assertEquals(Blank2Mark.NoWord, r.mark)
        assertEquals(Blank2Stage.Empty, h.stage())
    }

    @Test
    fun `whitespace text classifies no word`() {
        val h = host()
        val r = h.assess("  　", listOf("释义一"), 1000L)
        assertEquals(Blank2Kind.NoWord, r.kind)
        assertEquals("dict.blank.no_word", r.copyKey)
    }

    @Test
    fun `empty senses classify no sense`() {
        val h = host()
        val r = h.assess("春风", emptyList(), 1000L)
        assertEquals(Blank2Kind.NoSense, r.kind)
        assertEquals("dict.blank.no_sense", r.copyKey)
        assertEquals(Blank2Mark.NoSense, r.mark)
        assertEquals(Blank2Stage.Empty, h.stage())
    }

    @Test
    fun `all empty senses classify sense blank`() {
        val h = host()
        val r = h.assess("春风", listOf("", "", ""), 1000L)
        assertEquals(Blank2Kind.SenseBlank, r.kind)
        assertEquals("dict.blank.sense_blank", r.copyKey)
        assertEquals(Blank2Mark.SenseBlank, r.mark)
    }

    @Test
    fun `all whitespace senses classify sense blank`() {
        val h = host()
        val r = h.assess("春风", listOf("  ", "　"), 1000L)
        assertEquals(Blank2Kind.SenseBlank, r.kind)
        assertEquals("dict.blank.sense_blank", r.copyKey)
    }

    @Test
    fun `all punctuation senses classify sense blank`() {
        val h = host()
        val r = h.assess("春风", listOf("，。！", "？；"), 1000L)
        assertEquals(Blank2Kind.SenseBlank, r.kind)
        assertEquals(Blank2Stage.Empty, h.stage())
    }

    @Test
    fun `one nonblank sense classifies ready`() {
        val h = host()
        val r = h.assess("春风", listOf("释义一"), 1000L)
        assertEquals(Blank2Kind.None, r.kind)
        assertEquals("dict.blank.ready", r.copyKey)
        assertEquals(Blank2Mark.Ready, r.mark)
        assertEquals(Blank2Stage.Ready, h.stage())
    }

    @Test
    fun `no word suggestion text`() {
        val h = host()
        val r = h.assess("", emptyList(), 1000L)
        assertEquals("请换一个位置长按取词", r.suggestion)
    }

    @Test
    fun `no sense suggestion text`() {
        val h = host()
        val r = h.assess("春风", emptyList(), 1000L)
        assertEquals("该词条暂无释义，可切换词典源", r.suggestion)
    }

    @Test
    fun `sense blank suggestion text`() {
        val h = host()
        val r = h.assess("春风", listOf("，。"), 1000L)
        assertEquals("释义内容为空，可稍后重试", r.suggestion)
    }

    @Test
    fun `blank text wins over empty senses`() {
        val h = host()
        val r = h.assess("  ", emptyList(), 1000L)
        assertEquals(Blank2Kind.NoWord, r.kind)
        assertEquals(Blank2Mark.NoWord, r.mark)
    }

    @Test
    fun `mixed blank and nonblank senses degrade`() {
        val h = host()
        val r = h.assess("春风", listOf("释义一", "  "), 1000L)
        assertEquals(Blank2Mark.Ready, r.mark)
        assertEquals(Blank2Stage.Degraded, h.stage())
    }

    @Test
    fun `ready suggestion text`() {
        val h = host()
        val r = h.assess("春风", listOf("释义一"), 1000L)
        assertEquals("查看完整释义", r.suggestion)
    }

    @Test
    fun `negative nowMs rejected as invalid`() {
        val h = host()
        val r = h.assess("春风", listOf("释义一"), -1L)
        assertEquals(Blank2Mark.Invalid, r.mark)
        assertEquals(Blank2Stage.Failed, h.stage())
    }

    @Test
    fun `nowMs carried through assess`() {
        val h = host()
        h.assess("春风", listOf("释义一"), 1700000000000L)
        assertEquals(1700000000000L, h.lastNowMs())
    }

    @Test
    fun `stats count resolve no word no sense sense blank`() {
        val h = host()
        h.assess("", listOf("释义一"), 1000L)
        h.assess("春风", emptyList(), 1000L)
        h.assess("春风", listOf("，。"), 1000L)
        h.assess("春风", listOf("释义一"), 1000L)
        val snap = h.stats().snapshot()
        // snapshot 返回 Map<String, Long>，断言用 Long 字面量（Dictblank2Stats:35）
        assertEquals(4L, snap["resolves"])
        assertEquals(1L, snap["noWord"])
        assertEquals(1L, snap["noSense"])
        assertEquals(1L, snap["senseBlank"])
        assertEquals(1L, snap["ready"])
    }

    @Test
    fun `mixed degrade recorded in stats`() {
        val h = host()
        h.assess("春风", listOf("释义一", "  "), 1000L)
        val snap = h.stats().snapshot()
        assertEquals(1L, snap["degraded"])
    }

    @Test
    fun `reset returns empty stage`() {
        val h = host()
        h.assess("春风", listOf("释义一"), 1000L)
        h.accept(Blank2Event.Reset)
        assertEquals(Blank2Stage.Empty, h.stage())
        assertEquals(0L, h.lastNowMs())
    }

    @Test
    fun `sense with only dash classifies sense blank`() {
        val h = host()
        val r = h.assess("春风", listOf("——"), 1000L)
        assertEquals(Blank2Kind.SenseBlank, r.kind)
    }

    // 对账 · 非法入参登记无效计数，判定次数同样计入 resolves。
    @Test
    fun `invalid recorded in stats`() {
        val h = host()
        h.assess("春风", listOf("释义一"), -1L)
        val snap = h.stats().snapshot()
        assertEquals(1L, snap["invalid"])
        assertEquals(1L, snap["resolves"])
    }

    // 对账 · 复位只清轨迹，累计判定与就绪计数保留。
    @Test
    fun `reset keeps cumulative stats`() {
        val h = host()
        h.assess("春风", listOf("释义一"), 1000L)
        h.accept(Blank2Event.Reset)
        val snap = h.stats().snapshot()
        assertEquals(1L, snap["resolves"])
        assertEquals(1L, snap["ready"])
    }
}
