package io.legado.app.core.relation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * D15 现代文动词打标单测：十个逐字动词的标签 / 样式档位、未命中回落 null、
 * 多字词占先、空区间兜底。
 */
class ModernRelationTagsTest {

    private fun label(between: String) = ModernRelationTags.labelOf(between)

    @Test
    fun `爱慕情缘类动词落铜色亲近档`() {
        assertEquals("爱慕/情缘", label("她深爱他")?.label)
        assertEquals(RelationStyle.CO_PRESENT, label("她深爱他")?.style)
        assertEquals("爱慕/情缘", label("向她求婚")?.label)
        assertEquals(RelationStyle.CO_PRESENT, label("向她求婚")?.style)
    }

    @Test
    fun `庇护亲近类动词落铜色亲近档`() {
        assertEquals("庇护/亲近", label("舍命救下")?.label)
        assertEquals(RelationStyle.CO_PRESENT, label("舍命救下")?.style)
        assertEquals("庇护/亲近", label("一直保护他")?.label)
        assertEquals(RelationStyle.CO_PRESENT, label("一直保护他")?.style)
        assertEquals("庇护/亲近", label("悉心照顾")?.label)
        assertEquals(RelationStyle.CO_PRESENT, label("悉心照顾")?.style)
    }

    @Test
    fun `敌对类动词落朱砂虚线档`() {
        assertEquals("敌对", label("心怀恨意")?.label)
        assertEquals(RelationStyle.ADVERSARY, label("心怀恨意")?.style)
        assertEquals("敌对", label("拔剑杀之")?.label)
        assertEquals(RelationStyle.ADVERSARY, label("拔剑杀之")?.style)
        assertEquals("敌对", label("临阵背叛")?.label)
        assertEquals(RelationStyle.ADVERSARY, label("临阵背叛")?.style)
        assertEquals("敌对", label("设局陷害")?.label)
        assertEquals(RelationStyle.ADVERSARY, label("设局陷害")?.style)
    }

    @Test
    fun `追一词两语境一期归敌对弱标`() {
        assertEquals("追赶/敌对", label("策马追赶")?.label)
        assertEquals(RelationStyle.ADVERSARY, label("策马追赶")?.style)
    }

    @Test
    fun `无动词命中返回null由装配层回落同现`() {
        assertNull(label("两人相对而坐"))
        assertNull(label(""))
    }

    @Test
    fun `求婚多字词先于单字命中不误伤`() {
        val hit = label("当众求婚")
        assertEquals("爱慕/情缘", hit?.label)
        assertEquals(RelationStyle.CO_PRESENT, hit?.style)
    }
}
