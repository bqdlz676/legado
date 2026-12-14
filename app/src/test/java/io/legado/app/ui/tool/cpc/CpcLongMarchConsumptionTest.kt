package io.legado.app.ui.tool.cpc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 长征分段消费层接线自证（纯 JVM，只用 org.junit）。
 *
 * 覆盖：17 段全读入且段序稳定；null troops 全量走兜底文案、节点不丢；段挂接节点
 * 不越出平表、摘要清单派生一致；空 / 坏文本降级空表不抛异常。每条用例标注改坏哪条
 * 接线规则会让它红。
 */
class CpcLongMarchConsumptionTest {

    private fun repositoryRoot(): File {
        val userDirectory = File(requireNotNull(System.getProperty("user.dir"))).absoluteFile
        return generateSequence(userDirectory) { it.parentFile }
            .first { File(it, "app/src/main").isDirectory }
    }

    private fun loadMarchText(): String {
        val file = File(repositoryRoot(), "app/src/main/assets/topics/cpc/long_march.json")
        assertTrue("long_march.json 必须存在", file.isFile)
        return file.readText(Charsets.UTF_8)
    }

    /** 17 段全读入、segIndex 1..17 升序稳定；段序乱序 / 漏段会让本用例红。 */
    @Test
    fun `17 段全部读入且段序稳定`() {
        val text = loadMarchText()
        val segments = parseMarchSegments(text, parseMarchNodes(text))
        assertEquals(17, segments.size)
        val indexes = segments.map { it.segIndex }
        assertEquals((1..17).toList(), indexes)
        segments.forEachIndexed { i, seg ->
            assertEquals(i + 1, seg.segIndex)
            assertEquals("long-march-${i + 1}", seg.id)
            assertTrue("段名非空", seg.name.isNotBlank())
        }
    }

    /** 留空 troops 走「兵力未知」兜底；明载兵力节点回源原文；节点 id 唯一、不丢。 */
    @Test
    fun `留空 troops 节点走兜底文案且全量保留`() {
        val text = loadMarchText()
        val nodes = parseMarchNodes(text)
        assertEquals(82, nodes.size)
        assertEquals(nodes.size, nodes.distinctBy { it.id }.size)
        // 71 个无明载节点走兜底，11 个明载节点展示回源兵力 / 建制文案；两侧条数漂移会红。
        assertEquals(71, nodes.count { it.troopsText == UNKNOWN_TROOPS_TEXT })
        assertEquals(11, nodes.count { it.troopsText != UNKNOWN_TROOPS_TEXT })
    }

    /** 段挂接节点必须在平表内；摘要清单与节点 event 派生一致。 */
    @Test
    fun `段挂接节点不越出平表且摘要派生一致`() {
        val text = loadMarchText()
        val nodes = parseMarchNodes(text)
        val segments = parseMarchSegments(text, nodes)
        val flatIds = nodes.map { it.id }.toSet()
        segments.forEach { seg ->
            assertEquals(seg.nodeCount, seg.nodes.size)
            seg.nodes.forEach { node ->
                assertTrue("挂接节点 ${node.id} 不在平表", node.id in flatIds)
            }
            assertEquals(
                seg.nodes.mapNotNull { it.event?.takeIf { s -> s.isNotBlank() } },
                seg.nodeSummaries,
            )
        }
    }

    /** 空文本 / 坏 JSON / null 字段降级空表，不抛异常穿透。 */
    @Test
    fun `空文本与坏 JSON 降级空表不抛异常`() {
        assertTrue(parseMarchNodes(null).isEmpty())
        assertTrue(parseMarchSegments(null, emptyList()).isEmpty())
        assertTrue(parseMarchNodes("").isEmpty())
        assertTrue(parseMarchNodes("not-a-json").isEmpty())
        assertTrue(parseMarchSegments("not-a-json", emptyList()).isEmpty())
        assertTrue(parseMarchNodes("{\"nodes\":null}").isEmpty())
        assertTrue(parseMarchSegments("{\"segments\":null}", emptyList()).isEmpty())
    }

    /**
     * 路线 Tab 段表闸门：真实资产段卡条数 = 17；段表缺失 / 坏 JSON 走空表兜底，
     * 供界面空态回落。UI 卡列无法纯 JVM 渲染，本条在数据层锁住条数与兜底。
     */
    @Test
    fun `路线段表条数为 17 且空表走兜底`() {
        val text = loadMarchText()
        val segments = parseMarchSegments(text, parseMarchNodes(text))
        assertEquals(17, segments.size)
        assertTrue(parseMarchSegments(null, emptyList()).isEmpty())
        assertTrue(parseMarchSegments("{\"segments\":null}", emptyList()).isEmpty())
        assertTrue(parseMarchSegments("not-a-json", emptyList()).isEmpty())
    }

    private fun node(
        id: String,
        place: String?,
        event: String?,
        troopsText: String = UNKNOWN_TROOPS_TEXT,
    ) = CpcMarchNodeView(
        id = id,
        date = null,
        place = place,
        event = event,
        troopsText = troopsText,
        branch = null,
        source = null,
        confidence = null,
    )

    /** 节点展示名回落：地点优先，地点空白回落事件摘要，再回落节点 id；不补假名。 */
    @Test
    fun `节点展示名按地点到事件到 id 回落`() {
        assertEquals("遵义", nodeDisplayName(node("n1", "遵义", "开会")))
        assertEquals("四渡赤水", nodeDisplayName(node("n2", null, "四渡赤水")))
        assertEquals("n3", nodeDisplayName(node("n3", "", "")))
    }

    /** 段节点空态占位文案封闭在册；段内节点为空时界面回落该文案，不造假节点。 */
    @Test
    fun `段节点空态占位文案封闭在册`() {
        assertEquals("该段节点待核", SEGMENT_NODES_PENDING)
    }

    /** 真实资产：全部节点展示名非空；兵力文案不留空白（兜底或回源原文二选一）。 */
    @Test
    fun `真实资产节点展示名非空且兵力文案闭合`() {
        val nodes = parseMarchNodes(loadMarchText())
        assertTrue(nodes.all { nodeDisplayName(it).isNotBlank() })
        assertTrue(nodes.all { it.troopsText.isNotBlank() })
    }
}
