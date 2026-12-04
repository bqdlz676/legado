package io.legado.app.core.text.layout.numbering2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 编号分配单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单②四类独立计数；③PER_CHAPTER 每章重起 / GLOBAL 连号 / ROMAN_STYLE 出汉字；
 * ⑤缺章号 orphanChapter 归章 0 仍编号；⑥超上限 overCap 仍给号；⑦空集标 empty；
 * 附④体制未知名回落留痕在条目上的落点。
 */
class AssignTest {

    private val chapterScheme = Scheme.parse("章内")
    private val globalScheme = Scheme.parse("全书")
    private val styledScheme = Scheme.parse("styled")

    @Test
    fun `四类各自独立计数 图三与表三共存`() {
        val items = listOf(
            NumberItem("图", 1), NumberItem("图", 1), NumberItem("图", 1),
            NumberItem("表", 1), NumberItem("表", 1), NumberItem("表", 1),
        )

        val assignment = NumberingAssign.assign(items, globalScheme)
        val figs = assignment.entries.filter { it.kind == Kind.FIGURE }.map { it.number }
        val tabs = assignment.entries.filter { it.kind == Kind.TABLE }.map { it.number }

        assertEquals(listOf(1, 2, 3), figs)
        assertEquals(listOf(1, 2, 3), tabs)
        assertEquals("图3", assignment.entries[2].label)
        assertEquals("表3", assignment.entries[5].label)
    }

    @Test
    fun `PER_CHAPTER 每章从 1 重起`() {
        val items = listOf(
            NumberItem("图", 1), NumberItem("图", 1),
            NumberItem("图", 2), NumberItem("图", 2),
        )

        val assignment = NumberingAssign.assign(items, chapterScheme)

        assertEquals(listOf(1, 2), assignment.entries.filter { it.chapter == 1 }.map { it.number })
        assertEquals(listOf(1, 2), assignment.entries.filter { it.chapter == 2 }.map { it.number })
    }

    @Test
    fun `GLOBAL 全书跨章连号`() {
        val items = listOf(
            NumberItem("图", 1), NumberItem("图", 1),
            NumberItem("图", 2), NumberItem("图", 2),
        )

        val assignment = NumberingAssign.assign(items, globalScheme)

        assertEquals(listOf(1, 2, 3, 4), assignment.entries.map { it.number })
    }

    @Test
    fun `ROMAN_STYLE 出汉字数字标 styled`() {
        val items = listOf(NumberItem("图", 1), NumberItem("图", 1), NumberItem("图", 1))

        val assignment = NumberingAssign.assign(items, styledScheme)

        assertEquals(listOf("图一", "图二", "图三"), assignment.entries.map { it.label })
        assertTrue(assignment.entries.all { it.schemeTag == "styled" })
    }

    @Test
    fun `缺章号标 orphanChapter 归章 0 仍编号`() {
        val items = listOf(NumberItem("注", null), NumberItem("注", null))

        val assignment = NumberingAssign.assign(items, chapterScheme)

        assertTrue(assignment.entries.all { it.orphanChapter })
        assertTrue(assignment.entries.all { it.chapter == 0 })
        assertEquals(listOf(1, 2), assignment.entries.map { it.number })
    }

    @Test
    fun `编号超上限标 overCap 仍给号`() {
        val items = List(NumberingAssign.NUMBER_CAP + 1) { NumberItem("图", 1) }

        val assignment = NumberingAssign.assign(items, globalScheme)
        val last = assignment.entries.last()

        assertEquals(NumberingAssign.NUMBER_CAP + 1, last.number)
        assertTrue(last.overCap)
        assertFalse(last.label.isEmpty())
    }

    @Test
    fun `items 为空标 empty 返空表`() {
        val assignment = NumberingAssign.assign(emptyList(), chapterScheme)

        assertTrue(assignment.empty)
        assertTrue(assignment.entries.isEmpty())
    }

    @Test
    fun `未知 scheme 回落 PER_CHAPTER 条目标 assumed 与 invalid`() {
        val assignment = NumberingAssign.assign(listOf(NumberItem("图", 1)), Scheme.parse("瞎写"))

        val entry = assignment.entries.single()
        assertEquals("perChapter", entry.schemeTag)
        assertTrue(entry.assumed)
        assertTrue(entry.invalid)
    }
}
