package io.legado.app.ui.book.read.ink

import io.legado.app.help.person.AppearanceRecord
import io.legado.app.help.person.PersonProfile
import io.legado.app.help.person.PersonRoutePoint
import io.legado.app.help.person.PersonSource
import io.legado.app.ui.book.read.page.ReaderDetailKind
import io.legado.app.ui.book.read.page.ReaderDetailRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Q-826 人物 Sheet 链接编码单测（纯 JVM，桩 resolver）。
 *
 * 断言口径（切片-11 §5.2 ② / ⑤）：
 *  1. CAST 段 links 与共现候选 personId 逐行对齐，前缀统一 [PERSON_LINK_PREFIX]；
 *  2. 空 personId 该行 links 为空串（沿用「空串 = 不可点」既有契约）；
 *  3. DOUBLETS 段 links 与同名候选 personId 逐行对齐；
 *  4. lines 展示文案逐字未被链接编码改动（行文本仍走展示名口径）。
 *
 * 注意：同目录 [PersonSheetSectionsTest] 由另一代理编写，本件不修改它。
 */
class PersonSheetLinkTest {

    /** 桩 resolver：共现 / 候选 / 取名全部由用例注入，不直连 [PersonDirectory] 单例。 */
    private class StubResolver(
        private val co: List<Pair<String, Int>>,
        private val candidates: List<PersonProfile>,
        private val names: Map<String, String>,
    ) : PersonSheetResolver {

        override fun profileOf(name: String, personId: String?): PersonProfile? = null

        override fun appearancesOf(name: String): List<AppearanceRecord> = emptyList()

        override fun coAppeared(personId: String, limit: Int): List<Pair<String, Int>> = co

        override fun candidatesOf(name: String): List<PersonProfile> = candidates

        override fun displayNameOf(personId: String): String =
            names[personId]?.takeIf { it.isNotBlank() } ?: "人物#${personId.takeLast(6)}"

        override fun currentBookId(): String? = "book-1"

        override fun routePointsOf(name: String, personId: String?): List<PersonRoutePoint> = emptyList()
    }

    private fun prof(pid: String, name: String): PersonProfile = PersonProfile(
        personId = pid,
        name = name,
        nationality = "周",
        identity = "测试身份",
        biography = "x",
        notableEvent = "x",
        source = PersonSource.Classic("《测试》"),
    )

    private fun request(selfId: String) = ReaderDetailRequest(
        kind = ReaderDetailKind.PERSON,
        token = "孔子",
        personId = selfId,
        bookId = "book-1",
        chapterId = "ch-1",
        source = "CBDB",
    )

    @Test
    fun `CAST 段 links 前缀与 personId 对齐 空主键行为空串`() {
        val co = listOf("p-001111" to 2, "" to 1, "p-002222" to 3)
        val resolver = StubResolver(
            co = co,
            candidates = emptyList(),
            names = mapOf("p-001111" to "曹操", "p-002222" to "刘备"),
        )
        val sections = buildPersonSheetSections(request("p-self"), resolver)
        val cast = sections.first { it.kind == PersonSectionKind.CAST }

        // links 逐行对齐主键：非空主键 → person:<pid>；空主键 → 空串（不可点）。
        assertEquals(
            listOf("person:p-001111", "", "person:p-002222"),
            cast.links,
        )
        assertTrue(cast.links[0].startsWith(PERSON_LINK_PREFIX))
        assertEquals(PERSON_LINK_PREFIX, "person:")

        // lines 展示文案逐字未动：每行仍是 resolver 取到的展示名（与链接载荷解耦）。
        val expectedLines = co.map { (pid, _) -> resolver.displayNameOf(pid) }
        assertEquals(expectedLines, cast.lines)
        assertEquals(listOf("曹操", "人物#", "刘备"), cast.lines)
    }

    @Test
    fun `DOUBLETS 段 links 与候选 personId 对齐 lines 逐字保留`() {
        val candidates = listOf(
            prof("p-self", "孔子"),
            prof("p-333333", "孔甲"),
            prof("", "孔乙"),
        )
        val resolver = StubResolver(
            co = emptyList(),
            candidates = candidates,
            names = emptyMap(),
        )
        val sections = buildPersonSheetSections(request("p-self"), resolver)
        val doublets = sections.first { it.kind == PersonSectionKind.DOUBLETS }

        // 本人被剔除；两条候选：主键非空可点，空主键该行不可点（空串）。
        assertEquals(listOf("person:p-333333", ""), doublets.links)
        assertEquals(PERSON_LINK_PREFIX, "person:")

        // 展示行逐字保留候选本名；空主键行展示名仍取 profile.name，不被链接编码改写。
        assertEquals(listOf("孔甲", "孔乙"), doublets.lines)
        assertEquals("同名的其他 2 人 ›", doublets.title)
    }
}
