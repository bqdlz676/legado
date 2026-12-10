package io.legado.app.core.dict

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [DictExampleExtractor] 释义例句抽取单测（纯 JVM，只用 org.junit，不引 Android / androidx / ui 类型）。
 *
 * 覆盖：单例句、多例句聚合、四种引导符各一、无例句态、单句超字数截断、例句超上限截断、
 * 释义空 / 全空白 / null 拒绝、释义超上限拒绝、例句空串拒绝、幂等、引导符在行中、
 * 连续两例句同引导符（跨行与同行）、中文例句、中英混排例句、大样本抽样、确定序、
 * 总字数回报、空白例句连带整批拒绝；每条用例标注「改坏哪条规则会红」。
 */
class DictExampleExtractorTest {

    /** 取 Extracted 分支；非该态直接红，避免空断言。 */
    private fun extracted(result: DictExampleResult): DictExampleResult.Extracted {
        assertTrue(result is DictExampleResult.Extracted)
        return result as DictExampleResult.Extracted
    }

    /** 取 NoExample 分支；非该态直接红。 */
    private fun noExample(result: DictExampleResult): DictExampleResult.NoExample {
        assertTrue(result is DictExampleResult.NoExample)
        return result as DictExampleResult.NoExample
    }

    /** 取 Rejected 分支；非该态直接红。 */
    private fun rejected(result: DictExampleResult): DictExampleResult.Rejected {
        assertTrue(result is DictExampleResult.Rejected)
        return result as DictExampleResult.Rejected
    }

    // ---- 主路径：识别与聚合 ----

    /** 单例句：释义前缀训释 + 一个引导符，抽出一句；改坏引导符匹配会红。 */
    @Test
    fun singleExample() {
        val result = extracted(
            DictExampleExtractor.extract("树木的总称。例：乔木高耸入云"),
        )
        assertEquals(1, result.keptCount)
        assertEquals(1, result.totalFound)
        val example = result.examples.single()
        assertEquals(1, example.index)
        assertEquals("乔木高耸入云", example.text)
        assertEquals(ExampleMarker.EXAMPLE_COLON, example.marker)
        assertFalse(example.truncated)
    }

    /** 多例句聚合：两行各一句，按出现顺序编号 1 / 2；改坏次序会红（依赖 hash 序或倒序）。 */
    @Test
    fun multipleExamplesAggregated() {
        val result = extracted(
            DictExampleExtractor.extract("高处。例：登高望远\n例句：上行下坡"),
        )
        assertEquals(2, result.keptCount)
        assertEquals(listOf("登高望远", "上行下坡"), result.examples.map { it.text })
        assertEquals(listOf(1, 2), result.examples.map { it.index })
    }

    /** 引导符 `例：`：识别为短式冒号引导符；改坏封闭集匹配会红。 */
    @Test
    fun markerExampleColon() {
        val result = extracted(DictExampleExtractor.extract("例：山高水长"))
        assertEquals(ExampleMarker.EXAMPLE_COLON, result.examples.single().marker)
    }

    /** 引导符 `例句：`：识别为全式冒号引导符；改坏长短写法优先会红。 */
    @Test
    fun markerSentenceColon() {
        val result = extracted(DictExampleExtractor.extract("例句：海阔天空"))
        assertEquals(ExampleMarker.SENTENCE_COLON, result.examples.single().marker)
    }

    /** 引导符 `例句·`：识别为间隔号引导符；改坏封闭集会红。 */
    @Test
    fun markerSentenceDot() {
        val result = extracted(DictExampleExtractor.extract("例句·风清月朗"))
        assertEquals(ExampleMarker.SENTENCE_DOT, result.examples.single().marker)
    }

    /** 引导符 `→`：识别为箭头引导符；改坏封闭集会红。 */
    @Test
    fun markerArrow() {
        val result = extracted(DictExampleExtractor.extract("→ 披星戴月"))
        assertEquals(ExampleMarker.ARROW, result.examples.single().marker)
        assertEquals("披星戴月", result.examples.single().text)
    }

    /** 引导符在行中：训释前缀之后起头，记下原文下标；改坏下标回源会红。 */
    @Test
    fun markerMidLine() {
        val result = extracted(DictExampleExtractor.extract("植物名。例：青松傲雪"))
        val example = result.examples.single()
        assertEquals("植物名。".length, example.markerOffset)
        assertEquals("青松傲雪", example.text)
    }

    /** 连续两例句同引导符（跨行）：两行同为 `例：`，次序不变；改坏跨行扫描会红。 */
    @Test
    fun consecutiveSameMarkerAcrossLines() {
        val result = extracted(
            DictExampleExtractor.extract("例：第一句\n例：第二句"),
        )
        assertEquals(2, result.keptCount)
        assertEquals(listOf(ExampleMarker.EXAMPLE_COLON, ExampleMarker.EXAMPLE_COLON),
            result.examples.map { it.marker })
        assertEquals(listOf("第一句", "第二句"), result.examples.map { it.text })
    }

    /** 连续两例句同引导符（同行）：一句取到下一引导符前；改坏同行分段会红。 */
    @Test
    fun consecutiveSameMarkerSameLine() {
        val result = extracted(DictExampleExtractor.extract("例：甲 例：乙"))
        assertEquals(2, result.keptCount)
        assertEquals(listOf("甲", "乙"), result.examples.map { it.text })
    }

    /** 中文例句：纯汉字短句原样保留；改坏空白裁剪会红。 */
    @Test
    fun chineseExample() {
        val result = extracted(DictExampleExtractor.extract("例句：君子博学而日参省乎己"))
        assertEquals("君子博学而日参省乎己", result.examples.single().text)
    }

    /** 中英混排例句：汉字与拉丁词混排在一句内，整体保留；改坏混排切段会红。 */
    @Test
    fun mixedChineseEnglishExample() {
        val result = extracted(DictExampleExtractor.extract("例句：用 book 记下要点"))
        assertEquals("用 book 记下要点", result.examples.single().text)
    }

    /** 总字数回报：存活例句文本长度之和；改坏 totalChars 会红。 */
    @Test
    fun totalCharsReported() {
        val result = extracted(
            DictExampleExtractor.extract("例：甲乙\n例：丙丁戊"),
        )
        assertEquals(2 + 3, result.totalChars)
    }

    // ---- 截断与裁剪 ----

    /** 单句超字数截断：截到上限前缀，标 truncated，事件记原长与保留长度；改坏截断位会红。 */
    @Test
    fun singleExampleTooLongTruncated() {
        val longText = "字".repeat(80)
        val result = extracted(DictExampleExtractor.extract("例句：$longText"))
        val example = result.examples.single()
        assertTrue(example.truncated)
        assertEquals(DictExampleLimits.MAX_EXAMPLE_LENGTH, example.text.length)
        val truncEvent = result.events
            .filterIsInstance<DictExampleEvent.SingleTruncated>()
            .single()
        assertEquals(80, truncEvent.originalLength)
        assertEquals(DictExampleLimits.MAX_EXAMPLE_LENGTH, truncEvent.keptLength)
    }

    /** 例句超上限截断：保留前 8 条，回报命中总数 10 与裁掉 2 条；改坏条数裁剪会红。 */
    @Test
    fun exampleCountOverflow() {
        val definition = (1..10).joinToString("\n") { "例：用例第${it}句" }
        val result = extracted(DictExampleExtractor.extract(definition))
        assertEquals(DictExampleLimits.MAX_EXAMPLE_COUNT, result.keptCount)
        assertEquals(10, result.totalFound)
        assertEquals(2, result.overflowCount)
        val overflowEvent = result.events
            .filterIsInstance<DictExampleEvent.CountOverflow>()
            .single()
        assertEquals(10, overflowEvent.totalFound)
        assertEquals(DictExampleLimits.MAX_EXAMPLE_COUNT, overflowEvent.keptCount)
        assertEquals("用例第1句", result.examples.first().text)
        assertEquals("用例第8句", result.examples.last().text)
    }

    /** 大样本抽样：30 条例句只保留前 8，首尾文本与次序稳定；改坏大样本裁剪会红。 */
    @Test
    fun largeSampleSampling() {
        val definition = (1..30).joinToString("\n") { "→ 样例编号${it}" }
        val result = extracted(DictExampleExtractor.extract(definition))
        assertEquals(8, result.keptCount)
        assertEquals(30, result.totalFound)
        assertEquals(22, result.overflowCount)
        assertEquals("样例编号1", result.examples.first().text)
        assertEquals("样例编号8", result.examples.last().text)
    }

    // ---- 拒绝与无例句态 ----

    /** 无例句态：释义非空无引导符，落 NoExample 且带原因；改坏空态分支可能吐空列表。 */
    @Test
    fun noExampleMarker() {
        val result = noExample(
            DictExampleExtractor.extract("树木的总称，乔木与灌木的统称"),
        )
        assertTrue(result.reason.isNotBlank())
        assertTrue(result.events.any { it is DictExampleEvent.Submitted })
    }

    /** 释义空串拒绝：EMPTY_DEFINITION；改坏空值闸可能放行空串。 */
    @Test
    fun emptyDefinitionRejected() {
        val result = rejected(DictExampleExtractor.extract(""))
        assertEquals(ExampleOffense.Kind.EMPTY_DEFINITION, result.offenses.single().kind)
    }

    /** 释义全空白拒绝：纯空格 / 换行同样落 EMPTY_DEFINITION；改坏空白判定会红。 */
    @Test
    fun blankDefinitionRejected() {
        val result = rejected(DictExampleExtractor.extract("   \n  "))
        assertEquals(ExampleOffense.Kind.EMPTY_DEFINITION, result.offenses.single().kind)
    }

    /** 释义 null 拒绝：`null` 按空串处理，落 EMPTY_DEFINITION；改坏 null 兜底会红。 */
    @Test
    fun nullDefinitionRejected() {
        val result = rejected(DictExampleExtractor.extract(null))
        assertEquals(ExampleOffense.Kind.EMPTY_DEFINITION, result.offenses.single().kind)
    }

    /** 释义超上限拒绝：整段 501 字落 DEFINITION_TOO_LONG，不静默截断；改坏长度闸会红。 */
    @Test
    fun definitionTooLongRejected() {
        val longDefinition = "释".repeat(DictExampleLimits.MAX_DEFINITION_LENGTH + 1)
        val result = rejected(DictExampleExtractor.extract(longDefinition))
        assertEquals(ExampleOffense.Kind.DEFINITION_TOO_LONG, result.offenses.single().kind)
    }

    /** 例句空串拒绝：引导符后纯空白，整批拒绝并记下序号与引导符；改坏空白例句闸会红。 */
    @Test
    fun blankExampleRejected() {
        val result = rejected(DictExampleExtractor.extract("例：   "))
        val offense = result.offenses.single()
        assertEquals(ExampleOffense.Kind.BLANK_EXAMPLE, offense.kind)
        assertEquals(1, offense.index)
        assertEquals(ExampleMarker.EXAMPLE_COLON, offense.marker)
    }

    /** 空白例句连带整批拒绝：首条有效、次条空白，整批拒绝不留半句；改坏连带闸会红。 */
    @Test
    fun blankExampleAfterValidRejectsWholeBatch() {
        val result = rejected(
            DictExampleExtractor.extract("例：第一句\n例："),
        )
        assertEquals(1, result.offenses.size)
        assertEquals(2, result.offenses.single().index)
    }

    // ---- 确定性与幂等 ----

    /** 幂等：同一输入两次调用结论逐字段相等；改坏内部可变状态会红。 */
    @Test
    fun idempotent() {
        val definition = "高处。例：登高望远\n例句：上行下坡\n→ 披星戴月"
        val first = DictExampleExtractor.extract(definition)
        val second = DictExampleExtractor.extract(definition)
        assertEquals(first, second)
    }

    /** 确定序：两次调用例句序号 / 文本 / 下标序列一致，不依赖 hash 序；改坏排序口径会红。 */
    @Test
    fun deterministicOrder() {
        val definition = (1..12).joinToString("\n") { "例：条目${it}" }
        val first = extracted(DictExampleExtractor.extract(definition))
        val second = extracted(DictExampleExtractor.extract(definition))
        assertEquals(
            first.examples.map { listOf(it.index, it.markerOffset, it.text) },
            second.examples.map { listOf(it.index, it.markerOffset, it.text) },
        )
    }
}
