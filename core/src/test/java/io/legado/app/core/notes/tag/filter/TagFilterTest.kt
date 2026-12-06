package io.legado.app.core.notes.tag.filter

import io.legado.app.core.notes.tag.model.TagSet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 筛选层单测：三态求值（真 / 假 / 缺标记）、缺标记单列、与或非组合、
 * 批量折叠分账、深度护栏拒算、空表达式全通过。纯 JVM 夹具，只用 org.junit。
 */
class TagFilterTest {

    private fun tags(vararg raw: String): TagSet = TagSet.of(raw.toList())

    /** ① 标签命中：笔记上收录该标签，判真，无缺标记。 */
    @Test
    fun `tag match evaluates true when present`() {
        val result = FilterEval.eval(FilterExpr.TagMatch("楚辞"), tags("楚辞", "诗经"))
        assertEquals(TriState.TRUE, result.state)
        assertTrue(result.missing.isEmpty())
    }

    /** ② 标签缺失：判缺标记（不当假），缺的标签单列进 missing。 */
    @Test
    fun `tag missing evaluates unknown with missing listed`() {
        val result = FilterEval.eval(FilterExpr.TagMatch("尚书"), tags("楚辞"))
        assertEquals(TriState.UNKNOWN, result.state)
        assertEquals(listOf("尚书"), result.missing)
    }

    /** ③ 与：全真才真。 */
    @Test
    fun `and is true when all children true`() {
        val expr = FilterExpr.And(listOf(FilterExpr.TagMatch("楚辞"), FilterExpr.TagMatch("诗经")))
        assertEquals(TriState.TRUE, FilterEval.eval(expr, tags("楚辞", "诗经")).state)
    }

    /** ④ 与：任一子假即假；缺标记不把与拖成真。 */
    @Test
    fun `and is false when any child false`() {
        val expr = FilterExpr.And(listOf(FilterExpr.TagMatch("楚辞"), FilterExpr.TagMatch("尚书")))
        // 尚书缺失为缺标记；再造一个假态：非已收录标签
        val negated = FilterExpr.Not(FilterExpr.TagMatch("楚辞"))
        val withFalse = FilterExpr.And(listOf(FilterExpr.TagMatch("楚辞"), negated))
        assertEquals(TriState.FALSE, FilterEval.eval(withFalse, tags("楚辞")).state)
        assertEquals(TriState.UNKNOWN, FilterEval.eval(expr, tags("楚辞")).state)
    }

    /** ⑤ 与：有缺标记且无假态时判缺，缺标签汇总进 missing。 */
    @Test
    fun `and unknown collects missing tags`() {
        val expr = FilterExpr.And(listOf(FilterExpr.TagMatch("楚辞"), FilterExpr.TagMatch("尚书")))
        val result = FilterEval.eval(expr, tags("楚辞"))
        assertEquals(TriState.UNKNOWN, result.state)
        assertEquals(listOf("尚书"), result.missing)
    }

    /** ⑥ 或：任一子真即真。 */
    @Test
    fun `or is true when any child true`() {
        val expr = FilterExpr.Or(listOf(FilterExpr.TagMatch("尚书"), FilterExpr.TagMatch("楚辞")))
        assertEquals(TriState.TRUE, FilterEval.eval(expr, tags("楚辞")).state)
    }

    /** ⑦ 或：全假才假；子都缺时判缺而非假。 */
    @Test
    fun `or is false only when all false`() {
        val absent = FilterExpr.Not(FilterExpr.TagMatch("楚辞"))
        val expr = FilterExpr.Or(listOf(absent, FilterExpr.TagMatch("尚书")))
        //  absent 对收了楚辞的笔记为假；尚书缺失为缺 → 或应为缺，不是假
        assertEquals(TriState.UNKNOWN, FilterEval.eval(expr, tags("楚辞")).state)

        val allFalse = FilterExpr.Or(listOf(absent, FilterExpr.Not(FilterExpr.TagMatch("诗经"))))
        assertEquals(TriState.FALSE, FilterEval.eval(allFalse, tags("楚辞", "诗经")).state)
    }

    /** ⑧ 非：真翻假、假翻真，缺保持缺。 */
    @Test
    fun `not flips true and false keeps unknown`() {
        val present = FilterEval.eval(FilterExpr.Not(FilterExpr.TagMatch("楚辞")), tags("楚辞"))
        assertEquals(TriState.FALSE, present.state)
        val absent = FilterEval.eval(FilterExpr.Not(FilterExpr.TagMatch("尚书")), tags("楚辞"))
        assertEquals(TriState.UNKNOWN, absent.state)
    }

    /** ⑨ 折叠：真进命中，缺进缺标记账，假两边都不进。 */
    @Test
    fun `fold splits hits and missing`() {
        val records = listOf(
            "0:0:2:甲" to tags("楚辞"),
            "0:3:5:乙" to tags(),
            "1:0:4:丙" to tags("诗经"),
        )
        val expr = FilterExpr.Or(listOf(FilterExpr.TagMatch("楚辞"), FilterExpr.TagMatch("诗经")))
        val fold = FilterFold.fold(records, expr)
        assertEquals(listOf("0:0:2:甲", "1:0:4:丙"), fold.hits)
        assertEquals(listOf("0:3:5:乙"), fold.missing)
    }

    /** ⑩ 折叠空输入：两账皆空，不抛空指针。 */
    @Test
    fun `fold empty input yields empty result`() {
        val fold = FilterFold.fold(emptyList(), FilterExpr.PassAll)
        assertTrue(fold.isEmpty)
    }

    /** ⑪ 护栏：嵌套超深拒算并给原因；深度在限内放行。 */
    @Test
    fun `guard rejects over-depth expression with reason`() {
        val deep = FilterExpr.Not(FilterExpr.Not(FilterExpr.Not(FilterExpr.TagMatch("a"))))
        val rejected = FilterGuard.check(deep, maxDepth = 2)
        assertFalse(rejected.accepted)
        assertTrue(rejected.rejected)
        assertTrue(rejected.reason != null)

        val shallow = FilterGuard.check(FilterExpr.TagMatch("a"), maxDepth = 2)
        assertTrue(shallow.accepted)
        assertNull(shallow.reason)
    }

    /** ⑫ 空表达式（空与 / 空或 / 全通过）视为全通过，不拒算。 */
    @Test
    fun `empty expression passes all`() {
        assertTrue(FilterGuard.isEmpty(FilterExpr.And(emptyList())))
        assertTrue(FilterGuard.isEmpty(FilterExpr.Or(emptyList())))
        assertTrue(FilterGuard.isEmpty(FilterExpr.PassAll))
        assertEquals(TriState.TRUE, FilterEval.eval(FilterExpr.PassAll, tags()).state)
    }

    /** ⑬ 空白标签叶节点也算空表达式。 */
    @Test
    fun `blank tag leaf counts as empty`() {
        assertTrue(FilterGuard.isEmpty(FilterExpr.TagMatch("   ")))
        assertFalse(FilterGuard.isEmpty(FilterExpr.TagMatch("楚辞")))
    }
}
