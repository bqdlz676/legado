package io.legado.app.core.timeline.topic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [PersonPresence] 章回人物出场单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖：查不到人物返 null / 空表不崩、回目边界 0 与 121 返空表、四块结构归一
 * （三国无 canonical、西游 surface 与 canonical 分离）、别名槽位可查、回目区间。
 * 每条用例标注「改坏哪条归一规则会让它红」。
 */
class PersonPresenceTest {

    /** 样本：三国两条回目记录；西游一条 surface / canonical 分离记录。 */
    private val personSample = """
        {
          "schema": 1,
          "books": [
            {"book":"罗贯中·三国演义","chapters":120,"people":2,"events":[
              {"book":"罗贯中·三国演义","chapter":1,"paragraph":7,"personId":"l1-0134","surface":"汉景帝","aliasOf":"l1-0134","source":"第1回","hits":1},
              {"book":"罗贯中·三国演义","chapter":5,"paragraph":2,"personId":"l1-0201","surface":"刘备","aliasOf":null,"source":"第5回","hits":1}
            ]},
            {"book":"吴承恩·西游记","chapters":100,"people":1,"events":[
              {"book":"吴承恩·西游记","chapter":1,"line":19,"paragraph":7,"personId":"l1-0317","surface":"十洲","aliasOf":"l1-0317","canonical":"仇英","event":"起居","excerpt":"此山乃十洲之祖脉","battle":null,"source":"第1回","hits":1}
            ]}
          ]
        }
    """.trimIndent()

    /** 装配样本。 */
    private fun load() = PersonPresence.fromText(personSample)

    /** 书内人物查不到：返 null 区间；某回人物返空表，不崩。 */
    @Test
    fun `查不到人物 返null区间与空表`() {
        // 红点：未命中抛异常，或造空区间 / 空人物名占位，断言红。
        val presence = load()
        assertNull("未登记人物返 null", presence.presenceOf("路人甲", "罗贯中·三国演义"))
        assertEquals("未知书人物返空表", 0, presence.personsIn("不存在的书", 3).size)
    }

    /** 回目边界：0 与超出总回目 121 一律返空表。 */
    @Test
    fun `回目边界 零与一百二十一 返空表`() {
        val presence = load()
        assertEquals("回目 0 越界返空表", 0, presence.personsIn("罗贯中·三国演义", 0).size)
        assertEquals("回目 121 越界返空表", 0, presence.personsIn("罗贯中·三国演义", 121).size)
        assertEquals("西游回目 121 越界返空表", 0, presence.personsIn("吴承恩·西游记", 121).size)
    }

    /** 四块归一：西游 canonical 正名可查，回目区间收口到首末回。 */
    @Test
    fun `四块归一 canonical正名命中回目区间`() {
        // 红点：canonical 槽位未参与归一，或区间首末回取错，断言红。
        val presence = load()
        val span = presence.presenceOf("仇英", "吴承恩·西游记")
        assertEquals("首回", 1, span?.firstChapter)
        assertEquals("末回", 1, span?.lastChapter)
        assertEquals("仇英", span?.person)
    }

    /** 别名 / 词面槽位同样可查：按 surface「十洲」回读同一回目区间。 */
    @Test
    fun `别名词面槽位 可回读同一区间`() {
        val presence = load()
        val span = presence.presenceOf("十洲", "吴承恩·西游记")
        assertEquals(1, span?.firstChapter)
        assertEquals(1, span?.lastChapter)
    }

    /** 回目人物清单：按回目取出去重升序人物名。 */
    @Test
    fun `回目人物清单 去重升序`() {
        val presence = load()
        assertEquals(listOf("汉景帝"), presence.personsIn("罗贯中·三国演义", 1))
        assertEquals(listOf("刘备"), presence.personsIn("罗贯中·三国演义", 5))
        assertEquals(listOf("仇英"), presence.personsIn("吴承恩·西游记", 1))
    }

    /** 书名短键回落：传「三国演义」子串也能定位到原串键。 */
    @Test
    fun `书名短键 子串回落命中`() {
        val presence = load()
        val span = presence.presenceOf("刘备", "三国演义")
        assertEquals(5, span?.firstChapter)
        assertTrue(presence.bookKeys.any { it.contains("三国") })
    }

    /** 缺件降级：文本缺失返空表，不崩。 */
    @Test
    fun `缺件降级 空表不崩`() {
        val presence = PersonPresence.fromText(null)
        assertEquals(0, presence.bookKeys.size)
        assertEquals(0, presence.personsIn("书", 1).size)
        assertNull(presence.presenceOf("人", "书"))
    }
}
