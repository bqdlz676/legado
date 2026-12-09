package io.legado.app.core.lexicon.unresolved

import io.legado.app.core.data.source.MapAssetSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [UnresolvedLedgerReader] 纯 JVM 单测：内存 [MapAssetSource] 注入台账 fixture，不落磁盘资产。
 *
 * 锁定口径：11 列逐列落字段；索引缺件 / 根非对象 / 空 domains / 解析失败统一返 null；
 * subject / domain / status 命中与空结果；五档终态映射逐条钉死；轮次非法值兜底 0；
 * 分片缺件跳过该片、已读出条目照常带出。测试只写不跑，编译真值走云端 CI。
 */
class UnresolvedLedgerReaderTest {

    /** 内存资产源：relPath → 原文；未登记路径按缺件返 null。 */
    private fun source(assets: Map<String, String>): MapAssetSource = MapAssetSource { path ->
        assets[path]?.toByteArray(Charsets.UTF_8)
    }

    /** 拼一行 11 列台账；列序与流水线视图逐列对齐。 */
    private fun row(
        id: String,
        domain: String,
        subject: String,
        missing: String = "",
        tried: String = "",
        next: String = "",
        policy: String = "",
        attempts: String = "0",
        last: String = "",
        status: String = "",
        note: String = "",
    ): String = listOf(
        id, domain, subject, missing, tried, next, policy, attempts, last, status, note,
    ).joinToString("\t")

    /** 索引 fixture：people 走扁平台账，allusion 走分片台账（一片在场、一片缺件）。 */
    private fun indexJson(): String = """
        {
          "domains": {
            "people": { "form": "flat", "shards": null },
            "allusion": {
              "form": "sharded",
              "shards": [
                { "part": "part-000.tsv" },
                { "part": "part-001.tsv" }
              ]
            }
          }
        }
    """.trimIndent()

    private val header = "id\tdomain\tsubject\tmissingFields\ttriedSources\tnextSources\tretryPolicy\tattempts\tlastAttemptUtc\tstatus\tnote"

    private fun flatPeopleRows(): List<String> = listOf(
        "# people 域注释行：不计入条目",
        header,
        row(
            id = "p-1", domain = "people", subject = "青龙山",
            missing = "缺朝代旁证", tried = "local-derived|-", next = "wikidata-entity|dbpedia-lookup",
            policy = "weekly: 周更", attempts = "3", last = "2026-11-01T00:00:00Z",
            status = "NEW", note = "水浒传.txt",
        ),
        row(id = "p-2", domain = "people", subject = "白石洞", status = "NOT-PERSON", note = "官署机构"),
        row(id = "p-3", domain = "people", subject = "旧籍名", status = "MANUAL"),
        row(id = "p-4", domain = "people", subject = "已并词", status = "RESOLVED-MERGED"),
        row(id = "p-5", domain = "people", subject = "中心词", status = "RESOLVED-CENTER"),
        row(id = "p-6", domain = "people", subject = "候选词", status = "SOLVED-CANDIDATE", note = "证据待复核"),
        row(id = "p-7", domain = "people", subject = "源尽词", status = "STILL-MISSING", note = "本地无锚点"),
        row(id = "p-8", domain = "people", subject = "噪声词", status = "NOISE", note = "非专名泛称"),
        row(id = "p-9", domain = "people", subject = "死源词", status = "SOURCE-DEAD"),
        row(id = "p-10", domain = "people", subject = "断连词", status = "UNREACHABLE"),
        row(id = "p-11", domain = "people", subject = "四零四词", status = "PAGE-NOT-FOUND"),
        row(id = "p-12", domain = "people", subject = "解析败词", status = "PARSE-FAIL"),
        row(id = "p-13", domain = "people", subject = "无链词", status = "NO-URL"),
        row(id = "p-14", domain = "people", subject = "坏轮次词", attempts = "bad", status = "NEW"),
        row(id = "p-15", domain = "people", subject = "空轮次词", attempts = "", status = "NEW"),
    )

    private fun shardRows(): List<String> = listOf(
        header,
        row(id = "s-1", domain = "allusion", subject = "分片词", attempts = "1", status = "UNREACHABLE", note = "part-000 在场"),
    )

    /** 装配主 fixture：people 扁平 + allusion part-000 在场、part-001 缺件。 */
    private fun reader(): UnresolvedLedgerReader? = UnresolvedLedgerReader.from(
        source(
            mapOf(
                UnresolvedLedgerReader.INDEX_PATH to indexJson(),
                "_unresolved/people.tsv" to flatPeopleRows().joinToString("\n"),
                "_unresolved/allusion/part-000.tsv" to shardRows().joinToString("\n"),
            ),
        ),
    )

    @Test
    fun `eleven columns land on entry fields verbatim`() {
        val reader = requireNotNull(reader())
        val entry = reader.bySubject("青龙山").first()
        assertEquals("p-1", entry.id)
        assertEquals("people", entry.domain)
        assertEquals("青龙山", entry.subject)
        assertEquals("缺朝代旁证", entry.missingFields)
        assertEquals("local-derived|-", entry.triedSources)
        assertEquals("wikidata-entity|dbpedia-lookup", entry.nextSources)
        assertEquals("weekly: 周更", entry.retryPolicy)
        assertEquals(3, entry.attempts)
        assertEquals("2026-11-01T00:00:00Z", entry.lastAttemptUtc)
        assertEquals("NEW", entry.status)
        assertEquals("水浒传.txt", entry.note)
        assertTrue("装配在场应置 ledgerPresent", reader.ledgerPresent)
    }

    @Test
    fun `missing index file returns null`() {
        val reader = UnresolvedLedgerReader.from(source(emptyMap()))
        assertNull("索引缺件应返 null", reader)
    }

    @Test
    fun `root non object returns null`() {
        val reader = UnresolvedLedgerReader.from(
            source(mapOf(UnresolvedLedgerReader.INDEX_PATH to """[1, 2, 3]""")),
        )
        assertNull("根节点非对象应返 null", reader)
    }

    @Test
    fun `empty domains returns null`() {
        val reader = UnresolvedLedgerReader.from(
            source(mapOf(UnresolvedLedgerReader.INDEX_PATH to """{ "domains": {} }""")),
        )
        assertNull("domains 段为空应返 null", reader)
    }

    @Test
    fun `unparseable index returns null instead of throwing`() {
        val reader = UnresolvedLedgerReader.from(
            source(mapOf(UnresolvedLedgerReader.INDEX_PATH to "not-a-json {{{")),
        )
        assertNull("解析失败应返 null，不抛穿透", reader)
    }

    @Test
    fun `bySubject hits first occurrence and misses unknown`() {
        val reader = requireNotNull(reader())
        assertEquals("青龙山", reader.bySubject("青龙山").first().subject)
        assertTrue("未入账 subject 返空表", reader.bySubject("不存在词条").isEmpty())
    }

    @Test
    fun `byDomain hits registered domain and misses unknown`() {
        val reader = requireNotNull(reader())
        assertEquals(15, reader.byDomain("people").size)
        assertEquals(1, reader.byDomain("allusion").size)
        assertTrue("未入账 domain 返空表", reader.byDomain("ghost-domain").isEmpty())
    }

    @Test
    fun `byStatus matches exact status and misses unknown`() {
        val reader = requireNotNull(reader())
        assertEquals(3, reader.byStatus("NEW").size)
        assertEquals("噪声词", reader.byStatus("NOISE").first().subject)
        assertTrue("未入账 status 返空表", reader.byStatus("PLASMA").isEmpty())
    }

    @Test
    fun `terminal state maps five buckets from status signals`() {
        val reader = requireNotNull(reader())
        val resolved = listOf("已并词", "中心词", "候选词")
        resolved.forEach {
            assertEquals(TerminalState.RESOLVED, reader.terminalState(it))
        }
        assertEquals(TerminalState.EXEMPT, reader.terminalState("白石洞"))
        assertEquals(TerminalState.EXEMPT, reader.terminalState("旧籍名"))
        assertEquals(TerminalState.EXHAUSTED, reader.terminalState("源尽词"))
        assertEquals(TerminalState.NOISE, reader.terminalState("噪声词"))
        assertEquals(TerminalState.UNREACHABLE, reader.terminalState("死源词"))
        assertEquals(TerminalState.UNREACHABLE, reader.terminalState("断连词"))
        assertEquals(TerminalState.UNREACHABLE, reader.terminalState("四零四词"))
        assertEquals(TerminalState.UNREACHABLE, reader.terminalState("解析败词"))
        assertEquals(TerminalState.UNREACHABLE, reader.terminalState("无链词"))
        assertEquals(TerminalState.UNREACHABLE, reader.terminalState("分片词"))
    }

    @Test
    fun `entry without terminal signal maps to null`() {
        val reader = requireNotNull(reader())
        assertNull("NEW 无终态信号应返 null", reader.terminalState("青龙山"))
        assertNull("未入账 subject 应返 null", reader.terminalState("查无此词"))
    }

    @Test
    fun `invalid attempts fall back to zero`() {
        val reader = requireNotNull(reader())
        assertEquals(0, reader.bySubject("坏轮次词").first().attempts)
        assertEquals(0, reader.bySubject("空轮次词").first().attempts)
        assertEquals(3, reader.bySubject("青龙山").first().attempts)
    }

    @Test
    fun `missing shard is skipped while present shard entries survive`() {
        val reader = requireNotNull(reader())
        val snapshot = reader.snapshot()
        assertTrue("part-000 在场条目照常带出", snapshot.any { it.subject == "分片词" })
        assertFalse("part-001 缺件不应造条目", snapshot.any { it.id == "s-missing" })
        assertEquals(16, snapshot.size)
    }
}
