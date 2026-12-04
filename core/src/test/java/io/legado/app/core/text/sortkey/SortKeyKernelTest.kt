package io.legado.app.core.text.sortkey

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 汉字排序键内核单测：锁定音序 A→Z、同声按声调再按原字、多音字取注入主音、缺键落尾不抛、
 * 笔画 / 部首升降序、分组桶序与 `#` 殿后、`null` 排尾与解释降级标注。纯 JVM，无 android / ui 依赖。
 */
class SortKeyKernelTest {

    /** 造键构造器：三张注入表缺省为空，查不到即返回 `null`（模拟缺键）。 */
    private fun keys(
        py: Map<String, String> = emptyMap(),
        st: Map<String, Int> = emptyMap(),
        rd: Map<String, Int> = emptyMap(),
    ) = SortKeys(
        pinyinOf = { py[it] },
        strokesOf = { st[it] },
        radicalOf = { rd[it] },
    )

    /** 按键比较器排好序的条目序列；入参列表不被就地改写。 */
    private fun sorted(items: List<String?>, keys: SortKeys, mode: SortMode): List<String?> =
        items.sortedWith(KeyComparator(keys, mode))

    @Test
    fun `pinyin sorts a to z by syllable`() {
        // 断言①：音序按音节 A→Z；打乱输入后应回到 阿(a) → 白(bai) → 陈(chen)。
        val k = keys(py = mapOf("阿" to "a1", "白" to "bai2", "陈" to "chen2"))
        val out = sorted(listOf("白", "陈", "阿"), k, SortMode.PINYIN)
        assertEquals(listOf("阿", "白", "陈"), out)
    }

    @Test
    fun `same syllable orders by tone then original char`() {
        // 断言②：同音先按声调位（1<2<3<5），同声调再按原字码位；蚂与妈同为 ma1，妈码位在前。
        val k = keys(
            py = mapOf(
                "妈" to "ma1", "蚂" to "ma1", "麻" to "ma2", "马" to "ma3", "吗" to "ma5",
            ),
        )
        val out = sorted(listOf("马", "吗", "蚂", "妈", "麻"), k, SortMode.PINYIN)
        assertEquals(listOf("妈", "蚂", "麻", "马", "吗"), out)
    }

    @Test
    fun `polyphone uses injected primary reading`() {
        // 断言③：多音字取注入方给定的主音；「行」注入 xing2，键须落 xing 音节，不另挑 hang。
        val k = keys(py = mapOf("阿" to "a1", "白" to "bai2", "行" to "xing2"))
        val key = k.key("行", SortMode.PINYIN)
        assertTrue("键应含注入主音 xing，实得：$key", key.contains("xing"))
        val out = sorted(listOf("行", "阿", "白"), k, SortMode.PINYIN)
        assertEquals(listOf("阿", "白", "行"), out)
    }

    @Test
    fun `missing pinyin falls to tail without throwing`() {
        // 断言④：缺拼音不抛异常，落末尾段；有键条目按音节在前，缺键条目殿后。
        val k = keys(py = mapOf("阿" to "a1", "白" to "bai2"))
        val out = sorted(listOf("龘", "阿", "白"), k, SortMode.PINYIN)
        assertEquals(listOf("阿", "白", "龘"), out)
    }

    @Test
    fun `stroke mode sorts ascending and descending`() {
        // 断言⑤：笔画升序按笔画数小者在前；降序经 reversed() 大者在前。
        val k = keys(st = mapOf("马" to 3, "白" to 5, "行" to 6))
        val asc = sorted(listOf("行", "马", "白"), k, SortMode.STROKE)
        assertEquals(listOf("马", "白", "行"), asc)
        val desc = sorted(listOf("行", "马", "白"), k, SortMode.STROKE)
            .reversed()
        assertEquals(listOf("行", "白", "马"), desc)
    }

    @Test
    fun `radical mode sorts by radical number ascending`() {
        // 断言⑥：部首按部首序号升序；白 106 → 行 144 → 阿 170。
        val k = keys(rd = mapOf("阿" to 170, "白" to 106, "行" to 144))
        val out = sorted(listOf("阿", "行", "白"), k, SortMode.RADICAL)
        assertEquals(listOf("白", "行", "阿"), out)
    }

    @Test
    fun `groups keep letter buckets ordered with hash bucket last`() {
        // 断言⑦：音序分桶 A / B / C 有序，缺键的龘并入 `#` 且 `#` 恒在最后。
        val k = keys(py = mapOf("阿" to "a1", "白" to "bai2", "陈" to "chen2"))
        val groups = SortGroups(k).group(listOf("白", "龘", "陈", "阿"), SortMode.PINYIN)
        assertEquals(listOf("A", "B", "C", "#"), groups.map { it.name })
        assertEquals(listOf("龘"), groups.last().items)
    }

    @Test
    fun `null entry sorts last and explain marks degradation`() {
        // 断言⑧：null 条目排最后；缺键条目 explain 标 degraded 并在说明里写出降级，完整条目不标。
        val k = keys(py = mapOf("阿" to "a1", "白" to "bai2"))
        val out = sorted(listOf(null, "白", "阿"), k, SortMode.PINYIN)
        assertEquals(listOf("阿", "白", null), out)

        val explain = SortExplain(k)
        val missing = explain.explain("龘", SortMode.PINYIN)
        assertTrue("缺拼音应标降级", missing.degraded)
        assertTrue("说明应写出降级落尾", missing.message.contains("降级"))
        val present = explain.explain("阿", SortMode.PINYIN)
        assertFalse("有拼音不应标降级", present.degraded)
        val nullExplain = explain.explain(null, SortMode.PINYIN)
        assertTrue("null 条目应标降级", nullExplain.degraded)
    }
}
