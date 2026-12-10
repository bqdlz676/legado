package io.legado.app.core.dict

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [DictExampleExtractor] 回归 pin 契约测试（决策表钉既有行为；纯 JVM，只用 org.junit，不引 Android / androidx / ui 类型）。
 *
 * 〔定位〕本件不新增口径、不引入新语义，只把 [DictExampleExtractor] / [DictExampleResult] 既有公开入口
 * 未被既有 [DictExampleExtractorTest] 钉死的决策分支逐条钉住：每条断言注释标注被 pin 的源码文件与行号。
 * 阈值沿用 [DictExampleLimits] 当前取值，源码常量无注释处注明「沿用既有实现，不新增口径」。
 *
 * 〔覆盖〕空白释义闸先于整段超长闸、Submitted 事件记长度与命中数、跨行引导符偏移累加、
 * 单句截断为前缀且事件记原长 / 保留长、条数溢出守恒、无例句态零命中、同行最早引导符优先、
 * 抽出事件逐条回源存活例句。
 */
class DictPin2ExampleExtractorContractTest {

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

    // ---- 拒绝闸序：空白释义先于整段超长闸 ----

    /** 全空白长串先命中空白释义闸，落 EMPTY_DEFINITION，不走整段超长判定。 */
    @Test
    fun pin_blankDefinitionPrecedesTooLongGate() {
        // DictExampleExtractor.kt:44-56 isBlank() 空白闸先于 DictExampleExtractor.kt:59-71 整段长度闸
        val blankLong = " ".repeat(DictExampleLimits.MAX_DEFINITION_LENGTH + 1)
        val result = rejected(DictExampleExtractor.extract(blankLong))
        assertEquals(ExampleOffense.Kind.EMPTY_DEFINITION, result.offenses.single().kind)
    }

    // ---- 事件回源 ----

    /** Submitted 事件记录整段长度与裁剪前引导符命中数，与结论汇总字段一致。 */
    @Test
    fun pin_submittedEventRecordsLengthAndHits() {
        // DictExampleExtractor.kt:74-77 Submitted(definitionLength, markerHits)
        val definition = "例：甲\n例：乙"
        val result = extracted(DictExampleExtractor.extract(definition))
        val submitted = result.events.filterIsInstance<DictExampleEvent.Submitted>().single()
        assertEquals(definition.length, submitted.definitionLength)
        assertEquals(2, submitted.markerHits)
        assertEquals(2, result.totalFound)
    }

    /** 跨行扫描：次行引导符下标按行偏移累加（上一行长度 + 换行符），可回源定位。 */
    @Test
    fun pin_secondLineMarkerOffsetAccumulatesLineBreak() {
        // DictExampleExtractor.kt:200 markerOffset = lineOffset + match.start
        // DictExampleExtractor.kt:205 lineOffset += line.length + 1（跨行不拼接）
        val result = extracted(DictExampleExtractor.extract("例：甲\n例：乙"))
        assertEquals(4, result.examples[1].markerOffset)
    }

    // ---- 单句截断 ----

    /** 超长句截到上限前缀，截断事件记原长与保留长度；截断文本即原文前缀，不静默切尾。 */
    @Test
    fun pin_truncatedTextIsPrefixAndEventLengths() {
        // DictExampleExtractor.kt:115 substring(0, MAX_EXAMPLE_LENGTH)；L117 originalLength 回源
        // DictExampleExtractor.kt:150-154 SingleTruncated(originalLength, keptLength)
        val longText = "字".repeat(80)
        val result = extracted(DictExampleExtractor.extract("例句：$longText"))
        val example = result.examples.single()
        assertTrue(example.truncated)
        assertEquals(longText.take(DictExampleLimits.MAX_EXAMPLE_LENGTH), example.text)
        val truncEvent = result.events
            .filterIsInstance<DictExampleEvent.SingleTruncated>()
            .single()
        assertEquals(80, truncEvent.originalLength)
        assertEquals(DictExampleLimits.MAX_EXAMPLE_LENGTH, truncEvent.keptLength)
    }

    // ---- 条数上限：溢出守恒 ----

    /** 超条数裁剪：totalFound = 保留条数 + 被裁条数；被裁条目不进存活清单。 */
    @Test
    fun pin_overflowCountConservesTotalFound() {
        // DictExampleExtractor.kt:134-140 kept/overflow 按出现次序拆分
        // DictExampleExtractor.kt:177-179 totalFound / keptCount / overflowCount 汇总
        val definition = (1..10).joinToString("\n") { "例：用例第${it}句" }
        val result = extracted(DictExampleExtractor.extract(definition))
        assertEquals(10, result.totalFound)
        assertEquals(DictExampleLimits.MAX_EXAMPLE_COUNT, result.keptCount)
        assertEquals(2, result.overflowCount)
        assertEquals(result.totalFound, result.keptCount + result.overflowCount)
    }

    // ---- 无例句态 ----

    /** 无引导符落 NoExample，Submitted 事件记零命中，不挂空清单让展示层自行猜。 */
    @Test
    fun pin_noExampleSubmittedReportsZeroHits() {
        // DictExampleExtractor.kt:80-85 NoExample 分支；L74-77 Submitted.markerHits
        val definition = "树木的总称，乔木与灌木的统称"
        val result = noExample(DictExampleExtractor.extract(definition))
        val submitted = result.events.filterIsInstance<DictExampleEvent.Submitted>().single()
        assertEquals(definition.length, submitted.definitionLength)
        assertEquals(0, submitted.markerHits)
    }

    // ---- 引导符匹配：同行最早位置优先 ----

    /** 一行内多个引导符：按出现位置先后分段，首句归位置最靠前的引导符。 */
    @Test
    fun pin_earliestMarkerWinsInLineOrder() {
        // DictExampleExtractor.kt:214-220 earliestMarker：pos 最小者胜；同起点最长写法优先
        val result = extracted(DictExampleExtractor.extract("→ 甲 例：乙"))
        assertEquals(ExampleMarker.ARROW, result.examples.first().marker)
        assertEquals("甲", result.examples.first().text)
        assertEquals(ExampleMarker.EXAMPLE_COLON, result.examples[1].marker)
        assertEquals("乙", result.examples[1].text)
    }

    // ---- 抽出事件逐条回源 ----

    /** 每条存活例句对应一条 Extracted 事件，序号 / 文本与清单一致，可逐条回源比对。 */
    @Test
    fun pin_extractedEventsTraceEachKeptExample() {
        // DictExampleExtractor.kt:143-148 逐条 Extracted(index, marker, text) 进事件
        val result = extracted(DictExampleExtractor.extract("例：甲\n例句：乙"))
        val extractedEvents = result.events.filterIsInstance<DictExampleEvent.Extracted>()
        assertEquals(result.keptCount, extractedEvents.size)
        assertEquals(
            result.examples.map { listOf(it.index, it.text) },
            extractedEvents.map { listOf(it.index, it.text) },
        )
    }
}
