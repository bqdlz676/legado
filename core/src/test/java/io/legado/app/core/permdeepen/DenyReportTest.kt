package io.legado.app.core.permdeepen

import io.legado.app.core.permdeepen.denyreport.DenyAggregator
import io.legado.app.core.permdeepen.denyreport.DenyGroup
import io.legado.app.core.permdeepen.denyreport.DenyItem
import io.legado.app.core.permdeepen.denyreport.DenyReason
import io.legado.app.core.permdeepen.denyreport.DenyReport
import io.legado.app.core.permdeepen.denyreport.ImpactSurface
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 拒绝原因聚合单测（纯 JVM，不依赖 Android 运行时）。
 * 锁定：空集「无需授权」、同原因合并计数、影响面降序、次数降序、编码升序、
 * 样例去重保序、空白编码兜底、组内高权重影响面收口、说明回源、确定性、汇总句口径。
 */
class DenyReportTest {

    private fun item(
        code: String,
        surface: ImpactSurface,
        message: String,
        sample: String = "",
    ): DenyItem = DenyItem(DenyReason(code = code, surface = surface, message = message), sample)

    private fun aggregate(vararg items: DenyItem): DenyReport =
        DenyAggregator.aggregate(items.toList())

    @Test
    fun `empty input reports no authorization needed`() {
        // 空集：汇总固定「无需授权」，分组与总数双零。
        val report = aggregate()
        assertEquals("空集汇总", "无需授权", report.summary)
        assertEquals("空集总数", 0, report.totalCount)
        assertTrue("空集无分组", report.groups.isEmpty())
    }

    @Test
    fun `same reason merges into one group with accumulated count`() {
        // 合并计数：同编码两条并为一组，count=2，分组只有一个。
        val report = aggregate(
            item("storage-denied", ImpactSurface.ASSIST, "存储受限"),
            item("storage-denied", ImpactSurface.ASSIST, "存储受限"),
        )
        assertEquals("合并后一组", 1, report.groups.size)
        assertEquals("命中次数 2", 2, report.groups.first().count)
    }

    @Test
    fun `core surface ranks ahead of assist surface`() {
        // 影响面排序：CORE 权重最高，排在 ASSIST 之前。
        val report = aggregate(
            item("net-denied", ImpactSurface.ASSIST, "联网受限"),
            item("storage-denied", ImpactSurface.CORE, "存储受限"),
        )
        assertEquals("首组核心", ImpactSurface.CORE, report.groups.first().surface)
        assertEquals("次组辅助", ImpactSurface.ASSIST, report.groups[1].surface)
    }

    @Test
    fun `same surface sorts by count descending`() {
        // 同影响面：命中次数多的排前。
        val report = aggregate(
            item("rare", ImpactSurface.CONTENT, "少见原因"),
            item("common", ImpactSurface.CONTENT, "常见原因"),
            item("common", ImpactSurface.CONTENT, "常见原因"),
        )
        assertEquals("次数多在前", "common", report.groups.first().code)
        assertEquals("次数少在后", "rare", report.groups[1].code)
    }

    @Test
    fun `same surface and count fall back to code ascending`() {
        // 同面同次数：编码升序兜底，排序结果稳定可复现。
        val report = aggregate(
            item("b-code", ImpactSurface.CONTENT, "乙原因"),
            item("a-code", ImpactSurface.CONTENT, "甲原因"),
        )
        assertEquals("编码升序", "a-code", report.groups.first().code)
        assertEquals("编码升序次位", "b-code", report.groups[1].code)
    }

    @Test
    fun `summary states total count and is non empty`() {
        // 汇总句：非空且带总命中数；分组说明逐条挂在句后。
        val report = aggregate(
            item("net-denied", ImpactSurface.CONTENT, "联网受限"),
            item("net-denied", ImpactSurface.CONTENT, "联网受限"),
            item("loc-denied", ImpactSurface.ASSIST, "定位受限"),
        )
        assertEquals("总命中 3", 3, report.totalCount)
        assertTrue("汇总含总数", report.summary.startsWith("共 3 项授权被拒"))
        assertTrue("汇总非空", report.summary.isNotEmpty())
    }

    @Test
    fun `sample values are deduped preserving first seen order`() {
        // 样例去重：重复样例只留首见，空白样例不占位。
        val report = aggregate(
            item("storage-denied", ImpactSurface.ASSIST, "存储受限", "书架导出"),
            item("storage-denied", ImpactSurface.ASSIST, "存储受限", "书架导出"),
            item("storage-denied", ImpactSurface.ASSIST, "存储受限", "离线缓存"),
        )
        val group: DenyGroup = report.groups.first()
        assertEquals("去重后两个样例", 2, group.samples.size)
        assertEquals("首见样例", "书架导出", group.samples.first())
    }

    @Test
    fun `blank code falls back to unnamed bucket`() {
        // 空白编码：归入「未标注原因」桶，不抛空指针、不丢条目。
        val report = aggregate(item("  ", ImpactSurface.ASSIST, "无名原因"))
        assertEquals("兜底桶名", "未标注原因", report.groups.first().code)
        assertEquals("条目仍计数", 1, report.totalCount)
    }

    @Test
    fun `mixed surface within group keeps highest weight layer`() {
        // 组内影响面：同一编码混挂两层，取权重高的 CORE。
        val report = aggregate(
            item("mix", ImpactSurface.ASSIST, "混合原因"),
            item("mix", ImpactSurface.CORE, "混合原因"),
        )
        assertEquals("高权重层收口", ImpactSurface.CORE, report.groups.first().surface)
    }

    @Test
    fun `message carried from first non blank entry`() {
        // 说明口径：组内首条非空白说明保留；同编码不出现两套措辞。
        val report = aggregate(
            item("msg", ImpactSurface.CONTENT, "首条说明"),
            item("msg", ImpactSurface.CONTENT, "次条说明"),
        )
        assertEquals("首条说明回源", "首条说明", report.groups.first().message)
    }

    @Test
    fun `blank message falls back to reason code`() {
        // 说明全空白：回落编码名，保证展示层拿到的说明非空。
        val report = aggregate(item("plain-code", ImpactSurface.ASSIST, "   "))
        assertEquals("回落编码", "plain-code", report.groups.first().message)
    }

    @Test
    fun `same input aggregates identically twice`() {
        // 确定性：同一组条目两轮聚合，分组 / 次数 / 样例逐项一致，不读时钟随机源。
        val items = listOf(
            item("net-denied", ImpactSurface.CONTENT, "联网受限", "章节下载"),
            item("loc-denied", ImpactSurface.ASSIST, "定位受限"),
            item("net-denied", ImpactSurface.CONTENT, "联网受限", "字典查询"),
        )
        val first = DenyAggregator.aggregate(items)
        val second = DenyAggregator.aggregate(items)
        assertEquals("分组数一致", first.groups.size, second.groups.size)
        first.groups.zip(second.groups).forEach { (a, b) ->
            assertEquals("编码一致", a.code, b.code)
            assertEquals("次数一致", a.count, b.count)
            assertEquals("样例一致", a.samples, b.samples)
        }
    }
}
