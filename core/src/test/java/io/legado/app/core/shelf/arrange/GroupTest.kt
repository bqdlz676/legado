package io.legado.app.core.shelf.arrange

import io.legado.app.core.shelf.arrange.group.ArrangeGroupBook
import io.legado.app.core.shelf.arrange.group.ArrangeGroupConstants
import io.legado.app.core.shelf.arrange.group.ArrangeGroupMerger
import io.legado.app.core.shelf.arrange.group.ArrangeGroupTraceKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ArrangeGroupMerger] 分组归并单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 断言回源生产件 KDoc 口径：名称规范化、同名合并、别名留痕、组内去重保首条、空组剔除留痕、
 * 空白 id 不去重、确定性；每条用例标注「改坏哪条规则会让它红」。
 */
class GroupTest {

    private fun book(id: String, title: String, group: String) =
        ArrangeGroupBook(id = id, title = title, rawGroup = group)

    @Test
    fun `normalizeName trims and collapses whitespace runs including full-width space`() {
        // 红点：全角空格未折叠 / 内部空白未压单空格，规范化结果断言会红。
        assertEquals("武 侠", ArrangeGroupMerger.normalizeName(" 武　侠 "))
    }

    @Test
    fun `blank and null names fall back to fallback group name`() {
        // 红点：空名落到空串键或抛 NPE，兜底断言会红。
        assertEquals(ArrangeGroupConstants.FALLBACK_GROUP_NAME, ArrangeGroupMerger.normalizeName(""))
        assertEquals(ArrangeGroupConstants.FALLBACK_GROUP_NAME, ArrangeGroupMerger.normalizeName("  　 "))
        assertEquals(ArrangeGroupConstants.FALLBACK_GROUP_NAME, ArrangeGroupMerger.normalizeName(null))
    }

    @Test
    fun `same name variants merge into a single bucket`() {
        // 红点：变体拼写被裂成多个组，桶数 / 桶名 / 桶内数断言会红。
        val report = ArrangeGroupMerger.merge(
            listOf(
                book("1", "甲", "武侠"),
                book("2", "乙", "武侠 "),
                book("3", "丙", "武侠　"),
            ),
        )
        assertEquals(1, report.buckets.size)
        assertEquals("武侠", report.buckets[0].name)
        assertEquals(3, report.buckets[0].books.size)
    }

    @Test
    fun `merged bucket keeps first occurrence order`() {
        // 红点：合并后组内次序被重排，书名序列断言会红。
        val report = ArrangeGroupMerger.merge(
            listOf(
                book("1", "甲", "武侠"),
                book("2", "乙", "武侠 "),
                book("3", "丙", "武侠　"),
            ),
        )
        assertEquals(listOf("甲", "乙", "丙"), report.buckets[0].books.map { it.title })
    }

    @Test
    fun `alias spellings are recorded as merged traces once each`() {
        // 红点：别名被静默吸收不留痕，或同一别名重复刷痕，留痕类别 / 条数断言会红。
        val report = ArrangeGroupMerger.merge(
            listOf(
                book("1", "甲", "武侠"),
                book("2", "乙", "武侠 "),
                book("3", "丙", "武侠　"),
            ),
        )
        assertTrue(report.traces.any { it.kind == ArrangeGroupTraceKind.MERGED_ALIAS })
        assertTrue(report.traces.any { it.detail.contains(" → 武侠") })
    }

    @Test
    fun `duplicate id within group keeps first entry and traces dropped copy`() {
        // 红点：去重保了后条、或重复条目静默消失不留痕，首条书名 / 留痕明细断言会红。
        val report = ArrangeGroupMerger.merge(
            listOf(
                book("1", "首版", "武侠"),
                book("1", "重印", "武侠"),
            ),
        )
        assertEquals(1, report.buckets[0].books.size)
        assertEquals("首版", report.buckets[0].books[0].title)
        assertTrue(report.traces.any { it.kind == ArrangeGroupTraceKind.DEDUP_DROPPED && it.detail == "1|重印" })
    }

    @Test
    fun `same title but different ids are both retained`() {
        // 红点：去重误用书名作键，不同书被误删，桶内数断言会红。
        val report = ArrangeGroupMerger.merge(
            listOf(
                book("1", "同名", "武侠"),
                book("2", "同名", "武侠"),
            ),
        )
        assertEquals(2, report.buckets[0].books.size)
    }

    @Test
    fun `empty seeded groups are dropped and traced`() {
        // 红点：空组壳被保留占位，或剔除不留痕，桶名序列 / 剔除留痕断言会红。
        val report = ArrangeGroupMerger.merge(
            books = listOf(book("1", "甲", "在读")),
            seededGroups = listOf("搁置", ""),
        )
        assertEquals(listOf("在读"), report.buckets.map { it.name })
        assertTrue(report.traces.any { it.kind == ArrangeGroupTraceKind.EMPTY_DROPPED && it.detail == "搁置" })
        assertTrue(
            report.traces.any {
                it.kind == ArrangeGroupTraceKind.EMPTY_DROPPED && it.detail == ArrangeGroupConstants.FALLBACK_GROUP_NAME
            },
        )
    }

    @Test
    fun `non-empty seeded group is kept after merge`() {
        // 红点：播种组被误判空组剔除，保留断言会红。
        val report = ArrangeGroupMerger.merge(
            books = listOf(book("1", "甲", "武侠")),
            seededGroups = listOf("武侠"),
        )
        assertTrue(report.buckets.any { it.name == "武侠" })
    }

    @Test
    fun `empty input yields empty buckets and empty traces`() {
        // 红点：空输入被塞入兜底组壳或空留痕，双空断言会红。
        val report = ArrangeGroupMerger.merge(emptyList())
        assertTrue(report.buckets.isEmpty())
        assertTrue(report.traces.isEmpty())
    }

    @Test
    fun `blank id entries are not treated as dedup key`() {
        // 红点：空白 id 被当成同一键误去重，两条空 id 条目应共存，桶内数断言会红。
        val report = ArrangeGroupMerger.merge(
            listOf(book("", "无名", "武侠"), book("", "无名", "武侠")),
        )
        assertEquals(2, report.buckets[0].books.size)
    }

    @Test
    fun `same input twice yields identical report deterministically`() {
        // 红点：归并混入随机 / 时间抖动导致两次结果发散，相等断言会红。
        val input = listOf(book("1", "甲", "武侠"), book("2", "乙", "历史"), book("1", "甲", "武侠"))
        assertEquals(ArrangeGroupMerger.merge(input), ArrangeGroupMerger.merge(input))
    }

    @Test
    fun `output groups follow first appearance order`() {
        // 红点：输出组按字典序或输入乱序重排，组名序列断言会红。
        val report = ArrangeGroupMerger.merge(
            listOf(book("1", "乙书", "乙组"), book("2", "甲组", "甲组")),
        )
        assertEquals(listOf("乙组", "甲组"), report.buckets.map { it.name })
    }
}
