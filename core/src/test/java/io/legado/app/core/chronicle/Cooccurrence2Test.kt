package io.legado.app.core.chronicle

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [Cooccurrence2.extractCooccurrence2] 单测：两段各两实体配对与计数、同实体重复累加、
 * 空输入边界、window=0 仅同段。纯 JVM，只用 org.junit。
 */
class Cooccurrence2Test {

    private fun pair(a: String, b: String, count: Int) = CooccurPair2(
        a = a,
        b = b,
        count = count,
        firstDoc = 0,
        firstPos = 0,
    )

    @Test
    fun `two paragraphs with two entities each pair and count events`() {
        val docs = listOf(
            listOf("刘备关羽", "关羽张飞"),
        )
        val entities = setOf("刘备", "关羽", "张飞")

        val pairs = Cooccurrence2.extractCooccurrence2(docs, entities, window = 1)
        assertEquals(3, pairs.size)

        val liuGuan = pairs.first { it.a == "关羽" && it.b == "刘备" }
        assertEquals(2, liuGuan.count)
        assertEquals(0, liuGuan.firstDoc)
        assertEquals(0, liuGuan.firstPos)

        val guanZhang = pairs.first { it.a == "关羽" && it.b == "张飞" }
        assertEquals(2, guanZhang.count)

        val liuZhang = pairs.first { it.a == "刘备" && it.b == "张飞" }
        assertEquals(1, liuZhang.count)
    }

    @Test
    fun `same pair repeated across paragraphs accumulates into one row`() {
        val docs = listOf(
            listOf("刘备关羽", "刘备关羽"),
        )
        val entities = setOf("刘备", "关羽")

        val pairs = Cooccurrence2.extractCooccurrence2(docs, entities, window = 0)
        assertEquals(1, pairs.size)
        assertEquals(pair("关羽", "刘备", 2), pairs[0])
    }

    @Test
    fun `empty documents or empty entity table yield empty list`() {
        assertTrue(Cooccurrence2.extractCooccurrence2(emptyList(), setOf("刘备")).isEmpty())
        assertTrue(Cooccurrence2.extractCooccurrence2(listOf(listOf("刘备")), emptySet()).isEmpty())
    }

    @Test
    fun `window zero pairs only within the same paragraph`() {
        val docs = listOf(
            listOf("刘备", "关羽"),
        )
        val entities = setOf("刘备", "关羽")

        assertTrue(Cooccurrence2.extractCooccurrence2(docs, entities, window = 0).isEmpty())
    }

    @Test
    fun `single paragraph pairs every entity against the others`() {
        val docs = listOf(
            listOf("刘备关羽张飞"),
        )
        val entities = setOf("刘备", "关羽", "张飞")

        val pairs = Cooccurrence2.extractCooccurrence2(docs, entities)
        assertEquals(3, pairs.size)
    }

    @Test
    fun `self pair never emitted when only one entity repeats`() {
        val docs = listOf(
            listOf("刘备"),
            listOf("刘备"),
        )
        val entities = setOf("刘备")

        assertTrue(Cooccurrence2.extractCooccurrence2(docs, entities).isEmpty())
    }
}
