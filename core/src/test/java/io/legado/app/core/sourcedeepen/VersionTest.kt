package io.legado.app.core.sourcedeepen

import io.legado.app.core.sourcedeepen.version.CompareVerdict
import io.legado.app.core.sourcedeepen.version.ParseState
import io.legado.app.core.sourcedeepen.version.SemVersion
import io.legado.app.core.sourcedeepen.version.VersionComparator
import io.legado.app.core.sourcedeepen.version.VersionPlan
import io.legado.app.core.sourcedeepen.version.VersionTag
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * sourcedeepen/version 单测（纯 JVM，只用 org.junit，不引 Android / androidx / 协程 / IO）。
 * 覆盖：三段解析、缺段补零、新旧 / 相等判定、缺失按最旧、非法兜底不抛与不可比留痕。
 */
class VersionTest {

    private fun tag(id: String, raw: String) = VersionTag(ruleId = id, raw = raw)

    private fun compare(a: String, b: String) =
        (VersionComparator.compare(tag("r1", a), tag("r2", b)) as VersionPlan.Success).report

    @Test
    fun `三段正常解析`() {
        val v = VersionComparator.parse("1.2.3")
        assertEquals(ParseState.OK, v.state)
        assertEquals(1, v.major)
        assertEquals(2, v.minor)
        assertEquals(3, v.patch)
    }

    @Test
    fun `单段缺段补零`() {
        val v = VersionComparator.parse("1")
        assertEquals(ParseState.OK, v.state)
        assertEquals(1, v.major)
        assertEquals(0, v.minor)
        assertEquals(0, v.patch)
    }

    @Test
    fun `a 高于 b`() {
        val report = compare("1.2.3", "1.2.2")
        assertEquals(CompareVerdict.NEWER, report.verdict)
    }

    @Test
    fun `a 低于 b`() {
        val report = compare("1.2.2", "1.2.3")
        assertEquals(CompareVerdict.OLDER, report.verdict)
    }

    @Test
    fun `同版本相等`() {
        val report = compare("2.0.0", "2.0.0")
        assertEquals(CompareVerdict.EQUAL, report.verdict)
    }

    @Test
    fun `主版本压过次版本`() {
        val report = compare("2.0.0", "1.9.9")
        assertEquals(CompareVerdict.NEWER, report.verdict)
    }

    @Test
    fun `缺失侧判旧`() {
        val report = compare("", "1.0.0")
        assertEquals(CompareVerdict.OLDER, report.verdict)
        assertEquals(ParseState.MISSING, report.parsedA.state)
    }

    @Test
    fun `可用侧对缺失判新`() {
        val report = compare("1.0.0", "")
        assertEquals(CompareVerdict.NEWER, report.verdict)
    }

    @Test
    fun `双缺失相等`() {
        val report = compare("  ", "")
        assertEquals(CompareVerdict.EQUAL, report.verdict)
    }

    @Test
    fun `非法串解析不抛`() {
        val v = VersionComparator.parse("1.2.abc")
        assertEquals(ParseState.INVALID, v.state)
    }

    @Test
    fun `非法对可用不可比并留痕`() {
        val report = compare("1.2.abc", "1.0.0")
        assertEquals(CompareVerdict.UNCOMPARABLE, report.verdict)
        assertEquals(1, report.traces.size)
    }

    @Test
    fun `双非法不可比双侧留痕`() {
        val report = compare("1.2.abc", "v2.0")
        assertEquals(CompareVerdict.UNCOMPARABLE, report.verdict)
        assertEquals(2, report.traces.size)
    }

    @Test
    fun `空段判非法`() {
        val v = VersionComparator.parse("1..2")
        assertEquals(ParseState.INVALID, v.state)
    }

    @Test
    fun `正常识别无留痕`() {
        val report = compare("1.1.1", "1.1.2")
        assertTrue(report.traces.isEmpty())
    }

    @Test
    fun `空白 ruleId 出非法回执`() {
        val plan = VersionComparator.compare(tag("  ", "1.0.0"), tag("r2", "1.0.0"))
        assertTrue(plan is VersionPlan.InvalidParameter)
        val invalid = plan as VersionPlan.InvalidParameter
        assertEquals(1, invalid.badIds.size)
    }

    @Test
    fun `解析结果保留原始串`() {
        val v: SemVersion = VersionComparator.parse("  3.2.1  ")
        assertEquals("  3.2.1  ", v.raw)
    }
}
