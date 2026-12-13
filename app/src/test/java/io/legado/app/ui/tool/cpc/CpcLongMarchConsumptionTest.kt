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

    /** null troops 全量走「兵力未知」兜底；节点 id 唯一、不丢；伪造兵力数字会让本用例红。 */
    @Test
    fun `null troops 节点走兜底文案且全量保留`() {
        val text = loadMarchText()
        val nodes = parseMarchNodes(text)
        assertEquals(82, nodes.size)
        assertEquals(nodes.size, nodes.distinctBy { it.id }.size)
        nodes.forEach { node ->
            assertEquals(UNKNOWN_TROOPS_TEXT, node.troopsText)
        }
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
}
