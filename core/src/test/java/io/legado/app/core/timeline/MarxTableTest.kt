package io.legado.app.core.timeline

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [MarxTable] 年表纯解析单测（纯 JVM，只用 org.junit，不引 Android / ui）。
 * 覆盖：三行正常、空输入、表头注释跳过、缺列保留行、非法年份记 null、年份回退 dateText。
 */
class MarxTableTest {

    private fun lines(vararg body: String): Sequence<String> = body.asSequence()

    @Test
    fun `三行正常解析字段与摘句可空`() {
        // 红点：列错位 / 摘句被丢 / 年份解析错值，断言红。
        val result = MarxTable.parseLines(
            lines(
                "1818-05-05\t1818\t特里尔\t马克思诞生\t全集第 1 卷\t卡尔·马克思生于特里尔城",
                "1848-02\t1848\t伦敦\t《共产党宣言》发表\t全集第 4 卷\t宣言在伦敦出版",
                "1867-09\t1867\t汉堡\t《资本论》第一卷出版\t全集第 23 卷\t",
            ),
        )
        assertEquals(3, result.entries.size)
        // 末行尾随制表符被 trim 去除后仅 5 列，判缺列一条告警。
        assertEquals(1, result.warnings.size)

        val first = result.entries.first()
        assertEquals("1818-05-05", first.dateText)
        assertEquals(1818, first.year)
        assertEquals("特里尔", first.place)
        assertEquals("马克思诞生", first.event)
        assertEquals("全集第 1 卷", first.source)
        assertEquals("卡尔·马克思生于特里尔城", first.quote)
        assertNull(result.entries.last().quote)
    }

    @Test
    fun `空序列返回空条目与空告警不抛错`() {
        // 红点：空输入返 null 或抛异常，类型 / 空清单断言红。
        val result = MarxTable.parseLines(emptySequence())
        assertEquals(0, result.entries.size)
        assertEquals(0, result.warnings.size)
    }

    @Test
    fun `井号表头与注释行及空行跳过`() {
        // 红点：表头 / 注释被当成正行解析，条目数断言红。
        val result = MarxTable.parseLines(
            lines(
                "# dateText\tyear\tplace\tevent\tsource\tquote",
                "",
                "# 这是一行注释",
                "1842-10\t1842\t科隆\t《莱茵报》主编\t全集第 1 卷\t担任莱茵报主编",
            ),
        )
        assertEquals(1, result.entries.size)
        assertEquals(0, result.warnings.size)
        assertEquals("《莱茵报》主编", result.entries.first().event)
    }

    @Test
    fun `缺列行进告警但行保留`() {
        // 红点：缺列行被丢弃，或缺列无告警，条目数 / 告警断言红。
        val result = MarxTable.parseLines(
            lines("1843\t巴黎\t只有三列"),
        )
        assertEquals(1, result.entries.size)
        // 3 列缺列告警一条；年份列「巴黎」非数字，另记一条年份非法告警，共两条。
        assertEquals(2, result.warnings.size)
        assertTrue(result.warnings.first().contains("缺列"))
    }

    @Test
    fun `非法年份记 null 并告警`() {
        // 红点：非法年份被强转 / 静默填默认值，null 与告警断言红。
        val result = MarxTable.parseLines(
            lines("早年\t十八一八\t巴黎\t寓居巴黎\t全集第 2 卷\t"),
        )
        assertEquals(1, result.entries.size)
        assertNull(result.entries.first().year)
        assertTrue(result.warnings.any { it.contains("年份") })
    }

    @Test
    fun `年份列留空时回退 dateText 前导四位年份`() {
        // 红点：回退未生效，year 断言红。
        val result = MarxTable.parseLines(
            lines("1883-03-14\t\t伦敦\t马克思逝世\t全集第 3 卷\t在伦敦逝世"),
        )
        assertEquals(1, result.entries.size)
        assertEquals(1883, result.entries.first().year)
    }
}
