package io.legado.app.core.bubble

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * [computeBubbleExtras] 单测：三次同场排序、仅一次首末同处、单字名前缀空表、
 * 空序列、topN=0、无同场空表，外加词表命中前缀收口。纯 JVM，只用 org.junit。
 */
class BubbleExtrasTest {

    private fun occurrence(name: String, chapter: Int, line: Int) =
        name to Appearance(chapter, line)

    @Test
    fun `three shared chapters sort by cooccurrence desc then name dictionary`() {
        val occurrences = listOf(
            occurrence("刘备", 0, 1),
            occurrence("刘备", 1, 2),
            occurrence("刘备", 2, 3),
            occurrence("关羽", 0, 4),
            occurrence("关羽", 1, 5),
            occurrence("张飞", 0, 6),
            occurrence("张飞", 1, 7),
            occurrence("赵云", 2, 8),
        )

        val extras = computeBubbleExtras(
            occurrences = occurrences,
            partnersOf = { listOf("关羽", "张飞", "赵云", "刘备") },
            lexiconMaxMatch = { null },
        )

        assertEquals(listOf("关羽", "张飞", "赵云"), extras.sameScenePartners)
        assertEquals(Appearance(0, 1), extras.first)
        assertEquals(Appearance(2, 3), extras.last)
    }

    @Test
    fun `single occurrence first equals last`() {
        val extras = computeBubbleExtras(
            occurrences = listOf(occurrence("诸葛亮", 0, 5)),
            partnersOf = { emptyList() },
            lexiconMaxMatch = { null },
        )

        assertEquals(Appearance(0, 5), extras.first)
        assertEquals(Appearance(0, 5), extras.last)
        assertEquals(emptyList<String>(), extras.sameScenePartners)
        assertEquals(emptyList<String>(), extras.commonPrefixes)
    }

    @Test
    fun `single character name yields empty prefix list`() {
        val extras = computeBubbleExtras(
            occurrences = listOf(occurrence("亮", 3, 9)),
            partnersOf = { emptyList() },
            lexiconMaxMatch = { "亮" },
        )

        assertEquals(emptyList<String>(), extras.commonPrefixes)
    }

    @Test
    fun `empty sequence returns null first last and empty lists`() {
        val extras = computeBubbleExtras(
            occurrences = emptyList(),
            partnersOf = { emptyList() },
            lexiconMaxMatch = { null },
        )

        assertNull(extras.first)
        assertNull(extras.last)
        assertEquals(emptyList<String>(), extras.sameScenePartners)
        assertEquals(emptyList<String>(), extras.commonPrefixes)
    }

    @Test
    fun `topN zero returns empty partner list`() {
        val occurrences = listOf(
            occurrence("刘备", 0, 1),
            occurrence("关羽", 0, 4),
        )

        val extras = computeBubbleExtras(
            occurrences = occurrences,
            partnersOf = { listOf("关羽") },
            lexiconMaxMatch = { null },
            topN = 0,
        )

        assertEquals(emptyList<String>(), extras.sameScenePartners)
    }

    @Test
    fun `no shared chapter returns empty list without placeholder`() {
        val occurrences = listOf(
            occurrence("刘备", 0, 1),
            occurrence("马超", 5, 2),
        )

        val extras = computeBubbleExtras(
            occurrences = occurrences,
            partnersOf = { listOf("马超") },
            lexiconMaxMatch = { null },
        )

        assertEquals(emptyList<String>(), extras.sameScenePartners)
    }

    @Test
    fun `lexicon matched longest prefix collected as single entry`() {
        val extras = computeBubbleExtras(
            occurrences = listOf(occurrence("司马", 1, 1)),
            partnersOf = { emptyList() },
            lexiconMaxMatch = { "司马" },
        )

        assertEquals(listOf("司马"), extras.commonPrefixes)
    }
}
