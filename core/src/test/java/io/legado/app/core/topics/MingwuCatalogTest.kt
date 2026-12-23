package io.legado.app.core.topics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [MingwuCatalog] 名物条目与纯函数索引单测（纯 JVM，只用 org.junit）。
 * 覆盖：正名 / 别名同 id 命中、空目录、别名与正名同名合法、跨条目别名冲突抛错、
 * 首见章次可空保留。
 */
class MingwuCatalogTest {

    private fun sword() = MingwuItem(
        id = "w1",
        category = "器物",
        canonical = "剑",
        aliases = listOf("宝剑", "长剑"),
        gloss = "古代短兵器",
        source = "《说文解字》",
        firstChapter = 14,
    )

    @Test
    fun `正名与别名查到同一条目 id`() {
        // 红点：别名未入索引或指向别的条目，id 断言红。
        val catalog = MingwuCatalog.build(listOf(sword()))
        assertEquals("w1", catalog.lookup("剑")?.id)
        assertEquals("w1", catalog.lookup("宝剑")?.id)
        assertEquals("w1", catalog.lookup("长剑")?.id)
        assertEquals("古代短兵器", catalog.lookup("宝剑")?.gloss)
    }

    @Test
    fun `空目录查询未命中返 null`() {
        // 红点：空表抛异常或返兜底条目，null / 空清单断言红。
        val catalog = MingwuCatalog.build(emptyList())
        assertTrue(catalog.items.isEmpty())
        assertTrue(catalog.byName.isEmpty())
        assertNull(catalog.lookup("任意称谓"))
    }

    @Test
    fun `别名与正名同名单条合法不抛错`() {
        // 红点：同条目内同名别名被当成冲突抛出，断言红。
        val item = MingwuItem(
            id = "w9",
            category = "器物",
            canonical = "弓",
            aliases = listOf("弓"),
            gloss = "远射兵器",
            source = "《周礼》",
            firstChapter = null,
        )
        val catalog = MingwuCatalog.build(listOf(item))
        assertEquals("w9", catalog.lookup("弓")?.id)
        assertNull(catalog.lookup("w9")?.firstChapter)
    }

    @Test
    fun `跨条目别名冲突抛非法参数并点名双方`() {
        // 红点：后写覆盖先写而不抛错，或异常消息不含冲突称谓 / 双方 id，断言红。
        val left = sword()
        val right = MingwuItem(
            id = "w2",
            category = "器物",
            canonical = "刀",
            aliases = listOf("宝剑", "宝刀"),
            gloss = "短柄兵器",
            source = "《说文》",
            firstChapter = 6,
        )
        val error = assertThrows(IllegalArgumentException::class.java) {
            MingwuCatalog.build(listOf(left, right))
        }
        assertTrue(error.message.orEmpty().contains("宝剑"))
        assertTrue(error.message.orEmpty().contains("w1"))
        assertTrue(error.message.orEmpty().contains("w2"))
    }

    @Test
    fun `纯空白别名段不入索引`() {
        // 红点：空白别名段占索引键，lookup 空串命中，键数 / null 断言红。
        val item = MingwuItem(
            id = "w4",
            category = "器物",
            canonical = "鼎",
            aliases = listOf("", "  "),
            gloss = "礼器",
            source = "《仪礼》",
            firstChapter = 3,
        )
        val catalog = MingwuCatalog.build(listOf(item))
        assertEquals(1, catalog.byName.size)
        assertNull(catalog.lookup(""))
        assertEquals("w4", catalog.lookup("鼎")?.id)
    }

    @Test
    fun `首见章次可空条目字段原样保留`() {
        // 红点：null 章次被填默认值，字段断言红。
        val item = MingwuItem(
            id = "w3",
            category = "草木",
            canonical = "梅",
            aliases = emptyList(),
            gloss = "落叶乔木",
            source = "《诗经》",
            firstChapter = null,
        )
        val catalog = MingwuCatalog.build(listOf(item))
        assertNull(catalog.lookup("梅")?.firstChapter)
        assertEquals("草木", catalog.lookup("梅")?.category)
    }
}
