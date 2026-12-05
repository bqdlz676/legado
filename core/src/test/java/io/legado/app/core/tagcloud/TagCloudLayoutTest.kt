package io.legado.app.core.tagcloud

import io.legado.app.core.tag.TagTaxonomyBuilder
import io.legado.app.core.tagcloud.TagCloudLayout.DEFAULT_FONT_TIERS
import io.legado.app.core.tagcloud.TagCloudLayout.FontTier
import io.legado.app.core.tagcloud.TagCloudLayout.TagCloudInput
import io.legado.app.core.tagcloud.TagCloudLayout.TagCloudResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [TagCloudLayout] 标签云权重分桶与排布顺序纯函数单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：对数刻度复合分、极差均分桶位、分降序 → 名升序 → 原序号
 * 稳定序；最高桶金 / 最低桶石青 / 中档墨；截尾不聚合「其他」；空集、空名、零计数、负数
 * 脏数据、超长名、超大计数、十万规模、空档表、非法上限各有确定分支或留痕字段。每条用例
 * 标注「改坏哪条生产规则会让它红」。
 */
class TagCloudLayoutTest {

    /** 取成云结果；非成云分支由各用例先断言状态再取对应字段。 */
    private fun builtOf(result: TagCloudResult): TagCloudResult.Built =
        result as TagCloudResult.Built

    @Test
    fun `空标签集合落 EmptyInput 不抛异常`() {
        // 红点：空集被兜底成空云或抛异常，分支断言会红。
        val result = TagCloudLayout.layout(emptyList())
        assertTrue(result is TagCloudResult.EmptyInput)
    }

    @Test
    fun `跳过空名后无有效标签落 EmptyInput`() {
        // 红点：纯空白名被当成有效标签入云，EmptyInput 断言会红。
        val result = TagCloudLayout.layout(listOf(TagCloudInput("   ", 3), TagCloudInput("\t", 1)))
        assertTrue(result is TagCloudResult.EmptyInput)
    }

    @Test
    fun `单标签成云落中位档名次为一`() {
        // 红点：单标签退化样本被抽签落顶 / 落底桶，桶号与色位断言会红。
        val result = TagCloudLayout.layout(listOf(TagCloudInput("春秋", 7)))
        val built = builtOf(result)
        assertEquals(1, built.items.size)
        val item = built.items.first()
        assertEquals(1, item.rank)
        assertEquals(1, item.bucket)
        assertEquals(14.0, item.fontTier.sp.toDouble(), 1e-9)
        assertEquals(TagCloudLayout.ColorSlot.INK, item.colorSlot)
    }

    @Test
    fun `高频落最高桶金色彩位最大字号低频落最低桶石青`() {
        // 红点：分桶方向反了或色位映射错位，桶号 / sp / 色位任一断言会红。
        val result = TagCloudLayout.layout(
            listOf(
                TagCloudInput("玄幻", 100),
                TagCloudInput("仙侠", 20),
                TagCloudInput("散文", 5),
            ),
        )
        val built = builtOf(result)
        val byName = built.items.associateBy { it.name }
        val hot = byName.getValue("玄幻")
        val mid = byName.getValue("仙侠")
        val cold = byName.getValue("散文")
        assertEquals(2, hot.bucket)
        assertEquals(TagCloudLayout.ColorSlot.GOLD, hot.colorSlot)
        assertEquals(16.0, hot.fontTier.sp.toDouble(), 1e-9)
        assertEquals(1, mid.bucket)
        assertEquals(0, cold.bucket)
        assertEquals(TagCloudLayout.ColorSlot.SLATE_BLUE, cold.colorSlot)
        assertEquals(12.0, cold.fontTier.sp.toDouble(), 1e-9)
    }

    @Test
    fun `全部同频落中位档并按标签名升序排列`() {
        // 红点：退化极差未落中位档，或并列排序退化成入参序，顺序断言会红。
        val result = TagCloudLayout.layout(
            listOf(
                TagCloudInput("乙", 10),
                TagCloudInput("甲", 10),
                TagCloudInput("丙", 10),
            ),
        )
        val built = builtOf(result)
        assertEquals(listOf("丙", "乙", "甲"), built.items.map { it.name })
        assertTrue(built.items.all { it.bucket == 1 })
    }

    @Test
    fun `同复合分并列按名字升序稳定可复现`() {
        // 红点：并列键漏掉名字升序，两次调用顺序漂移，相等断言会红。
        val inputs = listOf(
            TagCloudInput("史", 4),
            TagCloudInput("诗", 4),
            TagCloudInput("书", 4),
        )
        val first = builtOf(TagCloudLayout.layout(inputs))
        val second = builtOf(TagCloudLayout.layout(inputs))
        assertEquals(first.items.map { it.name }, second.items.map { it.name })
        assertEquals(listOf("书", "史", "诗"), first.items.map { it.name })
    }

    @Test
    fun `零计数标签入选最低桶并计入 zeroCountCount`() {
        // 红点：零计数被剔除出云或漏计留痕字段，条数 / 桶号断言会红。
        val result = TagCloudLayout.layout(
            listOf(TagCloudInput("热门", 9), TagCloudInput("冷门", 0)),
        )
        val built = builtOf(result)
        assertEquals(2, built.items.size)
        assertEquals(1, built.zeroCountCount)
        val cold = built.items.first { it.name == "冷门" }
        assertEquals(0, cold.bucket)
    }

    @Test
    fun `负数计数与负数热度钳零并计入 dirtyCount 不抛异常`() {
        // 红点：脏数据抛异常、未钳零或漏计 dirtyCount，字段断言会红。
        val result = TagCloudLayout.layout(
            listOf(TagCloudInput("脏标", bookCount = -3, weight = -1.0)),
        )
        val built = builtOf(result)
        assertEquals(2, built.dirtyCount)
        val item = built.items.first()
        assertEquals(0L, item.bookCount)
        assertEquals(null, item.weight)
    }

    @Test
    fun `万亿级计数不溢出且分数为有限值`() {
        // 红点：大计数沿计数链溢出成 NaN / Infinity，有限性断言会红。
        val result = TagCloudLayout.layout(
            listOf(TagCloudInput("大部头", 1_000_000_000_000L)),
        )
        val built = builtOf(result)
        assertTrue(built.items.first().score.isFinite())
        assertEquals(1, built.items.size)
    }

    @Test
    fun `十万标签规模截断数与入选条数正确`() {
        // 红点：大集合排序 / 分桶退化，条数或截断数断言会红。
        val inputs = (0 until 100_000).map { TagCloudInput("t$it", it.toLong()) }
        val result = TagCloudLayout.layout(inputs, maxDisplay = 50)
        val built = builtOf(result)
        assertEquals(50, built.items.size)
        assertEquals(100_000, built.totalCount)
        assertEquals(99_950, built.truncatedCount)
    }

    @Test
    fun `字号档表为空落 InvalidTierTable`() {
        // 红点：空档表被兜底成默认三档，拒绝态断言会红。
        val result = TagCloudLayout.layout(
            listOf(TagCloudInput("甲", 3)),
            fontTiers = emptyList(),
        )
        assertTrue(result is TagCloudResult.InvalidTierTable)
    }

    @Test
    fun `字号档表含非正 sp 落 InvalidTierTable`() {
        // 红点：非法 sp 被夹取到最近档，拒绝态断言会红。
        val bad = listOf(FontTier(0, 0.0, "零"))
        val result = TagCloudLayout.layout(listOf(TagCloudInput("甲", 3)), fontTiers = bad)
        assertTrue(result is TagCloudResult.InvalidTierTable)
    }

    @Test
    fun `条数上限非正落 InvalidLimit`() {
        // 红点：非法上限被静默放宽成默认值，拒绝态断言会红。
        val result = TagCloudLayout.layout(listOf(TagCloudInput("甲", 3)), maxDisplay = 0)
        assertTrue(result is TagCloudResult.InvalidLimit)
    }

    @Test
    fun `八十字超长标签名原样保留并计入 overlongCount`() {
        // 红点：超长名被截断 / 改写，长度与留痕字段断言会红。
        val longName = "字".repeat(80)
        val result = TagCloudLayout.layout(listOf(TagCloudInput(longName, 2)))
        val built = builtOf(result)
        assertEquals(80, built.items.first().name.length)
        assertEquals(1, built.overlongCount)
    }

    @Test
    fun `同名标签合并计数且 mergedDuplicateCount 正确`() {
        // 红点：同名未合并成两条，或合并漏加计数，条数 / 计数断言会红。
        val result = TagCloudLayout.layout(
            listOf(TagCloudInput("历史", 3), TagCloudInput("历史", 4)),
        )
        val built = builtOf(result)
        assertEquals(1, built.items.size)
        assertEquals(7L, built.items.first().bookCount)
        assertEquals(1, built.mergedDuplicateCount)
    }

    @Test
    fun `超上限截尾不聚合其他片截断数正确`() {
        // 红点：尾部被合并成「其他」片，或截断数算错，条数断言会红。
        val result = TagCloudLayout.layout(
            listOf(
                TagCloudInput("甲", 5),
                TagCloudInput("乙", 4),
                TagCloudInput("丙", 3),
                TagCloudInput("丁", 2),
                TagCloudInput("戊", 1),
            ),
            maxDisplay = 2,
        )
        val built = builtOf(result)
        assertEquals(2, built.items.size)
        assertEquals(3, built.truncatedCount)
        assertEquals(listOf("甲", "乙"), built.items.map { it.name })
    }

    @Test
    fun `热度抬升复合分使高热度标签排在同计数标签之前`() {
        // 红点：热度项未折减进复合分，排序名次断言会红。
        val result = TagCloudLayout.layout(
            listOf(
                TagCloudInput("冷门", 10, weight = null),
                TagCloudInput("热门", 10, weight = 1000.0),
            ),
        )
        val built = builtOf(result)
        assertEquals("热门", built.items.first().name)
        assertTrue(built.items.first().score > built.items.last().score)
    }

    @Test
    fun `fromTaxonomy 复用归一层正式名不重写归一`() {
        // 红点：回收入口丢掉归一层结果或自行再归一，名字清单断言会红。
        val taxonomy = TagTaxonomyBuilder.build(listOf("网文", "玄幻/仙侠"))
        val result = TagCloudLayout.fromTaxonomy(
            taxonomyResult = taxonomy,
            bookCounts = mapOf("小说" to 4, "玄幻" to 2, "仙侠" to 2),
        )
        val built = builtOf(result)
        assertEquals(setOf("小说", "玄幻", "仙侠"), built.items.map { it.name }.toSet())
    }

    @Test
    fun `同输入两次调用逐项相等确定性`() {
        // 红点：排序 / 分桶混入不稳定序或可变状态，两次结果逐项相等断言会红。
        val inputs = listOf(
            TagCloudInput("甲", 8, weight = 2.0),
            TagCloudInput("乙", 3),
            TagCloudInput("丙", 5, weight = 1.0),
        )
        val first = builtOf(TagCloudLayout.layout(inputs))
        val second = builtOf(TagCloudLayout.layout(inputs))
        assertEquals(first.items.map { it.name to it.bucket }, second.items.map { it.name to it.bucket })
        assertEquals(first.totalCount, second.totalCount)
    }

    @Test
    fun `自定义字号档表档位 sp 按桶回源`() {
        // 红点：档位表未被取用或桶号与档位错位，sp 断言会红。
        val tiers = listOf(FontTier(0, 10.0, "弱"), FontTier(1, 20.0, "主"))
        val result = TagCloudLayout.layout(
            listOf(TagCloudInput("高", 90), TagCloudInput("低", 1)),
            fontTiers = tiers,
        )
        val built = builtOf(result)
        val byName = built.items.associateBy { it.name }
        assertEquals(10.0, byName.getValue("低").fontTier.sp, 1e-9)
        assertEquals(20.0, byName.getValue("高").fontTier.sp, 1e-9)
    }

    @Test
    fun `默认三档表档位数对齐 P2 同屏不超三档`() {
        // 红点：默认档表被加到第四档，档数断言会红。
        assertEquals(3, DEFAULT_FONT_TIERS.size)
        assertTrue(DEFAULT_FONT_TIERS.all { it.sp > 0.0 })
    }
}
