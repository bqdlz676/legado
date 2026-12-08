package io.legado.app.core.host.card

import io.legado.app.core.host.card.CardModelNormalizeContract.NormalizeResult.Degraded
import io.legado.app.core.host.card.CardModelNormalizeContract.NormalizeResult.InsufficientData
import io.legado.app.core.host.card.CardModelNormalizeContract.NormalizeResult.Normalized
import io.legado.app.core.host.card.CardModelNormalizeContract.NormalizeResult.Rejected
import io.legado.app.core.host.card.CardModelNormalizeContract.NormalizeResult
import io.legado.app.core.host.card.CardModelNormalizeContract.RawCard
import io.legado.app.core.host.card.CardModelNormalizeContract.RawField
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [CardModelNormalizeContract] 卡片模型归一单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖口径：齐全归一、可选槽缺失降级、类型不符拒绝、同键多来源去重合并、乱序重排、
 * 空输入、单卡、超大列表可复现、同键次序兜底、未知类型、extras 类型不符、混合批次隔离、
 * 稳定键空白拒绝、同位次异键兜底。每条用例标注「改坏哪条生产规则会让它红」。
 */
class CardModelNormalizeContractTest {

    /** 齐全夹具：可选槽全部给文本，默认归一落 Normalized；缺槽用例显式传 Missing 覆盖。 */
    private fun raw(
        key: String,
        order: Int = 0,
        source: String = "src-a",
        tag: String = "book",
        title: String = "标题$key",
        subtitle: RawField = RawField.Text("题注$key"),
        badge: RawField = RawField.Text("角标$key"),
        coverRef: RawField = RawField.Text("cover-$key"),
        metaLines: List<RawField> = listOf(RawField.Text("作者$key")),
        extras: Map<String, RawField> = emptyMap(),
        stableKey: String? = key,
    ): RawCard = RawCard(
        typeTag = tag,
        stableKey = stableKey,
        title = RawField.Text(title),
        subtitle = subtitle,
        badge = badge,
        coverRef = coverRef,
        metaLines = metaLines,
        extras = extras,
        source = source,
        declaredOrder = order,
    )

    private fun normalize(cards: List<RawCard>): NormalizeResult =
        CardModelNormalizeContract.normalize(cards)

    @Test
    fun `齐全归一出 Normalized 且槽位逐位保留`() {
        // 红点：任一槽位在归一链路被丢 / 被改写，对应断言会红。
        val cards = listOf(
            raw("b", order = 0),
            raw(
                "a", order = 1,
                metaLines = listOf(RawField.Text("作者甲")),
                extras = mapOf("progress" to RawField.Text("0.4")),
            ),
        )
        val result = normalize(cards)
        assertTrue(result is Normalized)
        val out = result as Normalized
        assertEquals(2, out.cards.size)
        assertTrue(out.rejected.isEmpty())
        // 位次 0 的 b 排在前；次序错乱由 declaredOrder 重排。
        assertEquals(listOf("b", "a"), out.cards.map { it.key })
        assertEquals("作者甲", out.cards[1].content.metaLines.single())
        assertEquals("0.4", out.cards[1].content.extras["progress"])
        assertEquals("角标a", out.cards[1].content.badge)
        assertEquals("cover-a", out.cards[1].content.coverRef)
    }

    @Test
    fun `可选槽缺失落 Degraded 并附缺损字段清单`() {
        // 红点：缺损槽位没进 issues，或降级卡片被整卡拒掉，断言会红。
        val result = normalize(
            listOf(
                raw(
                    "a",
                    subtitle = RawField.Missing,
                    badge = RawField.Missing,
                    coverRef = RawField.Missing,
                    metaLines = emptyList(),
                ),
            ),
        )
        assertTrue(result is Degraded)
        val degraded = result as Degraded
        assertEquals(1, degraded.cards.size)
        val slots = degraded.issues.map { it.field }.toSet()
        assertTrue("subtitle" in slots)
        assertTrue("badge" in slots)
        assertTrue("cover-ref" in slots)
        assertTrue("meta-lines" in slots)
        assertTrue(degraded.rejected.isEmpty())
    }

    @Test
    fun `标题类型不符整卡拒绝并给原因`() {
        // 红点：类型不符被拼串兜底放行，或拒绝原因不含槽位与类型对照，断言会红。
        val bad = raw("a").copy(title = RawField.WrongType("text", "number"))
        val result = normalize(listOf(bad))
        assertTrue(result is Rejected)
        val rejected = result as Rejected
        assertEquals(1, rejected.rejected.size)
        assertTrue(rejected.reason.contains("全部被拒"))
        assertTrue(rejected.rejected.first().reason.contains("类型不符"))
        assertTrue(rejected.rejected.first().reason.contains("title"))
    }

    @Test
    fun `同键多来源去重并合并来源留痕`() {
        // 红点：去重把来源出处静默抹掉，或两卡未合并导致 size=2，断言会红。
        val first = raw("dup", source = "src-b", order = 1)
        val second = raw("dup", source = "src-a", order = 0)
        val result = normalize(listOf(first, second))
        val out = result as Normalized
        assertEquals(1, out.cards.size)
        assertEquals(listOf("src-a", "src-b"), out.cards.first().sources)
    }

    @Test
    fun `顺序错乱按声明位次确定性重排`() {
        // 红点：排序改用输入顺序或字典序，keys 序列断言会红。
        val scrambled = listOf(raw("c", order = 3), raw("a", order = 1), raw("b", order = 2))
        val result = normalize(scrambled)
        val out = result as Normalized
        assertEquals(listOf("a", "b", "c"), out.cards.map { it.key })
    }

    @Test
    fun `空输入落 InsufficientData 不猜默认列表`() {
        // 红点：空输入被当成空 Normalized，类型断言会红。
        val result = normalize(emptyList())
        assertTrue(result is InsufficientData)
        assertTrue((result as InsufficientData).reason.contains("空"))
    }

    @Test
    fun `单张齐全卡片归一成功`() {
        val result = normalize(listOf(raw("only")))
        val out = result as Normalized
        assertEquals(1, out.cards.size)
        assertEquals("only", out.cards.single().key)
        assertEquals("题注only", out.cards.single().content.subtitle)
    }

    @Test
    fun `超大列表归一不丢键且两次调用逐位一致`() {
        // 红点：超大批次下丢键 / 排序抖动，第二次结果与第一次不等。
        val batch = List(200) { index ->
            raw("book-$index", order = index, source = if (index % 2 == 0) "src-a" else "src-b")
        }
        val first = normalize(batch)
        val second = normalize(batch)
        val out = first as Normalized
        assertEquals(200, out.cards.size)
        assertEquals(first, second)
        assertEquals("book-0", out.cards.first().key)
        assertEquals("book-199", out.cards.last().key)
    }

    @Test
    fun `同键合并时缺损更少者当选同位次按来源兜底`() {
        // 红点：代表选取没按缺损条数优先，贫卡顶掉全卡；或同位次兜底键不确定。
        val poor = raw("dup", order = 0, subtitle = RawField.Missing, source = "src-b")
        val rich = raw("dup", order = 1, source = "src-a")
        val result = normalize(listOf(poor, rich))
        val out = result as Normalized
        assertEquals(1, out.cards.size)
        assertEquals("题注dup", out.cards.first().content.subtitle)
        assertEquals("角标dup", out.cards.first().content.badge)
        assertEquals(listOf("src-a", "src-b"), out.cards.first().sources)
    }

    @Test
    fun `未知卡片类型落 Rejected 并记录标签原文`() {
        // 红点：未登记标签被猜成默认类型放行，类型断言会红。
        val unknown = raw("x", tag = "legacy-widget")
        val result = normalize(listOf(unknown))
        assertTrue(result is Rejected)
        val rejected = result as Rejected
        assertEquals(1, rejected.rejected.size)
        assertTrue(rejected.rejected.first().reason.contains("未知卡片类型"))
        assertTrue(rejected.rejected.first().reason.contains("legacy-widget"))
    }

    @Test
    fun `extras 类型不符整卡拒绝`() {
        val bad = raw("x", extras = mapOf("progress" to RawField.WrongType("text", "boolean")))
        val result = normalize(listOf(bad))
        assertTrue(result is Rejected)
        val rejected = result as Rejected
        assertTrue(rejected.rejected.first().reason.contains("extras:progress"))
    }

    @Test
    fun `混合批次被拒卡片单列不混入可展示序列`() {
        // 红点：被拒卡混进 cards，或被静默丢掉导致 rejected 为空，断言会红。
        val mixed = listOf(
            raw("ok-1"),
            raw("bad").copy(title = RawField.WrongType("text", "number")),
            raw("ok-2"),
        )
        val result = normalize(mixed)
        val out = result as Normalized
        assertEquals(2, out.cards.size)
        assertEquals(1, out.rejected.size)
        assertEquals(setOf("ok-1", "ok-2"), out.cards.map { it.key }.toSet())
    }

    @Test
    fun `稳定键空白整卡拒绝`() {
        // 红点：空白键被兜底成随机键入库，类型 / 原因断言会红。
        val noKey = raw("k", stableKey = "   ")
        val result = normalize(listOf(noKey))
        assertTrue(result is Rejected)
        val rejected = result as Rejected
        assertTrue(rejected.rejected.first().reason.contains("稳定标识"))
    }

    @Test
    fun `同位次异键按稳定键字典序兜底`() {
        // 红点：同位次下排序退化到输入顺序，keys 序列断言会红。
        val sameOrder = listOf(raw("zeta", order = 2), raw("alpha", order = 2), raw("mid", order = 2))
        val result = normalize(sameOrder)
        val out = result as Normalized
        assertEquals(listOf("alpha", "mid", "zeta"), out.cards.map { it.key })
    }

    @Test
    fun `over limit batch falls to insufficient data`() {
        val batch = List(CardModelNormalizeContract.MAX_CARDS_PER_BATCH + 1) { index ->
            raw("book-$index", order = index)
        }
        val result = normalize(batch)
        assertTrue(result is InsufficientData)
        assertTrue((result as InsufficientData).reason.contains("上限"))
    }

    @Test
    fun `subtitle wrong type rejects card`() {
        val bad = raw("x").copy(subtitle = RawField.WrongType("text", "boolean"))
        val result = normalize(listOf(bad))
        assertTrue(result is Rejected)
        val rejected = result as Rejected
        assertTrue(rejected.rejected.first().reason.contains("subtitle"))
    }
}
