package io.legado.app.ui.book.read.ink

import io.legado.app.ui.book.read.page.ReaderDetailKind
import io.legado.app.ui.book.read.page.ReaderDetailRequest
import io.legado.app.ui.components.HalfSheetFallback
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [buildUnresolvedSections] / [unresolvedBadgeText] 纯数据装配单测（非 Composable，纯 JVM）。
 *
 * 锁定口径：可选段无载省略、固定顺序不变；已试源无记录落兜底行；留痕三格缺项显占位；
 * 行动条与角标文案按终态分流，SOLVED-CANDIDATE 候选态优先；终态与状态双无载时角标 null。
 * 测试只写不跑，编译真值走云端 CI。
 */
class UnresolvedSheetSectionsTest {

    private fun request(
        terminalState: String? = null,
        status: String? = null,
        missingFields: String? = null,
        triedSources: String? = null,
        nextSources: String? = null,
        note: String? = null,
        attempts: Int? = null,
        lastAttempt: String? = null,
    ) = ReaderDetailRequest(
        kind = ReaderDetailKind.UNRESOLVED,
        token = "青龙山",
        terminalState = terminalState,
        missingFields = missingFields,
        triedSources = triedSources,
        nextSources = nextSources,
        note = note,
        attempts = attempts,
        lastAttempt = lastAttempt,
        status = status,
    )

    private fun section(
        sections: List<UnresolvedSheetSection>,
        kind: UnresolvedSectionKind,
    ): UnresolvedSheetSection? = sections.firstOrNull { it.kind == kind }

    @Test
    fun `empty fields omit optional sections and keep tried fallback plus action`() {
        val sections = buildUnresolvedSections(request())

        assertNull("缺口无载应省略", section(sections, UnresolvedSectionKind.MISSING))
        assertNull("候选源无载应省略", section(sections, UnresolvedSectionKind.NEXT_SOURCES))
        assertNull("留痕三项全无载应省略", section(sections, UnresolvedSectionKind.TRAIL))
        assertNull("备注无载应省略", section(sections, UnresolvedSectionKind.NOTE))

        val tried = section(sections, UnresolvedSectionKind.TRIED_SOURCES)
        assertEquals(listOf("站内名册 / 本地底表已先耗尽"), tried?.lines)

        val action = section(sections, UnresolvedSectionKind.ACTION)
        assertEquals(listOf("等待后台复核"), action?.lines)
    }

    @Test
    fun `populated fields split sources and keep fixed section order`() {
        val sections = buildUnresolvedSections(
            request(
                terminalState = "EXHAUSTED",
                status = "STILL-MISSING",
                missingFields = "缺朝代\n缺生卒旁证",
                triedSources = "本地名册|person.txt;wikidata",
                nextSources = "dbpedia;geonames",
                note = "书证：《水浒传》",
                attempts = 2,
                lastAttempt = "2026-11-03T00:00:00Z",
            ),
        )

        assertEquals(
            listOf(
                UnresolvedSectionKind.MISSING,
                UnresolvedSectionKind.TRIED_SOURCES,
                UnresolvedSectionKind.NEXT_SOURCES,
                UnresolvedSectionKind.TRAIL,
                UnresolvedSectionKind.NOTE,
                UnresolvedSectionKind.ACTION,
            ),
            sections.map { it.kind },
        )
        assertEquals(listOf("缺朝代", "缺生卒旁证"), section(sections, UnresolvedSectionKind.MISSING)?.lines)
        assertEquals(
            listOf("本地名册", "person.txt", "wikidata"),
            section(sections, UnresolvedSectionKind.TRIED_SOURCES)?.lines,
        )
        assertEquals(
            listOf("dbpedia", "geonames"),
            section(sections, UnresolvedSectionKind.NEXT_SOURCES)?.lines,
        )
        assertEquals(listOf("书证：《水浒传》"), section(sections, UnresolvedSectionKind.NOTE)?.lines)

        val trail = section(sections, UnresolvedSectionKind.TRAIL)
        assertEquals(
            listOf("2", "2026-11-03T00:00:00Z", "STILL-MISSING"),
            trail?.lines,
        )
        assertEquals(
            listOf("已尝试轮次", "最近尝试", "现行状态"),
            trail?.labels,
        )
    }

    @Test
    fun `trail section placeholders fill missing individual cells`() {
        val sections = buildUnresolvedSections(
            request(attempts = null, lastAttempt = null, status = "NEW"),
        )
        val trail = section(sections, UnresolvedSectionKind.TRAIL)
        assertEquals(
            listOf(HalfSheetFallback.MISSING_TEXT, "尚未联网复测", "NEW"),
            trail?.lines,
        )
    }

    @Test
    fun `action line derives from terminal state bucket`() {
        val cases = mapOf(
            "EXHAUSTED" to "去考据页认领 →",
            "EXEMPT" to "本条已留痕，不再重试",
            "NOISE" to "本条已留痕，不再重试",
            "RESOLVED" to "查看完整档案",
            "UNREACHABLE" to "等待后台复核",
        )
        cases.forEach { (state, line) ->
            val sections = buildUnresolvedSections(request(terminalState = state))
            assertEquals(line, section(sections, UnresolvedSectionKind.ACTION)?.lines?.single())
        }

        val fallback = buildUnresolvedSections(request())
        assertEquals(
            "等待后台复核",
            section(fallback, UnresolvedSectionKind.ACTION)?.lines?.single(),
        )
    }

    @Test
    fun `solved candidate action line outranks terminal state`() {
        val sections = buildUnresolvedSections(
            request(terminalState = "RESOLVED", status = "SOLVED-CANDIDATE"),
        )
        assertEquals(
            "复核中，暂不入词条库",
            section(sections, UnresolvedSectionKind.ACTION)?.lines?.single(),
        )
    }

    @Test
    fun `badge text maps each terminal state`() {
        assertEquals("复核中 · 候选待核", unresolvedBadgeText(request(status = "SOLVED-CANDIDATE")))
        assertEquals("已解 · 主表在册", unresolvedBadgeText(request(terminalState = "RESOLVED")))
        assertEquals("待外部源复核 · B 档", unresolvedBadgeText(request(terminalState = "UNREACHABLE")))
        assertEquals("源尽待人工 · C 档", unresolvedBadgeText(request(terminalState = "EXHAUSTED")))
        assertEquals("豁免留痕", unresolvedBadgeText(request(terminalState = "EXEMPT")))
        assertEquals("噪声留痕", unresolvedBadgeText(request(terminalState = "NOISE")))
    }

    @Test
    fun `badge falls back to status string and null when nothing carried`() {
        assertEquals("NEW", unresolvedBadgeText(request(status = "NEW")))
        assertNull("终态与状态双无载应返 null", unresolvedBadgeText(request()))
        assertNull("空白状态串不应渲染角标", unresolvedBadgeText(request(status = "   ")))
    }

    @Test
    fun `solved candidate badge outranks terminal state`() {
        assertEquals(
            "复核中 · 候选待核",
            unresolvedBadgeText(request(terminalState = "RESOLVED", status = "SOLVED-CANDIDATE")),
        )
    }

    @Test
    fun `section without data does not crash on empty request`() {
        val sections = buildUnresolvedSections(request())
        assertTrue("空请求仍落行动条段，不崩", sections.any { it.kind == UnresolvedSectionKind.ACTION })
    }
}
