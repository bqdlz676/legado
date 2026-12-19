package io.legado.app.ui.map.replay

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * [VictorSideParser] 解析兜底与异常留痕单测（纯 JVM，不依赖 Android 运行时）。
 *
 * 把守口径：非 JSON 输入返回 null 且最近失败类别落到 [VictorSideParser.lastParseFailure]；
 * 双侧齐全的合法 JSON 按 [Confidence.Exact] 采信，ID 不被改写。
 */
class VictorSideParserTest {

    @Test
    fun `malformed json returns null and records failure category`() {
        val facts = VictorSideParser.parseCampaignSide("{这不是一份合法 JSON")
        assertNull(facts)
        assertNotNull(VictorSideParser.lastParseFailure)
    }

    @Test
    fun `both sides present parsed as exact`() {
        val facts = VictorSideParser.parseCampaignSide("""{"victor":"a","loser":"b"}""")
        assertNotNull(facts)
        assertEquals("a", facts?.victorSideId)
        assertEquals("b", facts?.loserSideId)
        assertEquals(Confidence.Exact, facts?.confidence)
    }
}
