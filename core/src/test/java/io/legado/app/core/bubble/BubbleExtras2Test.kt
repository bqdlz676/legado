package io.legado.app.core.bubble

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * [computeBubbleExtras2] 单测：三次同场排序、仅一次首末同处、单字名前缀空、
 * 空序列、topN=0 边界，外加本人写法不入同场反例。纯 JVM，只用 org.junit。
 */
class BubbleExtras2Test {

    private fun appear(chapter: Int, line: Int) = Appearance2(chapter, line)

    @Test
    fun `three shared chapters rank partners by shared chapter count`() {
        val occurrences = listOf(
            "刘备" to appear(1, 1),
            "刘备" to appear(2, 1),
            "刘备" to appear(3, 1),
            "关羽" to appear(1, 2),
            "关羽" to appear(2, 2),
            "张飞" to appear(2, 3),
            "赵云" to appear(5, 1),
        )
        val extras = computeBubbleExtras2(
            occurrences = occurrences,
            partnersOf = { _ -> listOf("关羽", "张飞", "赵云") },
            lexiconMaxMatch = { null },
        )

        assertEquals(listOf("关羽", "张飞"), extras.sameScenePartners)
        assertEquals(1, extras.first!!.chapterIndex)
        assertEquals(3, extras.last!!.chapterIndex)
    }

    @Test
    fun `single occurrence makes first and last the same`() {
        val occurrences = listOf("刘备" to appear(1, 3))
        val extras = computeBubbleExtras2(
            occurrences = occurrences,
            partnersOf = { emptyList() },
            lexiconMaxMatch = { null },
        )

        assertEquals(extras.first, extras.last)
        assertEquals(1, extras.first!!.chapterIndex)
        assertEquals(3, extras.first!!.lineIndex)
    }

    @Test
    fun `single character name yields empty prefix list`() {
        val occurrences = listOf("备" to appear(1, 1))
        val extras = computeBubbleExtras2(
            occurrences = occurrences,
            partnersOf = { emptyList() },
            lexiconMaxMatch = { "备" },
        )

        assertEquals(emptyList<String>(), extras.commonPrefixes)
    }

    @Test
    fun `empty sequence returns null positions and empty lists`() {
        val extras = computeBubbleExtras2(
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
    fun `topN zero truncates partners to empty`() {
        val occurrences = listOf(
            "刘备" to appear(1, 1),
            "关羽" to appear(1, 2),
        )
        val extras = computeBubbleExtras2(
            occurrences = occurrences,
            partnersOf = { listOf("关羽") },
            lexiconMaxMatch = { null },
            topN = 0,
        )

        assertEquals(emptyList<String>(), extras.sameScenePartners)
    }

    @Test
    fun `target own name never enters partner list`() {
        val occurrences = listOf(
            "刘备" to appear(1, 1),
            "关羽" to appear(1, 2),
        )
        val extras = computeBubbleExtras2(
            occurrences = occurrences,
            partnersOf = { listOf("刘备") },
            lexiconMaxMatch = { null },
        )

        assertEquals(emptyList<String>(), extras.sameScenePartners)
    }
}
