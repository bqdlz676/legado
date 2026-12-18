package io.legado.app.ui.map.sandbox

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 读取器边界单测：脏数据、类型漂移、重复 id。
 *
 * 为什么单独一个文件：这批用例的共同点是「数据长得像但其实不合法」，
 * 它们最容易在真实书源里出现（手写 JSON、旧版本数据、第三方转换），
 * 也最容易让读取器抛异常把整份数据带崩。
 */
class SandboxSkeletonEdgeTest {

    private fun wrap(places: String, persons: String = "[]"): String = """
        {"schemaVersion":1,"bookKey":"honglou","bookTitle":"红楼梦","places":$places,"persons":$persons,"events":[]}
    """.trimIndent()

    @Test
    fun `places 不是数组时整份作废`() {
        assertNull(SandboxSkeleton.load("""{"schemaVersion":1,"bookKey":"honglou","places":{}}""", "honglou"))
    }

    @Test
    fun `schemaVersion 不是 1 时整份作废`() {
        assertNull(
            SandboxSkeleton.load(
                """{"schemaVersion":2,"bookKey":"honglou","places":[]}""", "honglou",
            ),
        )
    }

    @Test
    fun `type 为空串落 other`() {
        val s = SandboxSkeleton.load(wrap("""[{"id":"p","name":"某处","type":"","x":0,"y":0}]"""), "honglou")
        assertEquals("other", s!!.places[0].type)
        assertEquals(1, s.report.unknownTypes)
    }

    @Test
    fun `aliases 不是数组时按空表`() {
        val persons = """[{"id":"q","name":"某人","aliases":"宝玉","role":"supporting","sourceChapter":1}]"""
        val s = SandboxSkeleton.load(wrap("[]", persons), "honglou")
        assertTrue(s!!.persons[0].aliases.isEmpty())
    }

    @Test
    fun `人物 tags 被解析`() {
        val persons = """
            [{"id":"q","name":"元妃","aliases":[],"role":"supporting","homePlaceId":null,
              "disambiguationKey":null,"sourceChapter":16,"sourceQuote":null,"tags":["宫闱","无定所"]}]
        """.trimIndent()
        val s = SandboxSkeleton.load(wrap("[]", persons), "honglou")
        assertEquals(listOf("宫闱", "无定所"), s!!.persons[0].tags)
        assertNull(s.persons[0].homePlaceId)
    }

    @Test
    fun `事件 order 缺失按零`() {
        val events = """[{"id":"e","name":"某事","placeIds":[],"personIds":[]}]"""
        val text = """
            {"schemaVersion":1,"bookKey":"honglou","places":[{"id":"p","name":"某处","type":"garden","x":0,"y":0}],
             "events":$events}
        """.trimIndent()
        val s = SandboxSkeleton.load(text, "honglou")
        assertEquals(0, s!!.events[0].order)
    }

    @Test
    fun `超大坐标不被拒`() {
        val s = SandboxSkeleton.load(
            wrap("""[{"id":"p","name":"某处","type":"garden","x":1000000000.0,"y":-1000000000.0}]"""),
            "honglou",
        )
        assertEquals(1e9, s!!.places[0].x, 1.0)
    }

    @Test
    fun `重复 id 两条都保留，读取器不去重`() {
        val s = SandboxSkeleton.load(
            wrap(
                """[{"id":"dup","name":"甲","type":"garden","x":0,"y":0},
                    {"id":"dup","name":"乙","type":"garden","x":1,"y":1}]""",
            ),
            "honglou",
        )
        assertEquals(2, s!!.places.size)
    }

    @Test
    fun `geometry 点元素非法被跳过`() {
        val s = SandboxSkeleton.load(
            wrap(
                """[{"id":"p","name":"某处","type":"water","x":0,"y":0,
                     "geometry":{"kind":"polygon","pts":[[0,0],"bad",[1,1]]}}]""",
            ),
            "honglou",
        )
        val g = s!!.places[0].geometry
        assertNotNull(g)
        assertEquals(2, g!!.points.size)
    }

    @Test
    fun `sourceChapter 为字符串数字仍能取到`() {
        val s = SandboxSkeleton.load(
            wrap("""[{"id":"p","name":"某处","type":"garden","x":0,"y":0,"sourceChapter":"12"}]"""),
            "honglou",
        )
        assertEquals(12, s!!.places[0].sourceChapter)
    }
}
