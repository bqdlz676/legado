package io.legado.app.core.topics.catalog

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [TopicJson] Unicode 转义单测（纯 JVM，只用 org.junit，不引 Android / androidx / ui 类型）。
 *
 * 锁四位 hex 大小写校验、高低位代理对拼合、非法转义收口为 Malformed；每条用例标注
 * 「改坏哪条规则会红」。
 */
class TopicJsonTest {

    @Test
    fun `Unicode转义 基本码位解码为汉字`() {
        // 红点：hex 未消费导致字面十六进制泄漏，或码位换算错位，断言红。
        val upper = TopicJson.parse("{\"s\":\"\\u4E2D\"}")
        val lower = TopicJson.parse("{\"s\":\"\\u4e2d\"}")
        assertOkStr(upper, "中")
        assertOkStr(lower, "中")
    }

    @Test
    fun `Unicode转义 高低位代理对拼成增补字符`() {
        // 红点：第二个 \u 的反斜杠 / u 未消费，或代理对劈成两个孤立代理，断言红。
        val root = TopicJson.parse("{\"s\":\"\\ud83d\\ude00\"}")
        assertOkStr(root, "😀")
    }

    @Test
    fun `畸形输入 非法Unicode转义返Malformed`() {
        // 红点：非法 \u 被放行成字面泄漏或落残缺串，断言红。
        assertTrue("hex 不足四位应判畸形", TopicJson.parse("\"\\u4e2\"") is JsonOutcome.Malformed)
        assertTrue("hex 含非 hex 字符应判畸形", TopicJson.parse("\"\\u4g2d\"") is JsonOutcome.Malformed)
        assertTrue("孤立高位代理应判畸形", TopicJson.parse("\"\\ud83d\"") is JsonOutcome.Malformed)
    }

    /** 断言解析成功，且对象内字符串字段 `s` 等于 [expected]。 */
    private fun assertOkStr(outcome: JsonOutcome, expected: String) {
        assertTrue("应解析成功", outcome is JsonOutcome.Ok)
        val root = TopicJson.obj((outcome as JsonOutcome.Ok).value)
        assertEquals(expected, TopicJson.str(root["s"]))
    }
}
