package io.legado.app.help.person.graph.modern

import io.legado.app.help.person.graph.PersonGraphSources
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * D15 现代文图谱装配单测：分层入图 / 路人与清单档剔除、共现边权重与章节归属、
 * 动词标签、空书空图兜底、共享源产出同型 [Graph]。
 */
class ModernGraphExtractorTest {

    private fun chapter(title: String, vararg paras: String): Pair<String, String> =
        title to paras.joinToString("\n")

    @Test
    fun `高覆盖主角入图路人与清单档剔除`() {
        val chapters = listOf(
            chapter("第一章", "王明和李娜在庭院里说话。", "王明又和李娜说起旧事。"),
            chapter("第二章", "王明独自走在长街上。"),
            chapter("第三章", "王明在书房里翻阅书卷。"),
            chapter("第四章", "王明来到城外的渡口。"),
            chapter("第五章", "王明回望城里的灯火。"),
            chapter("第六章", "王明遇见赶路的客商。"),
            chapter("第七章", "李娜在院子里晾晒衣物。"),
            chapter("第八章", "李娜向街坊打听消息。"),
            chapter("第九章", "赵六走过田埂。", "赵六绕过磨坊。", "赵六回到家中。"),
            chapter("第十章", "孙七在茶馆里喝茶。", "孙七看着窗外。", "孙七听人闲谈。", "孙七放下茶钱。"),
        )

        val graph = ModernGraphExtractor.extract(chapters, "测试书")

        val names = graph.nodes.map { it.name }.toSet()
        assertTrue("主角王明应入图", "王明" in names)
        assertTrue("路人赵六（3 次）不进图", "赵六" !in names)
        assertTrue("清单档孙七（覆盖 1/10）不进图", "孙七" !in names)
        assertEquals("测试书", graph.source)

        val wang = graph.nodes.first { it.name == "王明" }
        assertEquals("主角", wang.faction)
        assertTrue(wang.appearances.isNotEmpty())
    }

    @Test
    fun `段内两两共现累计边权重并记章节`() {
        val chapters = listOf(
            chapter("第一章", "王明和李娜在庭院里说话。", "王明又和李娜说起旧事。"),
            chapter("第二章", "王明独自走在长街上。", "李娜在巷口驻足。"),
            chapter("第三章", "王明在书房里翻阅书卷。", "李娜翻看手上的信笺。"),
            chapter("第四章", "王明来到城外的渡口。", "李娜沿着河渠缓行。"),
            chapter("第五章", "王明回望城里的灯火。"),
            chapter("第六章", "王明遇见赶路的客商。"),
        )

        val graph = ModernGraphExtractor.extract(chapters, "测试书")
        val edge = graph.edges.firstOrNull {
            (it.source == "王明" && it.target == "李娜") ||
                (it.source == "李娜" && it.target == "王明")
        }
        assertTrue("王明-李娜应有共现边", edge != null)
        assertEquals(2, edge?.weight)
        assertTrue("共现章节记入边", edge?.chapters?.contains("第一章") == true)
    }

    @Test
    fun `名字间动词命中庇护亲近标签`() {
        val chapters = listOf(
            chapter(
                "第一章",
                "王明救了李娜一命。",
                "王明护住李娜。",
                "王明陪伴李娜。",
                "王明送别李娜。",
            ),
        )

        val graph = ModernGraphExtractor.extract(chapters, "测试书")
        val edge = graph.edges.firstOrNull { it.source == "王明" || it.target == "王明" }
        assertEquals("庇护/亲近", edge?.label)
    }

    @Test
    fun `空书返回空图谱不编造边`() {
        val graph = ModernGraphExtractor.extract(emptyList(), "空书")
        assertTrue(graph.nodes.isEmpty())
        assertTrue(graph.edges.isEmpty())
    }

    @Test
    fun `共享源现代文产出同型图谱`() {
        val source = PersonGraphSources.modern()
        val chapters = listOf(
            chapter("第一章", "王明和李娜在庭院里说话。", "王明又和李娜说起旧事。"),
            chapter("第二章", "王明独自走在长街上。", "王明驻足回望长街。"),
        )
        val graph = source.extract(chapters, "经源头书")
        assertTrue(graph.nodes.isNotEmpty())
        assertEquals("经源头书", graph.source)
    }
}
