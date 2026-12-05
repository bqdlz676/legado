package io.legado.app.core.a2.abbr2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * abbr2 四件（Model / AbbrRules2 / AbbrCore2 / Abbr2Stats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：点号 / 连字符 / 大小写变体折叠同形；内建表
 * 唯一解直出；歧义双解保留；超长串夹取；空串 / 非法字符 / 表外词条判非法。
 */
class Abbr2Test {

    /** 正例：Mr. 折叠查表唯一解 → Mister，PLAIN。 */
    @Test
    fun plainMisterWithDot() {
        val out = AbbrCore2.normalize("Mr.")
        assertEquals("Mister", out.canonical)
        assertEquals(listOf("Mister"), out.expansions)
        assertEquals(AbbrMark2.PLAIN, out.mark)
    }

    /** 正例：全小写 mr 同形折叠 → Mister。 */
    @Test
    fun plainLowercaseMr() {
        val out = AbbrCore2.normalize("mr")
        assertEquals("Mister", out.canonical)
        assertEquals(AbbrMark2.PLAIN, out.mark)
    }

    /** 正例：全大写 MR 大小写折叠 → Mister。 */
    @Test
    fun plainUppercaseMR() {
        val out = AbbrCore2.normalize("MR")
        assertEquals("Mister", out.canonical)
        assertEquals(AbbrMark2.PLAIN, out.mark)
    }

    /** 正例：连字符变体 m-r 折叠 → Mister。 */
    @Test
    fun plainHyphenVariant() {
        val out = AbbrCore2.normalize("m-r")
        assertEquals("Mister", out.canonical)
        assertEquals(AbbrMark2.PLAIN, out.mark)
    }

    /** 正例：Mrs. → Missus。 */
    @Test
    fun plainMissus() {
        val out = AbbrCore2.normalize("Mrs.")
        assertEquals("Missus", out.canonical)
        assertEquals(AbbrMark2.PLAIN, out.mark)
    }

    /** 正例：Jr. → Junior。 */
    @Test
    fun plainJunior() {
        val out = AbbrCore2.normalize("Jr.")
        assertEquals("Junior", out.canonical)
        assertEquals(AbbrMark2.PLAIN, out.mark)
    }

    /** 正例：vs → versus。 */
    @Test
    fun plainVersus() {
        val out = AbbrCore2.normalize("vs")
        assertEquals("versus", out.canonical)
        assertEquals(AbbrMark2.PLAIN, out.mark)
    }

    /** 正例：e.g. 去点折叠 eg → for example。 */
    @Test
    fun plainEgDotVariant() {
        val out = AbbrCore2.normalize("e.g.")
        assertEquals("for example", out.canonical)
        assertEquals(AbbrMark2.PLAIN, out.mark)
    }

    /** 正例：i.e. 去点折叠 ie → that is。 */
    @Test
    fun plainIeDotVariant() {
        val out = AbbrCore2.normalize("i.e.")
        assertEquals("that is", out.canonical)
        assertEquals(AbbrMark2.PLAIN, out.mark)
    }

    /** 歧义：Dr. 双解 Doctor / Drive，ASSUMED，双解全留。 */
    @Test
    fun assumedAmbiguousDoctorDrive() {
        val out = AbbrCore2.normalize("Dr.")
        assertEquals("Doctor", out.canonical)
        assertEquals(listOf("Doctor", "Drive"), out.expansions)
        assertEquals(AbbrMark2.ASSUMED, out.mark)
        assertNotNull(out.issue)
    }

    /** 歧义：St. 双解 Street / Saint，ASSUMED。 */
    @Test
    fun assumedAmbiguousStreetSaint() {
        val out = AbbrCore2.normalize("St.")
        assertEquals("Street", out.canonical)
        assertEquals(listOf("Street", "Saint"), out.expansions)
        assertEquals(AbbrMark2.ASSUMED, out.mark)
    }

    /** 非法：表外词条 xyz，INVALID，canonical 为 null。 */
    @Test
    fun invalidUnknownAbbreviation() {
        val out = AbbrCore2.normalize("xyz")
        assertNull(out.canonical)
        assertEquals(emptyList<String>(), out.expansions)
        assertEquals(AbbrMark2.INVALID, out.mark)
        assertNotNull(out.issue)
    }

    /** 非法：空串与含 @ 非法字符，均 INVALID。 */
    @Test
    fun invalidBlankAndIllegalChar() {
        val blank = AbbrCore2.normalize("")
        assertEquals(AbbrMark2.INVALID, blank.mark)
        assertNull(blank.canonical)

        val illegal = AbbrCore2.normalize("a@b")
        assertEquals(AbbrMark2.INVALID, illegal.mark)
        assertNull(illegal.canonical)
    }

    /** 边界：超长缩写串前缀夹取，回执 CLAMPED，折叠后仍命中表内。 */
    @Test
    fun clampedOverlongString() {
        val long = "Mr." + ".".repeat(30)
        val out = AbbrCore2.normalize(long, maxLength = 24)
        assertEquals("Mister", out.canonical)
        assertEquals(AbbrMark2.CLAMPED, out.mark)
        assertNotNull(out.issue)
    }

    /** 统计：直出 / 歧义 / 夹取 / 非法四条支路分项对账；Empty 全零。 */
    @Test
    fun statsRecorderSnapshotAndEmptyBaseline() {
        val recorder = Abbr2Stats2Recorder()
        recorder.record(AbbrCore2.normalize("Mr."))
        recorder.record(AbbrCore2.normalize("Dr."))
        recorder.record(AbbrCore2.normalize("xyz"))
        recorder.record(AbbrCore2.normalize("Mr." + ".".repeat(30), maxLength = 24))
        val stats = recorder.snapshot()
        assertEquals(4, stats.rounds)
        assertEquals(3, stats.resolvedCount)
        assertEquals(1, stats.plainCount)
        assertEquals(1, stats.assumedCount)
        assertEquals(1, stats.clampedCount)
        assertEquals(1, stats.invalidCount)
        assertEquals(0, Abbr2Stats2.Empty.rounds)
        assertEquals(0, Abbr2Stats2.Empty.resolvedCount)
    }
}
