package io.legado.app.help.word5

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 字词五表统一查询口 [Word5Query] 单测。
 *
 * 覆盖：
 * - 人物主表 / 别名表：本名与字号称谓各命中一条，实体回指同一人物主键；
 * - 逐章出场表：种子出场记录可按人物查到书 / 章 / 首见句；
 * - 字词：字表、词表、典故词表各命中一条种子条目；
 * - 地名表：种子地名实体命中；
 * - 容错：空串返回空列表，未收录词不抛异常、不编造命中。
 *
 * 本测试只走各表内嵌种子，不读 assets、不依赖 Android Context。
 */
class Word5QueryTest {

    @Test
    fun `本名命中人物主表`() {
        val hits = Word5Query.lookup("孔子")
        val person = hits.firstOrNull { it.table == Word5Table.PERSON }
        assertNotNull("「孔子」应命中人物主表", person)
        assertEquals("seed:kongzi", person!!.entityId)
        assertEquals("孔子", person.label)
    }

    @Test
    fun `称谓归并命中别名表`() {
        val hits = Word5Query.lookup("孔丘")
        val alias = hits.firstOrNull { it.table == Word5Table.PERSON_ALIAS }
        assertNotNull("「孔丘」应经别名归并命中", alias)
        assertEquals("seed:kongzi", alias!!.entityId)
        assertEquals("孔子", alias.label)
    }

    @Test
    fun `人物可查到逐章出场记录`() {
        val hits = Word5Query.lookup("孔子")
        val appearance = hits.firstOrNull { it.table == Word5Table.APPEARANCE }
        assertNotNull("「孔子」应能查到出场记录", appearance)
        assertEquals("seed:kongzi", appearance!!.entityId)
        assertTrue(appearance.label.contains("史记"))
        assertTrue(appearance.detail.isNotBlank())
    }

    @Test
    fun `单字命中字表`() {
        val hits = Word5Query.lookup("天")
        val char = hits.firstOrNull { it.table == Word5Table.CHAR }
        assertNotNull("「天」应命中字表", char)
        assertEquals("天", char!!.entityId)
        assertTrue(char.detail.isNotBlank())
    }

    @Test
    fun `双字词命中词表`() {
        val hits = Word5Query.lookup("君子")
        val word = hits.firstOrNull { it.table == Word5Table.WORD }
        assertNotNull("「君子」应命中词表", word)
        assertEquals("君子", word!!.entityId)
    }

    @Test
    fun `典故词命中典故表`() {
        val hits = Word5Query.lookup("投笔从戎")
        val allusion = hits.firstOrNull { it.table == Word5Table.ALLUSION }
        assertNotNull("「投笔从戎」应命中典故表", allusion)
        assertEquals("投笔从戎", allusion!!.label)
    }

    @Test
    fun `地名命中地名表`() {
        val hits = Word5Query.lookup("长安")
        val place = hits.firstOrNull { it.table == Word5Table.PLACE }
        assertNotNull("「长安」应命中地名表", place)
        assertNotNull(place!!.entityId)
    }

    @Test
    fun `空串返回空列表 不抛`() {
        assertTrue(Word5Query.lookup("").isEmpty())
        assertTrue(Word5Query.lookup("   ").isEmpty())
    }

    @Test
    fun `未收录词查不到 不抛异常不编造`() {
        val hits = Word5Query.lookup("龘齉靐")
        assertTrue("未收录词不应产生命中，实际 ${hits.map { it.table }}", hits.isEmpty())
    }
}
