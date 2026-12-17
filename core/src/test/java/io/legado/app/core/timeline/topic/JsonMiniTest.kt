package io.legado.app.core.timeline.topic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [JsonMini] 边界契约单测（纯 JVM，只用 org.junit，无 android import）。
 *
 * 覆盖：嵌套对象 / 数组取值、标准转义还原、字面量与 null 透传、前后空白、
 * 畸形输入返 null 不抛异常、四类视图对非对应类型落空表 / null。
 * 每条用例标注「改坏哪条解析规则会让它红」。
 *
 * 备注：`\uXXXX` 码位解码、大小写 hex、代理对拼接、非法序列收口四条契约见文末新增用例。
 */
class JsonMiniTest {

    /** 嵌套结构：对象套数组再套对象，数字落 Double、串 / 布尔 / null 原样透传。 */
    @Test
    fun `嵌套对象数组 字面量与null透传 数字落Double`() {
        // 红点：数组顺序被打乱、null 被补占位、数字转成 Int 后 num 视图落空，断言红。
        val text = """
            {
              "a": [1, "two", true, null, { "b": false }]
            }
        """.trimIndent()
        val root = JsonMini.parse(text)
        val arr = JsonMini.arr(JsonMini.obj(root)["a"])
        assertEquals("数组五个元素", 5, arr.size)
        assertEquals("整数落 Double", 1.0, JsonMini.num(arr[0])!!, 0.0001)
        assertEquals("字符串原样保留", "two", JsonMini.str(arr[1]))
        assertEquals("true 字面量透传", true, arr[2])
        assertNull("null 字面量透传", arr[3])
        assertEquals("内层对象布尔保留", false, JsonMini.obj(arr[4])["b"])
    }

    /** 引号 / 反斜杠 / 斜杠三种转义还原。 */
    @Test
    fun `标准转义 引号反斜杠斜杠还原`() {
        // 红点：反斜杠被吞、转义引号被当成串闭合，断言红。
        val text = "\"\\\" \\\\ \\/\""
        val expected = "\" \\ /"
        assertEquals("引号反斜杠斜杠还原", expected, JsonMini.str(JsonMini.parse(text)))
    }

    /** 退格 / 换页 / 换行 / 回车 / 制表五种控制转义还原。 */
    @Test
    fun `控制转义 退格换页换行回车制表还原`() {
        // 红点：控制字符泄漏成字面字母，或转义序列未被消费，断言红。
        val text = "\"\\b \\f \\n \\r \\t\""
        val expected = "\b \u000C \n \r \t"
        assertEquals("控制转义还原", expected, JsonMini.str(JsonMini.parse(text)))
    }

    /** 前后空白与键值间空白跳过，不影响取值。 */
    @Test
    fun `前后空白 跳过不影响解析`() {
        // 红点：空白未跳过导致游标错位、键或值读不出来，断言红。
        val text = "  { \"k\" : 1 }  "
        val root = JsonMini.parse(text)
        assertEquals("空白内数字保留", 1.0, JsonMini.num(JsonMini.obj(root)["k"])!!, 0.0001)
    }

    /** 原始多字节字符直通，不做转码拆分。 */
    @Test
    fun `原始多字节字符 直通不拆分`() {
        // 红点：非 ASCII 字符被按字节截断或替换，断言红。
        val root = JsonMini.parse("{\"s\":\"中文\"}")
        assertEquals("中文原样保留", "中文", JsonMini.str(JsonMini.obj(root)["s"]))
    }

    /** 未闭合串：抛异常被入口收口为 null，不穿透。 */
    @Test
    fun `畸形输入 未闭合串返null`() {
        // 红点：串未闭合时异常逃出 parse，用例红。
        assertNull(JsonMini.parse("\"abc"))
    }

    /** 缺冒号：期望分隔符缺位抛异常，入口返 null。 */
    @Test
    fun `畸形输入 缺冒号返null`() {
        // 红点：缺冒号被静默跳过或误当键值，断言红。
        assertNull(JsonMini.parse("{\"a\" 1}"))
    }

    /** 未知转义：不在标准转义表内，抛异常由入口返 null。 */
    @Test
    fun `畸形输入 未知转义返null`() {
        // 红点：非法转义被原样保留而不判失败，断言红。
        assertNull(JsonMini.parse("\"\\x\""))
    }

    /** 空串与纯空白：入口直接返 null，不进解析器。 */
    @Test
    fun `畸形输入 空串纯空白返null`() {
        assertNull(JsonMini.parse(""))
        assertNull(JsonMini.parse("   "))
        assertNull(JsonMini.parse(null))
    }

    /** 截断字面量：拼写不符抛异常，入口返 null。 */
    @Test
    fun `畸形输入 截断字面量返null`() {
        // 红点：残缺 true 被当成 null 或空值放行，断言红。
        assertNull(JsonMini.parse("tru"))
    }

    /** 数组未闭合：游标撞到尾仍未遇 ]，入口收口为 null。 */
    @Test
    fun `畸形输入 数组未闭合返null`() {
        assertNull(JsonMini.parse("[1,"))
    }

    /** 视图落空：非对象返空表，非数组返空表，非串返 null，非数返 null。 */
    @Test
    fun `视图落空 类型不符返空表或null`() {
        // 红点：视图对错误类型抛 ClassCastException 或伪造占位值，断言红。
        assertTrue("串取对象视图落空", JsonMini.obj("x").isEmpty())
        assertTrue("串取数组视图落空", JsonMini.arr("x").isEmpty())
        assertTrue("null 取对象视图落空", JsonMini.obj(null).isEmpty())
        assertTrue("null 取数组视图落空", JsonMini.arr(null).isEmpty())
        assertNull("数字取串视图落空", JsonMini.str(1.0))
        assertNull("串取数视图落空", JsonMini.num("x"))
        assertNull("null 取串视图落空", JsonMini.str(null))
        assertNull("null 取数视图落空", JsonMini.num(null))
    }

    /** 空对象与空数组：直接落空表，不造占位条目。 */
    @Test
    fun `空对象空数组 解析为空表`() {
        // 红点：空容器被当成缺考返 null，或塞入占位元素，断言红。
        assertTrue("空对象落空表", JsonMini.obj(JsonMini.parse("{}")).isEmpty())
        assertTrue("空数组落空表", JsonMini.arr(JsonMini.parse("[]")).isEmpty())
    }

    /** 根级字面量：true / false 原样落布尔。 */
    @Test
    fun `根级字面量 true false 落布尔`() {
        assertEquals("true 落布尔", true, JsonMini.parse("true"))
        assertEquals("false 落布尔", false, JsonMini.parse("false"))
    }

    /** `\uXXXX` 基本解码：BMP 汉字按码位还原，四位 hex 全部被消费。 */
    @Test
    fun `Unicode转义 基本码位解码为汉字`() {
        // 红点：hex 未消费导致字面十六进制泄漏，或码位换算错位，断言红。
        val root = JsonMini.parse("{\"s\":\"\\u4e2d\"}")
        assertEquals("\\u4e2d 解码为 中", "中", JsonMini.str(JsonMini.obj(root)["s"]))
    }

    /** 十六进制大小写均可：大写 A–F 与小写 a–f 同值解码。 */
    @Test
    fun `Unicode转义 大小写hex均可解码`() {
        // 红点：大写或小写某一侧被当成非法字符抛 null，断言红。
        val upper = JsonMini.parse("{\"s\":\"\\u4E2D\"}")
        val lower = JsonMini.parse("{\"s\":\"\\u4e2d\"}")
        assertEquals("大写 hex 解码", "中", JsonMini.str(JsonMini.obj(upper)["s"]))
        assertEquals("小写 hex 解码", "中", JsonMini.str(JsonMini.obj(lower)["s"]))
    }

    /** 代理对：高位 + 低位 `\u` 拼成增补平面 emoji，UTF-16 两 Char 依次落串。 */
    @Test
    fun `Unicode转义 高低位代理对拼成增补字符`() {
        // 红点：第二个 \u 的反斜杠 / u 未消费，或代理对劈成两个孤立代理，断言红。
        val root = JsonMini.parse("{\"s\":\"\\ud83d\\ude00\"}")
        assertEquals("代理对拼成 😀", "😀", JsonMini.str(JsonMini.obj(root)["s"]))
    }

    /** 非法 `\u`：不足四位 / 非 hex / 孤立高位代理，抛异常由入口收口为 null。 */
    @Test
    fun `畸形输入 非法Unicode转义返null`() {
        // 红点：非法 \u 被放行成字面泄漏或落残缺串，断言红。
        assertNull("hex 不足四位返 null", JsonMini.parse("\"\\u4e2\""))
        assertNull("hex 含非 hex 字符返 null", JsonMini.parse("\"\\u4g2d\""))
        assertNull("孤立高位代理返 null", JsonMini.parse("\"\\ud83d\""))
    }
}
