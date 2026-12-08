package io.legado.app.core.annotate

import io.legado.app.core.annotate.HighlightLayerGrouping.HighlightMarker
import io.legado.app.core.annotate.HighlightLayerGrouping.LayerOutcome
import io.legado.app.core.annotate.HighlightLayerGrouping.LayerOutcome.Grouped
import io.legado.app.core.annotate.HighlightLayerGrouping.MergeKind
import io.legado.app.core.annotate.HighlightLayerGrouping.OverlapStrategy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [HighlightLayerGrouping] 书签夹层归组单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：同章跨页 / 跨段归层、跨卷切层、相邻章重叠并入与叠合保留、
 * 同位置批注 > 摘录 > 书签优先级、层色索引按层序分配、超限按跨度降序裁留；空列表 /
 * 位置越界 / 上限非正 / 类型未知 / 标识重复落数据不足，卷内章序空洞落退化保留。
 * 每条用例标注「改坏哪条生产规则会让它红」。
 */
class HighlightLayerGroupingTest {

    /** 夹具快捷构造标记；默认卷 0、章 0、段 0、页 0、类型书签，便于逐条覆盖位置字段。 */
    private fun marker(
        id: String,
        typeCode: String = "bookmark",
        volume: Int = 0,
        chapter: Int = 0,
        paragraph: Int = 0,
        page: Int = 0,
    ): HighlightMarker = HighlightMarker(
        id = id,
        typeCode = typeCode,
        volumeIndex = volume,
        chapterIndex = chapter,
        paragraphIndex = paragraph,
        pageIndex = page,
    )

    @Test
    fun `同章跨页标记归入同一层`() {
        // 红点：跨页被拆成两层，层数 / 成员条数断言会红。
        val markers = listOf(
            marker("p1", page = 0),
            marker("p2", page = 1),
        )
        val outcome = HighlightLayerGrouping.group(markers) as Grouped
        assertEquals(1, outcome.layers.size)
        assertEquals(2, outcome.layers.first().memberCount)
    }

    @Test
    fun `同章跨段标记归入同一层`() {
        // 红点：跨段被拆成两层，层数 / 成员条数断言会红。
        val markers = listOf(
            marker("s1", paragraph = 0),
            marker("s2", paragraph = 1),
        )
        val outcome = HighlightLayerGrouping.group(markers) as Grouped
        assertEquals(1, outcome.layers.size)
        assertEquals(2, outcome.layers.first().memberCount)
    }

    @Test
    fun `跨卷标记按卷首分界切成两层`() {
        // 红点：跨卷被并成一层，或两层卷号相同，卷号集合断言会红。
        val markers = listOf(
            marker("v1", volume = 0, chapter = 0),
            marker("v2", volume = 1, chapter = 0),
        )
        val outcome = HighlightLayerGrouping.group(markers) as Grouped
        assertEquals(2, outcome.layers.size)
        assertEquals(setOf(0, 1), outcome.layers.map { it.volumeIndex }.toSet())
    }

    @Test
    fun `相邻章重叠层按并入策略合为一层并留并入记录`() {
        // 红点：相邻章不并入，或并入记录缺失 / 类别错，层数 / 记录断言会红。
        val markers = listOf(
            marker("n1", chapter = 0),
            marker("n2", chapter = 1),
        )
        val outcome = HighlightLayerGrouping.group(markers)
        assertEquals(true, outcome is LayerOutcome.PartiallyGrouped)
        val partial = outcome as LayerOutcome.PartiallyGrouped
        assertEquals(1, partial.layers.size)
        assertEquals(2, partial.layers.first().memberCount)
        assertEquals(1, partial.merged.size)
        assertEquals(MergeKind.Overlap, partial.merged.first().kind)
    }

    @Test
    fun `叠合保留策略下相邻层各自成层不合并`() {
        // 红点：KeepStacked 仍走并入，层数断言会红。
        val markers = listOf(
            marker("k1", chapter = 0),
            marker("k2", chapter = 1),
        )
        val outcome = HighlightLayerGrouping.group(
            markers,
            strategy = OverlapStrategy.KeepStacked,
        ) as Grouped
        assertEquals(2, outcome.layers.size)
    }

    @Test
    fun `同位置多标记按批注摘录书签排先后`() {
        // 红点：优先级反序或乱序，成员类型码次序断言会红。
        val markers = listOf(
            marker("b", typeCode = "bookmark"),
            marker("a", typeCode = "annotation"),
            marker("e", typeCode = "excerpt"),
        )
        val outcome = HighlightLayerGrouping.group(markers) as Grouped
        val ordered = outcome.layers.first().members.map { it.typeCode }
        assertEquals(listOf("annotation", "excerpt", "bookmark"), ordered)
    }

    @Test
    fun `层色索引按最终层序分配`() {
        // 红点：层色索引不按层序分派或越出调色板取模口径，索引断言会红。
        val markers = listOf(
            marker("c1", volume = 0, chapter = 0),
            marker("c2", volume = 1, chapter = 0),
            marker("c3", volume = 2, chapter = 0),
        )
        val outcome = HighlightLayerGrouping.group(
            markers,
            strategy = OverlapStrategy.KeepStacked,
        ) as Grouped
        assertEquals(listOf(0, 1, 2), outcome.layers.map { it.colorIndex })
    }

    @Test
    fun `层数超上限按跨度降序保留并留裁留记录`() {
        // 红点：超限丢条目、裁留最窄层、或裁留记录缺失，保留层跨度 / 记录断言会红。
        val markers = listOf(
            marker("w1", volume = 0, chapter = 0),
            marker("w2", volume = 0, chapter = 1),
            marker("w3", volume = 1, chapter = 0),
            marker("w4", volume = 2, chapter = 0),
        )
        val outcome = HighlightLayerGrouping.group(markers, maxLayers = 2)
        assertEquals(true, outcome is LayerOutcome.PartiallyGrouped)
        val partial = outcome as LayerOutcome.PartiallyGrouped
        assertEquals(2, partial.layers.size)
        assertTrue(partial.layers.any { it.span == 2 })
        val trims = partial.merged.filter { it.kind == MergeKind.CapTrim }
        assertEquals(1, trims.size)
        assertEquals(1, trims.first().absorbedMembers)
        val keptIds = partial.layers.flatMap { it.members }.map { it.id }.toSet()
        assertTrue(markers.map { it.id }.toSet().containsAll(keptIds))
        assertTrue(keptIds.contains("w1"))
        assertTrue(keptIds.contains("w2"))
    }

    @Test
    fun `标记列表为空返回数据不足`() {
        // 红点：空列表被兜成空层或空结果，类型断言会红。
        val outcome = HighlightLayerGrouping.group(emptyList())
        assertEquals(true, outcome is LayerOutcome.InsufficientData)
        assertTrue((outcome as LayerOutcome.InsufficientData).reason.contains("标记列表为空"))
    }

    @Test
    fun `位置越界返回数据不足并给出原因`() {
        // 红点：负序号被当成 0 参与归层，类型 / 原因断言会红。
        val markers = listOf(marker("o1", chapter = -1))
        val outcome = HighlightLayerGrouping.group(markers)
        assertEquals(true, outcome is LayerOutcome.InsufficientData)
        assertTrue((outcome as LayerOutcome.InsufficientData).reason.contains("位置越界"))
    }

    @Test
    fun `层上限为零返回数据不足`() {
        // 红点：非正上限被兜成默认上限，类型 / 原因断言会红。
        val markers = listOf(marker("z1"))
        val outcome = HighlightLayerGrouping.group(markers, maxLayers = 0)
        assertEquals(true, outcome is LayerOutcome.InsufficientData)
        assertTrue((outcome as LayerOutcome.InsufficientData).reason.contains("层数上限"))
    }

    @Test
    fun `同卷章序不连进入退化保留态`() {
        // 红点：空洞被猜补成连续区间，或不连层被丢弃，类型 / 保留成员断言会红。
        val markers = listOf(
            marker("g1", chapter = 0),
            marker("g2", chapter = 2),
        )
        val outcome = HighlightLayerGrouping.group(markers)
        assertEquals(true, outcome is LayerOutcome.Degraded)
        val degraded = outcome as LayerOutcome.Degraded
        assertTrue(degraded.reason.contains("区间不连"))
        assertEquals(2, degraded.layers.size)
        assertEquals(
            markers.map { it.id }.toSet(),
            degraded.layers.flatMap { it.members }.map { it.id }.toSet(),
        )
    }

    @Test
    fun `类型未知返回数据不足`() {
        // 红点：未登记类型码被猜成默认类型参与归层，类型 / 原因断言会红。
        val markers = listOf(marker("t1", typeCode = "note"))
        val outcome = HighlightLayerGrouping.group(markers)
        assertEquals(true, outcome is LayerOutcome.InsufficientData)
        assertTrue((outcome as LayerOutcome.InsufficientData).reason.contains("类型"))
    }

    @Test
    fun `同一输入乱序两次归组结果确定一致`() {
        // 红点：层序或成员次序依赖输入顺序，反转后层清单断言会红。
        val markers = listOf(
            marker("d1", volume = 0, chapter = 0),
            marker("d2", volume = 1, chapter = 0),
            marker("d3", volume = 2, chapter = 0),
        )
        val first = HighlightLayerGrouping.group(markers)
        val second = HighlightLayerGrouping.group(markers.reversed())
        fun signature(outcome: LayerOutcome) = outcome.layers.map { layer ->
            Triple(
                layer.volumeIndex,
                layer.chapterStart to layer.chapterEnd,
                layer.members.map { it.id },
            )
        }
        assertEquals(signature(first), signature(second))
    }

    @Test
    fun `标识重复返回数据不足`() {
        // 红点：重复标识被静默并列，同位置叠合次序无兜底键，类型 / 原因断言会红。
        val markers = listOf(
            marker("dup", chapter = 0),
            marker("dup", chapter = 1),
        )
        val outcome = HighlightLayerGrouping.group(markers)
        assertEquals(true, outcome is LayerOutcome.InsufficientData)
        assertTrue((outcome as LayerOutcome.InsufficientData).reason.contains("重复"))
    }
}
