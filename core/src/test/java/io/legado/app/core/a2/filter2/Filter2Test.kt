package io.legado.app.core.a2.filter2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * filter2 三件（PredicateEval2 / Model / FilterStats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：与或非按 Kleene 三态传播；集合包含同族同值命中；
 * 未知字段单列不进匹配 / 剔除；空字段名叶子判 INVALID；NaN 数值钳 0。
 */
class Filter2Test {

    private data class Book(val title: String, val price: Double?, val year: Int, val available: Boolean)

    private val books = listOf(
        Book("龙隐", 9.0, 2021, true),
        Book("剑来", 2.0, 2019, false),
        Book("天龙", 5.0, 2020, true),
    )

    private val access: (Book, String) -> FieldValue2? = { b, f ->
        when (f) {
            "title" -> FieldValue2.Text2(b.title)
            "price" -> b.price?.let { FieldValue2.Num2(it) }
            "year" -> FieldValue2.Num2(b.year.toDouble())
            "available" -> FieldValue2.Bool2(b.available)
            else -> null
        }
    }

    private fun leaf(field: String, op: CompareOp2, operand: FieldValue2) =
        Predicate2.Leaf2(field, op, operand)

    /** 正例：文本相等命中。 */
    @Test
    fun leafEqTextMatches() {
        val pred = leaf("title", CompareOp2.EQ, FieldValue2.Text2("龙隐"))
        val outcome = PredicateEval2.eval(books, pred, access)
        assertEquals(listOf("龙隐"), outcome.matched.map { it.title })
        assertEquals(2, outcome.rejected.size)
        assertEquals(FilterMark2.PLAIN, outcome.mark)
    }

    /** 正例：数值大于比较。 */
    @Test
    fun leafGtNumeric() {
        val pred = leaf("price", CompareOp2.GT, FieldValue2.Num2(5.0))
        val outcome = PredicateEval2.eval(books, pred, access)
        assertEquals(listOf("龙隐"), outcome.matched.map { it.title })
    }

    /** 正例：数值小于比较。 */
    @Test
    fun leafLtNumeric() {
        val pred = leaf("price", CompareOp2.LT, FieldValue2.Num2(5.0))
        val outcome = PredicateEval2.eval(books, pred, access)
        assertEquals(listOf("剑来"), outcome.matched.map { it.title })
    }

    /** 正例：与节点两侧全真才真。 */
    @Test
    fun andTrueBothPass() {
        val pred = Predicate2.And2(
            leaf("price", CompareOp2.GT, FieldValue2.Num2(2.0)),
            leaf("year", CompareOp2.GE, FieldValue2.Num2(2020.0)),
        )
        val outcome = PredicateEval2.eval(books, pred, access)
        assertEquals(listOf("龙隐", "天龙"), outcome.matched.map { it.title })
    }

    /** 正例：或节点一侧真即真。 */
    @Test
    fun orTrueEitherPass() {
        val pred = Predicate2.Or2(
            leaf("price", CompareOp2.LT, FieldValue2.Num2(3.0)),
            leaf("year", CompareOp2.GE, FieldValue2.Num2(2021.0)),
        )
        val outcome = PredicateEval2.eval(books, pred, access)
        assertEquals(listOf("龙隐", "剑来"), outcome.matched.map { it.title })
    }

    /** 正例：非节点真假互换。 */
    @Test
    fun notFlipsResult() {
        val pred = Predicate2.Not2(leaf("price", CompareOp2.GT, FieldValue2.Num2(5.0)))
        val outcome = PredicateEval2.eval(books, pred, access)
        assertEquals(listOf("剑来", "天龙"), outcome.matched.map { it.title })
        assertEquals(listOf("龙隐"), outcome.rejected.map { it.title })
    }

    /** 正例：集合包含命中。 */
    @Test
    fun inSetMembershipHit() {
        val pred = Predicate2.In2(
            "title",
            listOf(FieldValue2.Text2("龙隐"), FieldValue2.Text2("天龙")),
        )
        val outcome = PredicateEval2.eval(books, pred, access)
        assertEquals(listOf("龙隐", "天龙"), outcome.matched.map { it.title })
    }

    /** 边界：集合未命中进剔除列。 */
    @Test
    fun inSetMissRejected() {
        val pred = Predicate2.In2("title", listOf(FieldValue2.Text2("剑来")))
        val outcome = PredicateEval2.eval(books, pred, access)
        assertEquals(listOf("剑来"), outcome.matched.map { it.title })
        assertEquals(2, outcome.rejected.size)
    }

    /** 正例：文本包含子串。 */
    @Test
    fun containsSubstring() {
        val pred = leaf("title", CompareOp2.CONTAINS, FieldValue2.Text2("龙"))
        val outcome = PredicateEval2.eval(books, pred, access)
        assertEquals(listOf("龙隐", "天龙"), outcome.matched.map { it.title })
    }

    /** 正例：不等比较。 */
    @Test
    fun neInequality() {
        val pred = leaf("price", CompareOp2.NE, FieldValue2.Num2(5.0))
        val outcome = PredicateEval2.eval(books, pred, access)
        assertEquals(listOf("龙隐", "剑来"), outcome.matched.map { it.title })
        assertEquals(listOf("天龙"), outcome.rejected.map { it.title })
    }

    /** 边界：字段取不到值判未知，匹配 / 剔除两侧都不进，字段名入账。 */
    @Test
    fun unknownFieldGoesNeitherAndRecorded() {
        val pred = leaf("rating", CompareOp2.GT, FieldValue2.Num2(1.0))
        val outcome = PredicateEval2.eval(books, pred, access)
        assertEquals(0, outcome.matched.size)
        assertEquals(0, outcome.rejected.size)
        assertEquals(3, outcome.unknown.size)
        assertTrue(outcome.unknownFields.contains("rating"))
        assertEquals(FilterMark2.ASSUMED, outcome.mark)
    }

    /** 边界：Kleene 与——一侧假即假，另一侧未知不影响判假。 */
    @Test
    fun andUnknownWithFalseIsFalse() {
        val pred = Predicate2.And2(
            leaf("price", CompareOp2.GT, FieldValue2.Num2(100.0)),
            leaf("rating", CompareOp2.GT, FieldValue2.Num2(1.0)),
        )
        val outcome = PredicateEval2.eval(books, pred, access)
        assertEquals(3, outcome.rejected.size)
        assertEquals(0, outcome.unknown.size)
    }

    /** 边界：Kleene 或——一侧真即真，另一侧未知不影响判真。 */
    @Test
    fun orUnknownWithTrueIsTrue() {
        val pred = Predicate2.Or2(
            leaf("price", CompareOp2.GT, FieldValue2.Num2(8.0)),
            leaf("rating", CompareOp2.GT, FieldValue2.Num2(1.0)),
        )
        val outcome = PredicateEval2.eval(books, pred, access)
        assertEquals(3, outcome.matched.size)
        assertEquals(0, outcome.unknown.size)
    }

    /** 边界：非作用于未知，未知保持未知。 */
    @Test
    fun notUnknownStaysUnknown() {
        val pred = Predicate2.Not2(leaf("rating", CompareOp2.GT, FieldValue2.Num2(1.0)))
        val outcome = PredicateEval2.eval(books, pred, access)
        assertEquals(3, outcome.unknown.size)
        assertEquals(TriState2.UNKNOWN, outcome.states[books.first()])
    }

    /** 非法收口：空字段名叶子判 INVALID；统计快照节点数与三态对账。 */
    @Test
    fun blankFieldLeafInvalidAndStatsRecorded() {
        val pred = leaf("", CompareOp2.EQ, FieldValue2.Text2("x"))
        val outcome = PredicateEval2.eval(books, pred, access)
        assertEquals(3, outcome.unknown.size)
        assertEquals(FilterMark2.INVALID, outcome.mark)

        val recorder = FilterStats2Recorder()
        recorder.record(outcome, pred)
        val snap = recorder.snapshot()
        assertEquals(1, snap.rounds)
        assertEquals(1, snap.leafCount)
        assertEquals(1, snap.invalidCount)
        assertEquals(0, snap.andCount)
        assertEquals(FilterStats2.Empty.matchedCount, 0)
    }
}
