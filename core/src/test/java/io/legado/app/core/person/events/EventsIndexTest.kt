package io.legado.app.core.person.events

import io.legado.app.core.data.source.DegradationLog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [EventsIndex] 解析回落、索引口径统计、旧单文件降级判定单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：畸形 / 空白回落空索引带 parseError；统计只算元数据不读片正文；
 * 索引缺位单文件在位落 [EventsPath.Mode.LegacySingle] 并留降级说明。
 */
class EventsIndexTest {

    /** 夹具：两片小索引，事件合计 3、人物合计 2。 */
    private val healthyIndexText = """
        {
          "schema": "person_events/v1",
          "generated_by": "test",
          "shard_count": 2,
          "total_events": 3,
          "total_people": 2,
          "shards": [
            {"file": "a.json", "book": "书甲", "events": 2, "people": 1, "bytes": 100, "sha256": "aaa"},
            {"file": "b.json", "book": "书乙", "events": 1, "people": 1, "bytes": 80, "sha256": "bbb"}
          ]
        }
    """.trimIndent()

    @Test
    fun `索引畸形回落空索引并带解析错误`() {
        // 红点：畸形文本被抛异常穿透，或落成非空索引带默认口径，断言会红。
        val index = EventsIndex.parse("{oops not json")
        assertNotNull("解析结果不应为 null", index)
        assertTrue("畸形索引应标记解析错误", !index.parseError.isNullOrBlank())
        assertTrue("畸形索引分片应为空", index.shards.isEmpty())
        assertEquals(0, index.totalEvents)
        assertEquals(0, index.totalPeople)
        assertTrue("畸形索引不应 healthy", !index.healthy)
    }

    @Test
    fun `索引空白同样回落空索引`() {
        // 红点：空白文本被当成合法空索引（parseError 为 null），口径会红。
        val blank = EventsIndex.parse("")
        assertTrue(blank.parseError != null)
        assertTrue(blank.shards.isEmpty())
        val nullText = EventsIndex.parse(null)
        assertTrue(nullText.parseError != null)
    }

    @Test
    fun `索引统计只从元数据计算不读片正文`() {
        // 红点：统计口径去读分片正文，或均值 / 排序与索引登记值不符，断言会红。
        val index = EventsIndex.parse(healthyIndexText)
        val stats = EventsStats(index)
        assertEquals(3, stats.totalEvents)
        assertEquals(2, stats.totalPeople)
        assertEquals(2, stats.shardCount)
        assertEquals(1.5, stats.avgEventsPerShard, 1e-9)
        assertEquals(1.5, stats.avgEventsPerPerson, 1e-9)

        val topBooks = stats.topBooks(2)
        assertEquals(2, topBooks.size)
        assertEquals("书甲", topBooks[0].book)
        assertEquals(2, topBooks[0].events)
        assertEquals("书乙", topBooks[1].book)
        assertEquals(1, topBooks[1].events)
    }

    @Test
    fun `回落旧单文件给出降级说明并留痕`() {
        // 红点：索引缺位时回落模式丢说明文案，或降级记录不入缓冲，断言会红。
        val mode = EventsPath.resolveMode(indexPresent = false, legacyPresent = true)
        assertTrue(mode is EventsPath.Mode.LegacySingle)
        val legacy = mode as EventsPath.Mode.LegacySingle
        assertEquals(EventsPath.DEGRADE_FALLBACK_SINGLE, legacy.reason)

        val log = DegradationLog()
        log.record(EventsPath.LEGACY_PATH, legacy.reason)
        val snapshot = log.snapshot()
        assertEquals(1, snapshot.size)
        assertEquals(EventsPath.LEGACY_PATH, snapshot[0].path)
        assertTrue(snapshot[0].reason.contains("person_events.json"))
    }

    @Test
    fun `索引与单文件均缺位落空态不猜默认值`() {
        // 红点：双缺位被猜成分片模式或抛穿透，断言会红。
        val mode = EventsPath.resolveMode(indexPresent = false, legacyPresent = false)
        assertTrue(mode is EventsPath.Mode.Empty)
        assertNull((mode as? EventsPath.Mode.LegacySingle)?.reason)
    }

    /** `\uXXXX` 基本解码：BMP 汉字按码位还原，大小写 hex 均可，四位 hex 全部被消费。 */
    @Test
    fun `Unicode转义 基本码位解码为汉字`() {
        // 红点：hex 未消费导致字面十六进制泄漏，或码位换算错位，断言红。
        val upper = EventsJson.parse("{\"s\":\"\\u4E2D\"}")
        val lower = EventsJson.parse("{\"s\":\"\\u4e2d\"}")
        assertEquals("大写 hex 解码为 中", "中", EventsJson.str(EventsJson.obj(upper)["s"]))
        assertEquals("小写 hex 解码为 中", "中", EventsJson.str(EventsJson.obj(lower)["s"]))
    }

    /** 代理对：高位 + 低位 `\u` 拼成增补平面 emoji，UTF-16 两 Char 依次落串。 */
    @Test
    fun `Unicode转义 高低位代理对拼成增补字符`() {
        // 红点：第二个 \u 的反斜杠 / u 未消费，或代理对劈成两个孤立代理，断言红。
        val root = EventsJson.parse("{\"s\":\"\\ud83d\\ude00\"}")
        assertEquals("代理对拼成 😀", "😀", EventsJson.str(EventsJson.obj(root)["s"]))
    }

    /** 非法 `\u`：不足四位 / 非 hex / 孤立高位代理，抛异常由入口收口为 null。 */
    @Test
    fun `畸形输入 非法Unicode转义返null`() {
        // 红点：非法 \u 被放行成字面泄漏或落残缺串，断言红。
        assertNull("hex 不足四位返 null", EventsJson.parse("\"\\u4e2\""))
        assertNull("hex 含非 hex 字符返 null", EventsJson.parse("\"\\u4g2d\""))
        assertNull("孤立高位代理返 null", EventsJson.parse("\"\\ud83d\""))
    }
}
