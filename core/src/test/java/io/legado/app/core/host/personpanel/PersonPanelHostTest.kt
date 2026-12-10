package io.legado.app.core.host.personpanel

import io.legado.app.core.host.personpanel.PanelEvent
import io.legado.app.core.host.personpanel.PanelMark
import io.legado.app.core.host.personpanel.PanelStage
import io.legado.app.core.host.personpanel.PersonPanelHost
import io.legado.app.core.host.personpanel.PersonPanelStats
import io.legado.app.core.host.personpanel.PersonRef
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 人物面板状态机单测：逐条对照派单 §4 判据，断言均为具体值——改坏行为即变红。
 */
class PersonPanelHostTest {

    private fun person(
        id: String,
        name: String,
        aliases: List<String> = emptyList(),
        first: Int? = null,
        last: Int? = null,
        relations: List<String> = emptyList(),
    ): PersonRef = PersonRef(id, name, aliases, first, last, relations)

    private fun hostWith(vararg people: PersonRef): PersonPanelHost {
        val h = PersonPanelHost()
        h.dispatch(PanelEvent.DataReady(people.toList()))
        return h
    }

    @Test
    fun `same name group maps name to ids ordered by first chapter`() {
        val h = hostWith(
            person("p1", "林冲", first = 3, last = 9),
            person("p2", "林冲", first = 1, last = 7),
        )
        assertEquals(mapOf("林冲" to listOf("p2", "p1")), h.state.sameNameGroups)
    }

    @Test
    fun `group sorts null first chapter last then id`() {
        val h = hostWith(
            person("p1", "宋江", first = null, last = 4),
            person("p2", "宋江", first = 2, last = 8),
        )
        assertEquals(listOf("p2", "p1"), h.state.sameNameGroups["宋江"])
    }

    @Test
    fun `select known id sets selected id`() {
        val h = hostWith(person("p1", "吴用"), person("p2", "李逵"))
        h.dispatch(PanelEvent.Select("p2"))
        assertEquals("p2", h.state.selectedId)
    }

    @Test
    fun `select unknown id invalid and keeps selected id`() {
        val h = hostWith(person("p1", "吴用"))
        h.dispatch(PanelEvent.Select("p1"))
        h.dispatch(PanelEvent.Select("nope"))
        assertEquals(PanelMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
        assertEquals("p1", h.state.selectedId)
    }

    @Test
    fun `relation filter shows direct relations both directions`() {
        val h = hostWith(
            person("a", "甲", relations = listOf("b")),
            person("b", "乙"),
            person("c", "丙", relations = listOf("a")),
            person("d", "丁"),
        )
        h.dispatch(PanelEvent.FilterRelation("a"))
        assertEquals(setOf("b", "c"), h.state.persons.map { it.id }.toSet())
    }

    @Test
    fun `relation filter zero results empty with reason`() {
        val h = hostWith(person("a", "甲"), person("b", "乙"))
        h.dispatch(PanelEvent.FilterRelation("a"))
        assertEquals(PanelStage.Empty, h.stage)
        assertEquals(PersonPanelHost.REASON_NO_RELATION, h.reason)
    }

    @Test
    fun `missing chapter persons retained and counted`() {
        val h = hostWith(
            person("p1", "公孙", first = null, last = 5),
            person("p2", "秦明", first = 2, last = null),
            person("p3", "黄信", first = 1, last = 3),
        )
        assertEquals(3, h.state.persons.size)
        assertEquals(2, h.stats.missingChapterCount)
        assertEquals(PanelStage.Degraded, h.stage)
    }

    @Test
    fun `clamp last chapter below first and count clamped`() {
        val h = hostWith(person("p1", "史进", first = 5, last = 2))
        assertEquals(1, h.stats.clampedCount)
        val kept = h.state.persons.first()
        assertEquals(5, kept.firstChapter)
        assertEquals(5, kept.lastChapter)
    }

    @Test
    fun `alias duplicates kept once and counted deduped`() {
        val h = hostWith(person("p1", "鲁智深", aliases = listOf("花和尚", "花和尚", "鲁达")))
        assertEquals(listOf("花和尚", "鲁达"), h.state.persons.first().aliases)
        assertEquals(1, h.stats.dedupedCount)
    }

    @Test
    fun `alias name does not enter same name group`() {
        val h = hostWith(
            person("p1", "林冲", aliases = listOf("云")),
            person("p2", "关胜", aliases = listOf("云")),
        )
        assertTrue(h.state.sameNameGroups.isEmpty())
    }

    @Test
    fun `clear filter restores full list`() {
        val h = hostWith(
            person("a", "甲", relations = listOf("b")),
            person("b", "乙"),
            person("d", "丁"),
        )
        h.dispatch(PanelEvent.FilterRelation("a"))
        assertEquals(1, h.state.persons.size)
        h.dispatch(PanelEvent.ClearFilter)
        assertEquals(3, h.state.persons.size)
        assertNull(h.state.relationFilter)
    }

    @Test
    fun `reset clears persons selection and filter`() {
        val h = hostWith(person("p1", "吴用"), person("p2", "李逵"))
        h.dispatch(PanelEvent.Select("p2"))
        h.dispatch(PanelEvent.Reset)
        assertEquals(PanelStage.Empty, h.stage)
        assertTrue(h.state.persons.isEmpty())
        assertNull(h.state.selectedId)
        assertNull(h.state.relationFilter)
        assertTrue(h.state.sameNameGroups.isEmpty())
    }

    @Test
    fun `data missing fails with reason`() {
        val h = hostWith(person("p1", "吴用"))
        h.dispatch(PanelEvent.DataMissing("人物源断了"))
        assertEquals(PanelStage.Failed, h.stage)
        assertEquals("人物源断了", h.reason)
    }

    @Test
    fun `degraded stage when clamped`() {
        val h = hostWith(person("p1", "史进", first = 5, last = 2))
        assertEquals(PanelStage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = hostWith(
            person("p1", "吴用", first = 5, last = 2),
            person("p2", "李逵", aliases = listOf("黑旋风", "黑旋风")),
        )
        h.dispatch(PanelEvent.Select("nope"))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["dedupedCount"])
        assertEquals(1, snap["invalidCount"])
        val empty = PersonPanelStats.Empty.snapshot()
        assertTrue(empty.values.all { it == 0 })
    }

    @Test
    fun `singleton name absent from groups`() {
        val h = hostWith(person("p1", "吴用"), person("p2", "李逵"))
        assertTrue(h.state.sameNameGroups.isEmpty())
    }

    @Test
    fun `failed stage actions invalid and keep failed`() {
        val h = hostWith(person("p1", "吴用"))
        h.dispatch(PanelEvent.DataMissing("人物源断了"))
        h.dispatch(PanelEvent.Select("p1"))
        h.dispatch(PanelEvent.FilterRelation("p1"))
        assertEquals(PanelStage.Failed, h.stage)
        assertEquals(PanelMark.INVALID, h.lastMark)
        assertEquals(2, h.stats.invalidCount)
        assertEquals("人物源断了", h.reason)
    }

    @Test
    fun `ready state filter anchor excluded`() {
        val h = hostWith(
            person("a", "甲", relations = listOf("b")),
            person("b", "乙"),
            person("c", "丙"),
        )
        // 依主件 KDoc 判据四态：缺章（首/末章 null）落 Degraded；本 fixture 三人均缺章，stage 为 Degraded，锚点排除口径不受影响。
        assertEquals(PanelStage.Degraded, h.stage)
        h.dispatch(PanelEvent.FilterRelation("a"))
        assertEquals("a", h.state.relationFilter)
        assertEquals(listOf("b"), h.state.persons.map { it.id })
    }
}
