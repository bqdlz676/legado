package io.legado.app.core.text.layout.metric

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 字体度量适配单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单①–⑪：CJK 全宽、ASCII 半宽、代理对整字一次测量、组合序列不重复计宽、
 * 同档缓存命中、超上限 LRU 淘汰、兜底全宽并计数、行首挤压系数、空白与全角空格宽不同、
 * 禁则判定、统计与输入一致；另附行尾挤压与空文本兜底两例。
 */
class MetricPolicyTest {

    private companion object {
        const val REN = 0x4EBA // 人
        const val X = 0x78 // x
        const val A = 0x61 // a
        const val SUPP = 0x20000 // 𠀀，补充平面代理对
        const val PUA = 0xE000 // 私用区，未知字
        const val COMMA_FULL = 0xFF0C // ，
        const val BOOK_OPEN = 0x300A // 《
        const val MARK = 0x0301 // 组合锐音符
        const val IDEO_SPACE = 0x3000 // 全角空格
        const val SIZE = 16f
    }

    /** 记录每次测量入参的非兜底测量器，用于核对代理对只测一次。 */
    private class CountingMeasurer : GlyphMeasurer {
        val calls = mutableListOf<Int>()
        override fun widthOf(codePoint: Int, fontSize: Float): Float {
            calls.add(codePoint)
            return fontSize * 0.6f
        }
    }

    /** ① CJK 全宽等于字号。 */
    @Test
    fun `cjk full width equals font size`() {
        assertEquals(SIZE, CharWidth.widthOf(REN, SIZE), 0.001f)
        assertEquals(SIZE, MeasurePolicy().width("人", SIZE), 0.001f)
    }

    /** ② ASCII 半宽按表：半宽比例 0.5。 */
    @Test
    fun `ascii half width follows table`() {
        assertEquals(SIZE * CharWidth.HALF_RATIO, CharWidth.widthOf(X, SIZE), 0.001f)
    }

    /** ③ 代理对按整字一次测量：测量器只被调一次，入参为补充平面码点。 */
    @Test
    fun `surrogate pair measured once as whole char`() {
        val measurer = CountingMeasurer()
        val policy = MeasurePolicy(measurer = measurer)
        policy.width("𠀀", SIZE)
        assertEquals(1, measurer.calls.size)
        assertEquals(SUPP, measurer.calls.first())
    }

    /** ④ 组合序列不重复计宽：附加符零宽，整串宽等于基字宽。 */
    @Test
    fun `combining mark adds zero width`() {
        val plain = MeasurePolicy().width("a", SIZE)
        val composed = MeasurePolicy().width("a\u0301", SIZE)
        assertEquals(plain, composed, 0.001f)
        assertEquals(0f, CharWidth.widthOf(MARK, SIZE), 0.001f)
    }

    /** ⑤ 字号分档后同档同字命中缓存：二次调用走命中。 */
    @Test
    fun `same band hits cache on second call`() {
        val cache = WidthCache(maxEntries = 64)
        val policy = MeasurePolicy(cache = cache)
        policy.width("人", SIZE)
        policy.width("人", SIZE)
        assertEquals(1, cache.hits)
        assertEquals(0, cache.evictions)
    }

    /** ⑥ 超上限按 LRU 淘汰：容量 2，填入 3 个不同码点后只留 2 条，有淘汰。 */
    @Test
    fun `over limit evicts lru oldest`() {
        val cache = WidthCache(maxEntries = 2)
        repeat(3) { i ->
            cache.widthOf(REN + i, SIZE) { codePoint, fontSize -> fontSize }
        }
        assertEquals(2, cache.size())
        assertTrue(cache.evictions >= 1)
    }

    /** ⑦ 兜底测量器对未知字给全宽并计数：宽=字号，统计兜底次数=字数。 */
    @Test
    fun `fallback measurer gives full width and counts`() {
        val policy = MeasurePolicy()
        val width = policy.width("\uE000", SIZE)
        assertEquals(SIZE, width, 0.001f)
        assertEquals(1, policy.stats().fallbackCount)
    }

    /** ⑧ 行首挤压系数生效：首字宽乘系数。 */
    @Test
    fun `lead squeeze scale applies to first char`() {
        val policy = MeasurePolicy()
        policy.leadScale = 0.7f
        assertEquals(SIZE * 0.7f, policy.width("人", SIZE), 0.001f)
    }

    /** ⑨ 空白与全角空格宽不同：ASCII 空格窄于全角空格。 */
    @Test
    fun `ascii space narrower than ideographic space`() {
        val policy = MeasurePolicy()
        assertTrue(policy.width(" ", SIZE) < policy.width("\u3000", SIZE))
        assertEquals(SIZE, CharWidth.widthOf(IDEO_SPACE, SIZE), 0.001f)
    }

    /** ⑩ 禁则字符判定正确：闭标点禁行首，开括号禁行尾，反向不成立。 */
    @Test
    fun `kinsoku no start and no end classify correctly`() {
        val policy = MeasurePolicy()
        assertTrue(policy.isNoStart(COMMA_FULL))
        assertTrue(policy.isNoEnd(BOOK_OPEN))
        assertTrue(!policy.isNoEnd(COMMA_FULL))
        assertTrue(!policy.isNoStart(BOOK_OPEN))
    }

    /** ⑪ 统计与输入一致：调用 1 次、2 字、总宽=两字宽之和、均值=总宽/字数。 */
    @Test
    fun `stats agree with input`() {
        val policy = MeasurePolicy()
        val total = policy.width("ab", SIZE)
        val stats = policy.stats()
        assertEquals(1, stats.measureCalls)
        assertEquals(2, stats.charCount)
        assertEquals(total, stats.totalWidth(), 0.001f)
        assertEquals(total / 2f, stats.averageCharWidth(), 0.001f)
        assertEquals(2, stats.fallbackCount)
    }

    /** 附：行尾挤压系数生效。 */
    @Test
    fun `trail squeeze scale applies to last char`() {
        val policy = MeasurePolicy()
        policy.trailScale = 0.8f
        assertEquals(SIZE * 0.8f, policy.width("人", SIZE), 0.001f)
    }

    /** 附：空文本与非正字号返回零宽，不产生统计字位。 */
    @Test
    fun `empty or nonpositive font size yields zero width`() {
        val policy = MeasurePolicy()
        assertEquals(0f, policy.width("", SIZE), 0.001f)
        assertEquals(0f, policy.width("人", 0f), 0.001f)
        assertEquals(0, policy.stats().charCount)
    }
}
