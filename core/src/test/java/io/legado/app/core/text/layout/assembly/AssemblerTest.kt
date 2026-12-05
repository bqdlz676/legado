package io.legado.app.core.text.layout.assembly

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 总装流水线单测：全阶段按序、缺段跳过续跑、产出向下游传参、异常降级保留前序、
 * 报告序列一致、键名唯一、空输入默认兜底、统计合计与输入一致、全跳过零计数。
 * 纯 JVM 夹具，不读资产、不联网、不依赖兄弟包。
 */
class AssemblerTest {

    /** 夹具：造一个恒回给定摘要的阶段函数。 */
    private fun handler(
        lines: Int = 0,
        pages: Int = 0,
        issues: Int = 0,
        payload: Map<String, Any> = emptyMap(),
    ): StageHandler = { _ ->
        StageOutput(lineCount = lines, pageCount = pages, issueCount = issues, payload = payload)
    }

    /** ① 全阶段齐备：八个阶段按枚举顺序依次执行，报告 ok。 */
    @Test
    fun `all registered stages run in declared order`() {
        val handlers = AssemblyStage.declaredOrder.associateWith { handler() }
        val report = Assembler(handlers).assemble(AssemblyInput())

        assertTrue(report.ok)
        assertEquals(AssemblyStage.declaredOrder, report.executed)
        assertEquals(AssemblyStage.declaredOrder.size, report.records.size)
        assertTrue(report.skipped.isEmpty())
        assertEquals(null, report.failedStage)
    }

    /** ② 缺一阶段：记入 skipped，后续阶段照常继续，整体仍 ok。 */
    @Test
    fun `missing stage recorded skipped and later stages continue`() {
        val handlers = AssemblyStage.declaredOrder
            .filter { it != AssemblyStage.JUSTIFY }
            .associateWith { handler() }

        val report = Assembler(handlers).assemble(AssemblyInput())

        assertTrue(report.ok)
        assertEquals(listOf(AssemblyStage.JUSTIFY), report.skipped)
        assertTrue(report.executed.contains(AssemblyStage.PAGINATE))
        assertTrue(report.executed.contains(AssemblyStage.QA))
        assertFalse(report.executed.contains(AssemblyStage.JUSTIFY))
    }

    /** ③ 阶段产出经载体传入下一阶段：上游 payload 键值在下游可读。 */
    @Test
    fun `previous stage output reaches next stage carrier`() {
        var seenLines: Any? = null
        val measure: StageHandler = { _ ->
            StageOutput(payload = mapOf(Assembler.Keys.LINES to 7))
        }
        val classify: StageHandler = { input ->
            seenLines = input.payload[Assembler.Keys.LINES]
            StageOutput()
        }
        val handlers = mapOf(
            AssemblyStage.MEASURE to measure,
            AssemblyStage.CLASSIFY to classify,
        )

        val report = Assembler(handlers).assemble(AssemblyInput())

        assertTrue(report.ok)
        assertEquals(7, seenLines)
    }

    /** ④ 阶段抛异常：记 failedStage，装配器不崩，剩余阶段登记跳过。 */
    @Test
    fun `throwing stage recorded failedStage without crashing`() {
        val handlers = AssemblyStage.declaredOrder.associateWith { stage ->
            if (stage == AssemblyStage.PAGINATE) {
                { _ -> throw RuntimeException("boom") }
            } else {
                handler()
            }
        }

        val report = Assembler(handlers).assemble(AssemblyInput())

        assertFalse(report.ok)
        assertEquals(AssemblyStage.PAGINATE, report.failedStage)
        assertEquals(
            listOf(AssemblyStage.ANNOTATE, AssemblyStage.FURNITURE, AssemblyStage.QA),
            report.skipped,
        )
    }

    /** ⑤ 降级后保留前序成果：失败阶段之前的产出摘要仍在报告里，失败阶段不留部分产出。 */
    @Test
    fun `degraded report retains prior outputs`() {
        val handlers = AssemblyStage.declaredOrder.associateWith { stage ->
            if (stage == AssemblyStage.PAGINATE) {
                { _ -> throw RuntimeException("boom") }
            } else {
                handler(lines = 1)
            }
        }

        val report = Assembler(handlers).assemble(AssemblyInput())

        assertEquals(
            listOf(
                AssemblyStage.MEASURE,
                AssemblyStage.CLASSIFY,
                AssemblyStage.BREAK,
                AssemblyStage.JUSTIFY,
            ),
            report.executed,
        )
        assertEquals(report.executed, report.priorOutputs.keys.toList())
        assertFalse(report.priorOutputs.containsKey(AssemblyStage.PAGINATE))
        assertEquals(4, report.retainedPriorCount)
    }

    /** ⑥ 报告阶段序列与执行顺序一致：记录序列同位对应已执行序列，不受 handler 入表顺序影响。 */
    @Test
    fun `report sequence matches execution order`() {
        // 入表按反序，装配器仍须按声明顺序出报告。
        val handlers = AssemblyStage.declaredOrder.reversed().associateWith { handler() }

        val report = Assembler(handlers).assemble(AssemblyInput())

        assertEquals(AssemblyStage.declaredOrder, report.executed)
        assertEquals(report.executed, report.records.map { it.stage })
    }

    /** ⑦ 键名常量唯一：载体键位不得出现重名，且统一前缀便于漂移排查。 */
    @Test
    fun `payload key constants are unique`() {
        val allKeys = listOf(
            Assembler.Keys.TEXT,
            Assembler.Keys.STYLE,
            Assembler.Keys.PAGE_SPEC,
            Assembler.Keys.NOTES,
            Assembler.Keys.FLOATS,
            Assembler.Keys.FIGURES,
            Assembler.Keys.LOCALE,
            Assembler.Keys.CLASSIFIED,
            Assembler.Keys.LINES,
            Assembler.Keys.JUSTIFIED,
            Assembler.Keys.PAGES,
            Assembler.Keys.ANNOTATIONS,
            Assembler.Keys.FURNITURE,
            Assembler.Keys.ISSUES,
        )

        assertEquals(allKeys.size, allKeys.distinct().size)
        assertTrue(allKeys.all { it.startsWith("assembly.") })
    }

    /** ⑧ 空输入走默认值：不抛异常，各集合为空、语言环境非空。 */
    @Test
    fun `empty input falls back to defaults without throwing`() {
        val input = AssemblyInput()

        assertEquals("", input.text)
        assertTrue(input.style.isEmpty())
        assertTrue(input.pageSpec.isEmpty())
        assertTrue(input.notes.isEmpty())
        assertTrue(input.floats.isEmpty())
        assertTrue(input.figures.isEmpty())
        assertNotNull(input.locale)

        val report = Assembler(emptyMap()).assemble(input)
        assertTrue(report.ok)
    }

    /** ⑨ 统计合计正确：行 / 页 / 问题按已执行阶段求和，跳过与失败计数分列。 */
    @Test
    fun `stats totals aggregate correctly`() {
        val handlers = mapOf(
            AssemblyStage.MEASURE to handler(lines = 2),
            AssemblyStage.BREAK to handler(lines = 5, pages = 1),
            AssemblyStage.QA to handler(issues = 3),
        )

        val report = Assembler(handlers).assemble(AssemblyInput())
        val stats = AssemblyStats.from(report)

        assertEquals(3, stats.stageCount)
        assertEquals(5, stats.skippedCount)
        assertEquals(0, stats.failedCount)
        assertEquals(7, stats.totalLines)
        assertEquals(1, stats.totalPages)
        assertEquals(3, stats.totalIssues)
    }

    /** ⑩ 全跳过时 ok，行 / 页 / 问题计数全零。 */
    @Test
    fun `all skipped report ok with zero lines and pages`() {
        val report = Assembler(emptyMap()).assemble(AssemblyInput())

        assertTrue(report.ok)
        assertEquals(AssemblyStage.declaredOrder, report.skipped)
        val stats = AssemblyStats.from(report)
        assertEquals(0, stats.stageCount)
        assertEquals(AssemblyStage.declaredOrder.size, stats.skippedCount)
        assertEquals(0, stats.failedCount)
        assertEquals(0, stats.totalLines)
        assertEquals(0, stats.totalPages)
        assertEquals(0, stats.totalIssues)
    }

    /** ⑫ 阶段自报跳过的下游阶段如实不执行，记入 skipped，其余后续阶段照常继续。 */
    @Test
    fun `stage self reported skip is honored`() {
        val measure: StageHandler = { _ ->
            StageOutput(skipped = listOf(AssemblyStage.CLASSIFY))
        }
        val others = AssemblyStage.declaredOrder
            .filter { it != AssemblyStage.MEASURE }
            .associateWith { handler() }
        val handlers = others + (AssemblyStage.MEASURE to measure)

        val report = Assembler(handlers).assemble(AssemblyInput())

        assertTrue(report.ok)
        assertEquals(listOf(AssemblyStage.CLASSIFY), report.skipped)
        assertFalse(report.executed.contains(AssemblyStage.CLASSIFY))
        assertTrue(report.executed.contains(AssemblyStage.BREAK))
    }

    /** ⑪ 统计与输入一致：已执行摘要求和与统计口径相等，并回绑到入口文本长度。 */
    @Test
    fun `stats match executed input figures`() {
        val input = AssemblyInput(text = "一二三四五")
        val handlers = mapOf(
            AssemblyStage.MEASURE to handler(lines = input.text.length),
        )

        val report = Assembler(handlers).assemble(input)
        val stats = AssemblyStats.from(report)

        assertEquals(input.text.length, stats.totalLines)
        assertEquals(report.records.sumOf { it.output.lineCount }, stats.totalLines)
        assertEquals(report.records.sumOf { it.output.pageCount }, stats.totalPages)
        assertEquals(report.records.sumOf { it.output.issueCount }, stats.totalIssues)
    }
}
