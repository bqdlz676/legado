package io.legado.app.core.tagcloud.layout

import io.legado.app.core.tagcloud.layout.TagCloudBagLayout.BagLayoutResult
import io.legado.app.core.tagcloud.layout.TagCloudBagLayout.FontTier
import io.legado.app.core.tagcloud.layout.TagCloudBagLayout.LayoutMetrics
import io.legado.app.core.tagcloud.layout.TagCloudBagLayout.LayoutTag
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [TagCloudBagLayout] 二维袋状排布纯函数单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：权重归一化分档、全同权重落中位档、极差两端夹紧、行袋折行、
 * 纵向超界省略留痕、超宽夹紧截断留痕、脏数据钳零；空集 / 容器非法 / 档表非法 / 度量非法 /
 * 上限非法各有确定分支。每条用例标注「改坏哪条生产规则会让它红」。
 */
class TagCloudBagLayoutTest {

    private val threeTiers = listOf(
        FontTier(0, 12.0, "弱"),
        FontTier(1, 14.0, "中"),
        FontTier(2, 16.0, "主"),
    )

    /** 取成袋结果；非成袋分支由各用例先断言状态再取字段。 */
    private fun builtOf(result: BagLayoutResult): BagLayoutResult.Built =
        result as BagLayoutResult.Built

    @Test
    fun `空标签集合落 EmptyInput 不抛异常`() {
        // 红点：空集被兜底成空袋或抛异常，分支断言会红。
        val result = TagCloudBagLayout.layout(
            tags = emptyList(),
            containerWidth = 360,
            containerHeight = 240,
            fontTiers = threeTiers,
        )
        assertTrue(result is BagLayoutResult.EmptyInput)
    }

    @Test
    fun `跳过空名后无有效标签落 EmptyInput`() {
        // 红点：纯空白名被当成有效标签入袋，EmptyInput 断言会红。
        val result = TagCloudBagLayout.layout(
            tags = listOf(LayoutTag("   ", 3.0), LayoutTag("\t", 1.0)),
            containerWidth = 360,
            containerHeight = 240,
            fontTiers = threeTiers,
        )
        assertTrue(result is BagLayoutResult.EmptyInput)
    }

    @Test
    fun `容器宽高非正落 InvalidContainer`() {
        // 红点：零尺寸被按 1px 排版，InvalidContainer 断言会红。
        val result = TagCloudBagLayout.layout(
            tags = listOf(LayoutTag("春秋", 1.0)),
            containerWidth = 0,
            containerHeight = 240,
            fontTiers = threeTiers,
        )
        assertTrue(result is BagLayoutResult.InvalidContainer)
    }

    @Test
    fun `留白把内框挤成非正落 InvalidContainer`() {
        // 红点：留白大于半宽仍硬排，InvalidContainer 断言会红。
        val metrics = LayoutMetrics(paddingPx = 200)
        val result = TagCloudBagLayout.layout(
            tags = listOf(LayoutTag("春秋", 1.0)),
            containerWidth = 120,
            containerHeight = 240,
            fontTiers = threeTiers,
            metrics = metrics,
        )
        assertTrue(result is BagLayoutResult.InvalidContainer)
    }

    @Test
    fun `档表为空或 sp 非正落 InvalidTierTable`() {
        // 红点：空档表拿默认档顶上，InvalidTierTable 断言会红。
        val emptyTable = TagCloudBagLayout.layout(
            tags = listOf(LayoutTag("春秋", 1.0)),
            containerWidth = 360,
            containerHeight = 240,
            fontTiers = emptyList(),
        )
        assertTrue(emptyTable is BagLayoutResult.InvalidTierTable)

        val badSp = TagCloudBagLayout.layout(
            tags = listOf(LayoutTag("春秋", 1.0)),
            containerWidth = 360,
            containerHeight = 240,
            fontTiers = listOf(FontTier(0, 0.0, "非法")),
        )
        assertTrue(badSp is BagLayoutResult.InvalidTierTable)
    }

    @Test
    fun `度量参数非法落 InvalidMetrics`() {
        // 红点：负间隙 / 零字宽被猜默认值，InvalidMetrics 断言会红。
        val badMetrics = LayoutMetrics(charWidthPx = 0.0, gapPx = -1)
        val result = TagCloudBagLayout.layout(
            tags = listOf(LayoutTag("春秋", 1.0)),
            containerWidth = 360,
            containerHeight = 240,
            fontTiers = threeTiers,
            metrics = badMetrics,
        )
        assertTrue(result is BagLayoutResult.InvalidMetrics)
    }

    @Test
    fun `显示条数上限非正落 InvalidLimit`() {
        // 红点：≤0 上限被静默放宽，InvalidLimit 断言会红。
        val result = TagCloudBagLayout.layout(
            tags = listOf(LayoutTag("春秋", 1.0)),
            containerWidth = 360,
            containerHeight = 240,
            fontTiers = threeTiers,
            maxDisplay = 0,
        )
        assertTrue(result is BagLayoutResult.InvalidLimit)
    }

    @Test
    fun `单标签成袋落中位档矩形不越界`() {
        // 红点：单标签被抽签落顶 / 落底档，或矩形越出容器，档位 / 边界断言会红。
        val result = TagCloudBagLayout.layout(
            tags = listOf(LayoutTag("春秋", 7.0)),
            containerWidth = 360,
            containerHeight = 240,
            fontTiers = threeTiers,
        )
        val built = builtOf(result)
        assertEquals(1, built.placed.size)
        val item = built.placed.first()
        assertEquals(1, item.rank)
        assertEquals(1, item.tierIndex)
        assertTrue(item.rect.x >= 0 && item.rect.y >= 0)
        assertTrue(item.rect.x + item.rect.width <= 360)
        assertTrue(item.rect.y + item.rect.height <= 240)
    }

    @Test
    fun `全同权重落同一档位`() {
        // 红点：并列样本因极差为 0 被除零退化成最低档，档下标一致性断言会红。
        val result = TagCloudBagLayout.layout(
            tags = listOf(
                LayoutTag("春秋", 5.0),
                LayoutTag("战国", 5.0),
                LayoutTag("西汉", 5.0),
            ),
            containerWidth = 360,
            containerHeight = 240,
            fontTiers = threeTiers,
        )
        val built = builtOf(result)
        val tiers = built.placed.map { it.tierIndex }.toSet()
        assertEquals(1, tiers.size)
        assertEquals(1, tiers.first())
    }

    @Test
    fun `权重差极大最高落顶档最低落底档`() {
        // 红点：分档方向反了或档位溢出，档下标断言会红。
        val result = TagCloudBagLayout.layout(
            tags = listOf(
                LayoutTag("热榜", 1_000_000.0),
                LayoutTag("温榜", 1_000.0),
                LayoutTag("冷榜", 1.0),
            ),
            containerWidth = 480,
            containerHeight = 240,
            fontTiers = threeTiers,
        )
        val built = builtOf(result)
        val byName = built.placed.associateBy { it.name }
        assertEquals(2, byName.getValue("热榜").tierIndex)
        assertEquals(0, byName.getValue("冷榜").tierIndex)
        assertTrue(byName.getValue("温榜").tierIndex in 0..2)
    }

    @Test
    fun `标签超出可容纳数降级省略并留省略数`() {
        // 红点：纵向超界被叠压或缩小硬塞，omittedCount 与越界断言会红。
        val tags = (1..40).map { LayoutTag("标签$it", it.toDouble()) }
        val result = TagCloudBagLayout.layout(
            tags = tags,
            containerWidth = 240,
            containerHeight = 120,
            fontTiers = threeTiers,
        )
        val built = builtOf(result)
        assertTrue(built.omittedCount > 0)
        assertEquals(tags.size, built.totalCount)
        assertEquals(built.placed.size, built.totalCount - built.omittedCount)
        built.placed.forEach {
            assertTrue(it.rect.y + it.rect.height <= 120)
            assertTrue(it.rect.x + it.rect.width <= 240)
        }
    }

    @Test
    fun `单标签超宽被夹紧并标截断`() {
        // 红点：超宽标签按原宽溢出容器，或不标截断，truncated / 宽断言会红。
        val result = TagCloudBagLayout.layout(
            tags = listOf(LayoutTag("超长" + "长".repeat(20) + "名", 1.0)),
            containerWidth = 200,
            containerHeight = 240,
            fontTiers = threeTiers,
            metrics = LayoutMetrics(charWidthPx = 20.0, paddingPx = 10),
        )
        val built = builtOf(result)
        val item = built.placed.first()
        assertTrue(item.truncated)
        assertEquals(180, item.rect.width)
        assertTrue(item.estimatedWidth > item.rect.width)
        assertEquals(1, built.truncatedCount)
    }

    @Test
    fun `负权重钳零并留脏数据计数`() {
        // 红点：负权重被静默当 0 上色不留痕，dirtyCount 断言会红。
        val result = TagCloudBagLayout.layout(
            tags = listOf(
                LayoutTag("正常", 3.0),
                LayoutTag("脏值", -4.0),
            ),
            containerWidth = 360,
            containerHeight = 240,
            fontTiers = threeTiers,
        )
        val built = builtOf(result)
        assertEquals(1, built.dirtyCount)
        assertEquals(0.0, built.placed.first { it.name == "脏值" }.weight, 1e-9)
    }

    @Test
    fun `同输入两次排布逐项相等确定性`() {
        // 红点：排布混入随机 / 时钟，两次矩形与档位不一致，逐项比对会红。
        val tags = listOf(
            LayoutTag("玄幻", 80.0),
            LayoutTag("仙侠", 30.0),
            LayoutTag("散文", 6.0),
            LayoutTag("诗集", 2.0),
        )
        val first = builtOf(
            TagCloudBagLayout.layout(tags, 360, 240, threeTiers),
        )
        val second = builtOf(
            TagCloudBagLayout.layout(tags, 360, 240, threeTiers),
        )
        assertEquals(first.placed.size, second.placed.size)
        first.placed.zip(second.placed).forEach { (a, b) ->
            assertEquals(a.name, b.name)
            assertEquals(a.weight, b.weight, 1e-9)
            assertEquals(a.rect, b.rect)
            assertEquals(a.tierIndex, b.tierIndex)
            assertEquals(a.truncated, b.truncated)
        }
    }
}
