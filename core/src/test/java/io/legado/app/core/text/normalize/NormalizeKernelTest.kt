package io.legado.app.core.text.normalize

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 字面归一内核单测：单字映射、长键优先、未命中保留、零宽剔除、反查、空表恒等、
 * LRU 缓存一致与计数、三档 profile 差异。纯 JVM 夹具，不读资产、不联网。
 */
class NormalizeKernelTest {

    /** 夹具：繁简表 後 → 后。 */
    private fun tradTable(): NormalizeTable = NormalizeTable(
        entries = mapOf("後" to "后"),
        group = NormalizeProfile.GROUP_TRAD,
    )

    /** 夹具：异体表 菴 → 庵。 */
    private fun variantTable(): NormalizeTable = NormalizeTable(
        entries = mapOf("菴" to "庵"),
        group = NormalizeProfile.GROUP_VARIANT,
    )

    /** 夹具：避讳表 玄 → 元（夹具方向仅演示分组口径，真实方向由台账定）。 */
    private fun tabooTable(): NormalizeTable = NormalizeTable(
        entries = mapOf("玄" to "元"),
        group = NormalizeProfile.GROUP_TABOO,
    )

    /** 夹具：标点表 全角逗号 → 半角逗号。 */
    private fun punctTable(): NormalizeTable = NormalizeTable(
        entries = mapOf("，" to ","),
        group = NormalizeProfile.GROUP_PUNCT,
    )

    /** ① 单字映射：繁体「後」折叠为正字「后」，命中留痕记规则 id 与位置。 */
    @Test
    fun `single char maps to canonical glyph`() {
        val normalizer = TextNormalizer.of(tradTable())
        val result = normalizer.normalize("後人")
        assertEquals("后人", result.text)
        assertTrue(result.changed)
        assertEquals(1, result.hits.size)
        val hit = result.hits.first()
        assertEquals(NormalizeProfile.GROUP_TRAD, hit.ruleId)
        assertEquals("後", hit.source)
        assertEquals("后", hit.target)
        assertEquals(0, hit.start)
        assertEquals(1, hit.end)
    }

    /** ② 二字长键优先于单字：「於戲」整体并为「呜呼」，不被单字键拆成「于戏」。 */
    @Test
    fun `two char long key wins over single char keys`() {
        val table = NormalizeTable(
            entries = mapOf(
                "於戲" to "呜呼",
                "於" to "于",
                "戲" to "戏",
            ),
            group = NormalizeProfile.GROUP_TRAD,
        )
        val result = TextNormalizer.of(table).normalize("於戲")
        assertEquals("呜呼", result.text)
        assertEquals(1, result.hits.size)
        assertEquals("於戲", result.hits.first().source)
        assertEquals("呜呼", result.hits.first().target)
        assertEquals(0, result.hits.first().start)
        assertEquals(2, result.hits.first().end)
    }

    /** ③ 未命中字原样保留：无映射的字不改动，changed 为 false、hits 为空。 */
    @Test
    fun `unmatched chars are preserved verbatim`() {
        val normalizer = TextNormalizer.of(tradTable())
        val result = normalizer.normalize("泰山")
        assertEquals("泰山", result.text)
        assertFalse(result.changed)
        assertTrue(result.hits.isEmpty())
    }

    /** ④ 零宽字符剔除且有命中留痕：零宽空格被剥掉，规则 id 为剔零宽，位置记原文下标。 */
    @Test
    fun `zero width chars are stripped and recorded`() {
        val normalizer = TextNormalizer.of(tradTable())
        // 用码位拼出零宽空格，避免源码里依赖不可见字面量被编辑链吞掉。
        val raw = "後" + "\u200B" + "人"
        val result = normalizer.normalize(raw)
        assertEquals("后人", result.text)
        val zeroWidthHit = result.hits.firstOrNull { it.ruleId == NormalizeRule.RULE_DROP_ZERO_WIDTH }
        assertTrue("应留痕剔零宽命中", zeroWidthHit != null)
        assertEquals(1, zeroWidthHit!!.start)
        assertEquals(2, zeroWidthHit.end)
        assertEquals("", zeroWidthHit.target)
    }

    /** ⑤ 反向查询拿到原字：由正字「后」反查到源形「後」。 */
    @Test
    fun `reverse lookup returns source glyphs`() {
        val table = tradTable()
        assertEquals("后", table.lookup("後"))
        assertEquals(listOf("後"), table.reverse("后"))
        assertTrue(table.reverse("不存在").isEmpty())
    }

    /** ⑥ 空表退化为恒等：identity 为 true，归一结果原文直返，不抛异常。 */
    @Test
    fun `empty table degenerates to identity`() {
        val empty = NormalizeTable.empty()
        assertTrue(empty.identity)
        assertEquals(0, empty.size)
        val normalizer = TextNormalizer.of(empty)
        val result = normalizer.normalize("國後菴")
        assertEquals("國後菴", result.text)
        assertFalse(result.changed)
        assertTrue(result.hits.isEmpty())
    }

    /** ⑦ LRU 缓存：同一输入两次归一结果一致，第二次命中且命中计数增加。 */
    @Test
    fun `lru cache hit returns same result and increments count`() {
        val cache = NormalizeCache()
        val normalizer = TextNormalizer.of(tradTable())

        val first = cache.get("後人") { normalizer.normalize(it) }
        assertEquals(0, cache.hits())
        assertEquals(1, cache.misses())

        val second = cache.get("後人") { normalizer.normalize(it) }
        assertEquals(1, cache.hits())
        assertEquals(1, cache.misses())
        assertEquals(first.text, second.text)
        assertEquals(first.hits, second.hits)
    }

    /** ⑧ 三档 profile 差异：严格只繁简；通行加异体；宽松再加避讳与标点统一。 */
    @Test
    fun `three profiles differ per definition`() {
        val tables = listOf(tradTable(), variantTable(), tabooTable(), punctTable())
        val raw = "後菴玄，"

        val strict = TextNormalizer.of(*tables.toTypedArray(), profile = NormalizeProfile.STRICT)
            .normalize(raw)
        assertEquals("后菴玄，", strict.text)

        val common = TextNormalizer.of(*tables.toTypedArray(), profile = NormalizeProfile.COMMON)
            .normalize(raw)
        assertEquals("后庵玄，", common.text)

        val loose = TextNormalizer.of(*tables.toTypedArray(), profile = NormalizeProfile.LOOSE)
            .normalize(raw)
        assertEquals("后庵元,", loose.text)
        assertTrue(loose.hits.any { it.ruleId == NormalizeRule.RULE_UNIFY_PUNCT })
    }

    /** 空输入恒等：空串直返，无改动、无命中，不抛。 */
    @Test
    fun `empty input stays identity`() {
        val normalizer = TextNormalizer.of(tradTable())
        val result = normalizer.normalize("")
        assertEquals("", result.text)
        assertFalse(result.changed)
        assertTrue(result.hits.isEmpty())
    }
}
