package io.legado.app.core.chronicle

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * [extractCooccurrence] 单测：两段各两实体配对与首现位置、同段重复累加计数、
 * 空输入边界、window=0 仅同段、单段、count 降序与同数字典序稳定、全同实体去自配。
 * 纯 JVM，只用 org.junit。
 */
class CooccurrenceTest {

    private fun pair(
        a: String,
        b: String,
        count: Int,
        firstDoc: Int,
        firstPos: Int,
    ) = CooccurPair(a = a, b = b, count = count, firstDoc = firstDoc, firstPos = firstPos)

    @Test
    fun `two paragraphs each two entities pair with first position`() {
        val docs = listOf(
            listOf("刘备 关羽", "张飞 赵云"),
        )
        val entities = setOf("刘备", "关羽", "张飞", "赵云")

        val result = extractCooccurrence(docs, entities, window = 1)

        assertEquals(
            listOf(
                pair("关羽", "刘备", 1, 0, 0),
                pair("关羽", "张飞", 1, 0, 0),
                pair("关羽", "赵云", 1, 0, 0),
                pair("刘备", "张飞", 1, 0, 0),
                pair("刘备", "赵云", 1, 0, 0),
                pair("张飞", "赵云", 1, 0, 1),
            ),
            result,
        )
    }

    @Test
    fun `same entities repeated across paragraphs accumulate count`() {
        val docs = listOf(
            listOf("刘备 关羽", "刘备 关羽"),
        )
        val entities = setOf("刘备", "关羽")

        val result = extractCooccurrence(docs, entities, window = 0)

        assertEquals(listOf(pair("关羽", "刘备", 2, 0, 0)), result)
    }

    @Test
    fun `empty docs or empty entities return empty list`() {
        val entities = setOf("刘备", "关羽")

        assertEquals(emptyList<CooccurPair>(), extractCooccurrence(emptyList(), entities))
        assertEquals(emptyList<CooccurPair>(), extractCooccurrence(listOf(emptyList()), entities))
        assertEquals(emptyList<CooccurPair>(), extractCooccurrence(listOf(listOf("刘备 关羽")), emptySet()))
    }

    @Test
    fun `window zero pairs only within same paragraph`() {
        val docs = listOf(
            listOf("刘备 关羽", "张飞 赵云"),
        )
        val entities = setOf("刘备", "关羽", "张飞", "赵云")

        val result = extractCooccurrence(docs, entities, window = 0)

        assertEquals(
            listOf(
                pair("关羽", "刘备", 1, 0, 0),
                pair("张飞", "赵云", 1, 0, 1),
            ),
            result,
        )
    }

    @Test
    fun `single paragraph pairs all entity combinations`() {
        val docs = listOf(
            listOf("刘备 关羽 张飞"),
        )
        val entities = setOf("刘备", "关羽", "张飞")

        val result = extractCooccurrence(docs, entities)

        assertEquals(
            listOf(
                pair("关羽", "刘备", 1, 0, 0),
                pair("关羽", "张飞", 1, 0, 0),
                pair("刘备", "张飞", 1, 0, 0),
            ),
            result,
        )
    }

    @Test
    fun `sort by count desc then dictionary order stable`() {
        val docs = listOf(
            listOf("刘备 关羽", "刘备 关羽", "张飞 赵云"),
        )
        val entities = setOf("刘备", "关羽", "张飞", "赵云")

        val result = extractCooccurrence(docs, entities, window = 1)

        assertEquals(
            listOf(
                pair("关羽", "刘备", 3, 0, 0),
                pair("关羽", "张飞", 1, 0, 1),
                pair("关羽", "赵云", 1, 0, 1),
                pair("刘备", "张飞", 1, 0, 1),
                pair("刘备", "赵云", 1, 0, 1),
                pair("张飞", "赵云", 1, 0, 2),
            ),
            result,
        )
    }

    @Test
    fun `all entities identical produces no self pair`() {
        val docs = listOf(
            listOf("刘备 刘备"),
        )
        val entities = setOf("刘备")

        assertEquals(emptyList<CooccurPair>(), extractCooccurrence(docs, entities))
    }
}
