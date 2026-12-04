package io.legado.app.core.lexicon.rhyme2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 平水韵 / 四声 / 查韵统计单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件口径：韵目命中返条目、未收录返 null 不猜、四声归类与现代调值对照、
 * 统计快照对账且冻结。每条用例标注「改坏哪条规则会让它红」。
 */
class Rhyme2Test {

    /** ① 已知韵目命中：东属上平一、屋属入声一，声部与序号同时对账。 */
    @Test
    fun `known title resolves to entry`() {
        val dong = Pingshui.entryOf("东")
        assertEquals("上平", dong?.section)
        assertEquals(1, dong?.ordinal)
        assertEquals(1, dong?.rhymeNo)
        val wu = Pingshui.entryOf("屋")
        assertEquals("入声", wu?.section)
        assertEquals(1, wu?.ordinal)
    }

    /** ② 全表 106 条，全局编号连续 1..106。 */
    @Test
    fun `catalog has 106 entries numbered consecutively`() {
        val all = Pingshui.all()
        assertEquals(106, all.size)
        all.forEachIndexed { index, entry -> assertEquals(index + 1, entry.rhymeNo) }
    }

    /** ③ 各声部韵部数：上平 15、下平 15、上声 29、去声 30、入声 17。 */
    @Test
    fun `section counts match 15 15 29 30 17`() {
        val all = Pingshui.all()
        assertEquals(15, all.count { it.section == "上平" })
        assertEquals(15, all.count { it.section == "下平" })
        assertEquals(29, all.count { it.section == "上声" })
        assertEquals(30, all.count { it.section == "去声" })
        assertEquals(17, all.count { it.section == "入声" })
    }

    /** ④ 生僻未收录字判 miss：返 null，不做同音 / 形近兜底。 */
    @Test
    fun `rare uncatalogued char misses to null`() {
        assertNull(Pingshui.entryOf("龘"))
    }

    /** ⑤ 空串与纯空白判 miss。 */
    @Test
    fun `blank title misses to null`() {
        assertNull(Pingshui.entryOf(""))
        assertNull(Pingshui.entryOf("   "))
    }

    /** ⑥ 多字串不是韵目，判 miss。 */
    @Test
    fun `multi char title misses to null`() {
        assertNull(Pingshui.entryOf("东冬"))
    }

    /** ⑦ 中古四声字面归类：平上去入各归其位。 */
    @Test
    fun `classifies middle chinese four tones`() {
        assertEquals(Tone2.PING, Tone2.classify("平"))
        assertEquals(Tone2.SHANG, Tone2.classify("上声"))
        assertEquals(Tone2.QU, Tone2.classify("去"))
        assertEquals(Tone2.RU, Tone2.classify("入声"))
    }

    /** ⑧ 表外调类写法判 INVALID，不猜归平上去入。 */
    @Test
    fun `unknown tone label is invalid`() {
        assertEquals(Tone2.INVALID, Tone2.classify("轻"))
        assertEquals(Tone2.INVALID, Tone2.classify(""))
    }

    /** ⑨ 现代调值映射：1 阴平、2 阳平归平，3 上声，4 去声。 */
    @Test
    fun `modern tone digits map to ping shang qu`() {
        assertEquals(Tone2.PING, Tone2.modernOf(1))
        assertEquals(Tone2.PING, Tone2.modernOf(2))
        assertEquals(Tone2.SHANG, Tone2.modernOf(3))
        assertEquals(Tone2.QU, Tone2.modernOf(4))
    }

    /** ⑩ 现代音系无入声：现代映射任何调值都不产出 RU；0 判 INVALID。 */
    @Test
    fun `modern mapping never yields entering tone`() {
        for (tone in 0..9) assertTrue(Tone2.modernOf(tone) != Tone2.RU)
        assertEquals(Tone2.INVALID, Tone2.modernOf(0))
    }

    /** ⑪ 统计快照对账：查韵总数、miss、invalid、各声分布逐条核对。 */
    @Test
    fun `recorder snapshot tallies hit miss invalid and tone split`() {
        val recorder = RhymeStatsRecorder()
        recorder.recordHit(Tone2.PING)
        recorder.recordHit(Tone2.SHANG)
        recorder.recordMiss()
        recorder.recordInvalid()
        val stats = recorder.snapshot()
        assertEquals(4, stats.lookups)
        assertEquals(1, stats.missCount)
        assertEquals(1, stats.invalidCount)
        assertEquals(1, stats.countFor(Tone2.PING))
        assertEquals(1, stats.countFor(Tone2.SHANG))
        assertEquals(0, stats.countFor(Tone2.RU))
    }

    /** ⑫ Empty 基线全零、分布为空。 */
    @Test
    fun `empty stats baseline is all zero`() {
        assertEquals(0, RhymeStats2.Empty.lookups)
        assertEquals(0, RhymeStats2.Empty.missCount)
        assertEquals(0, RhymeStats2.Empty.invalidCount)
        assertTrue(RhymeStats2.Empty.byTone.isEmpty())
    }

    /** ⑬ 快照冻结：取帧之后再回执，不改已凝固的快照。 */
    @Test
    fun `snapshot is frozen after later records`() {
        val recorder = RhymeStatsRecorder()
        recorder.recordHit(Tone2.QU)
        val frozen = recorder.snapshot()
        recorder.recordMiss()
        assertEquals(1, frozen.lookups)
        assertEquals(0, frozen.missCount)
    }
}
