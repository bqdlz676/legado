package io.legado.app.core.a2.jsonfix2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * jsonfix2 三件（JsonRepair / JsonPath / JsonStatsRecorder）纯 JVM 单测。
 *
 * 断言回源生产件口径：尾逗号摘除、未闭合括号逆序补齐、单引号转双引号，三类
 * 修补点分类计数；完全无法修补标 unparseable 返空不循环；路径点号下标混用，
 * 缺键 / 越界 / 类型不符落 notFound 不抛异常；统计分类计数对账。
 */
class Jsonfix2Test {

    /** 正常：合法 JSON 不做修补，原文返回。 */
    @Test
    fun cleanJsonLeftUntouched() {
        val r = JsonRepair.repair("""{"a":1}""")
        assertFalse(r.repaired)
        assertFalse(r.unparseable)
        assertEquals("""{"a":1}""", r.repairedText)
        assertEquals(0, r.totalRepairs)
    }

    /** 正常：对象尾逗号摘除并计数。 */
    @Test
    fun trailingCommaRemoved() {
        val r = JsonRepair.repair("""{"a":1,}""")
        assertTrue(r.repaired)
        assertEquals(1, r.trailingCommaCount)
        assertEquals("""{"a":1}""", r.repairedText)
    }

    /** 边界：未闭合对象括号在行尾补齐。 */
    @Test
    fun missingBracketClosedAtEnd() {
        val r = JsonRepair.repair("""{"a":1""")
        assertEquals(1, r.bracketCloseCount)
        assertEquals("""{"a":1}""", r.repairedText)
    }

    /** 正常：单引号成对转双引号并计数。 */
    @Test
    fun singleQuotesConverted() {
        val r = JsonRepair.repair("{'a':1}")
        assertEquals(2, r.singleQuoteCount)
        assertEquals("""{"a":1}""", r.repairedText)
    }

    /** 边界：三类修补点在同一条脏数据上分别入账。 */
    @Test
    fun mixedRepairsCountedByClass() {
        val r = JsonRepair.repair("[{'a':1},]")
        assertFalse(r.unparseable)
        assertEquals(2, r.singleQuoteCount)
        assertEquals(1, r.trailingCommaCount)
        // 依 KDoc（bracketCloseCount=行尾补齐的闭合括号个数）：本件方括号已配平，无补齐。
        assertEquals(0, r.bracketCloseCount)
        assertEquals(3, r.totalRepairs)
    }

    /** 非法：空白输入判 unparseable，返空文本。 */
    @Test
    fun blankInputIsUnparseable() {
        val r = JsonRepair.repair("   ")
        assertTrue(r.unparseable)
        assertNull(r.repairedText)
        assertEquals(0, r.totalRepairs)
    }

    /** 非法：多余收口括号栈空，文本级无法挽回，判 unparseable。 */
    @Test
    fun extraClosingBracketIsUnparseable() {
        val r = JsonRepair.repair("""{"a":1}}""")
        assertTrue(r.unparseable)
        assertNull(r.repairedText)
    }

    /** 正常：点号与下标混用路径逐层取值。 */
    @Test
    fun mixedDotAndIndexPath() {
        val root = mapOf("a" to mapOf("b" to listOf(mapOf("c" to "值"))))
        val r = JsonPath.get(root, "a.b[0].c")
        assertFalse(r.notFound)
        assertEquals("值", r.value)
    }

    /** 边界：数组末位下标可取到。 */
    @Test
    fun lastIndexIsFound() {
        val root = listOf("甲", "乙")
        val r = JsonPath.get(root, "[1]")
        assertFalse(r.notFound)
        assertEquals("乙", r.value)
    }

    /** 非法：缺键落 notFound，不抛异常。 */
    @Test
    fun missingKeyIsNotFound() {
        val root = mapOf("a" to 1)
        val r = JsonPath.get(root, "b")
        assertTrue(r.notFound)
        assertNull(r.value)
    }

    /** 非法：下标越界落 notFound。 */
    @Test
    fun indexOutOfRangeIsNotFound() {
        val root = listOf("甲", "乙")
        val r = JsonPath.get(root, "[3]")
        assertTrue(r.notFound)
    }

    /** 非法：对对象做下标取值，类型不符落 notFound。 */
    @Test
    fun indexOnObjectIsNotFound() {
        val root = mapOf("a" to 1)
        val r = JsonPath.get(root, "[0]")
        assertTrue(r.notFound)
    }

    /** 边界：路径空白判 notFound。 */
    @Test
    fun blankPathIsNotFound() {
        val r = JsonPath.get(mapOf("a" to 1), "  ")
        assertTrue(r.notFound)
    }

    /** 边界：命中 JSON null 时 value 为 null 但 notFound 为假。 */
    @Test
    fun foundNullValueIsNotNotFound() {
        val root = mapOf("a" to null)
        val r = JsonPath.get(root, "a")
        assertFalse(r.notFound)
        assertNull(r.value)
    }

    /** 对账：修补条目与分类计数入账；unparseable 不计修补数。 */
    @Test
    fun statsCountRepairsByClass() {
        val recorder = JsonStatsRecorder()
        recorder.record(JsonRepair.repair("[{'a':1},]"))
        recorder.record(JsonRepair.repair(""))
        val s = recorder.snapshot()
        assertEquals(1L, s.repairCount)
        assertEquals(1L, s.unparseableCount)
        assertEquals(1L, s.trailingCommaCount)
        assertEquals(0L, s.bracketCloseCount)
        assertEquals(2L, s.singleQuoteCount)
    }

    /** 对账：notFound 单独入账；空基线归零。 */
    @Test
    fun statsNotFoundCountSeparately() {
        val recorder = JsonStatsRecorder()
        recorder.record(JsonPath.get(mapOf("a" to 1), "b"))
        recorder.record(JsonPath.get(mapOf("a" to 1), "a"))
        val s = recorder.snapshot()
        assertEquals(1L, s.notFoundCount)
        assertEquals(0L, JsonStats.Empty.notFoundCount)
    }
}
