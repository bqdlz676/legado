package io.legado.app.help

import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * W911 · 共享 JSON 抽取扩展单测：搬迁自 cpc / marx 两份逐字重复的私有实现，
 * 断言空值 / 缺键 / 非 primitive / 0 / 非数字 / 数组剔除口径与原实现一致。
 * 纯 JVM，只用 Gson 与 org.junit，不触 Android 运行时。
 */
class TopicJsonTest {

    private fun obj(json: String) = JsonParser.parseString(json).asJsonObject

    /** 标量回落：缺键、空白串、非 primitive、0、非数字、对象一律落 null。 */
    @Test
    fun `scalar fallbacks match the original private implementations`() {
        val o = obj(
            """
            {"name":"  ", "note":"山水", "year":0, "age":"三", "tags":{"x":1}}
            """.trimIndent()
        )
        assertNull(o.strOrNull("missing"))
        assertNull(o.strOrNull("name"))
        assertEquals("山水", o.strOrNull("note"))
        assertNull(o.strOrNull("tags"))

        assertNull(o.intOrNull("missing"))
        assertNull(o.intOrNull("year"))
        assertNull(o.intOrNull("age"))
        assertNull(o.intOrNull("tags"))
    }

    /** 字符串数组：空白项 / null / 对象剔除；数字按其 asString 保留；非数组返空表。 */
    @Test
    fun `string list drops blank null and non-primitive entries`() {
        val o = obj(
            """
            {"tags":["松", "  ", null, {"x":1}, 5], "note":"山水"}
            """.trimIndent()
        )
        assertEquals(listOf("松", "5"), o.jsonStringList("tags"))
        assertEquals(emptyList<String>(), o.jsonStringList("missing"))
        assertEquals(emptyList<String>(), o.jsonStringList("note"))
    }
}
