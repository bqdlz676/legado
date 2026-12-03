package io.legado.app.core.person.disambiguate

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [Disambiguator] 打分排序与 [AmbiguityPolicy] 选档单测（纯 JVM，只用 org.junit，
 * 不引 Android／ui 类型）。
 *
 * 覆盖：单候选直取、朝代命中压过同分同名、生卒覆盖纪元年加分、同书共现加分、别名直配
 * 加分、两候选同分走 Ambiguous 不硬选、低分 GiveUp 且说明缺什么、明细分项之和等于总分；
 * 另附平手过线交 AskUser、头名占优带提示取头名、空候选清单边界。
 */
class DisambiguateTest {

    /** 夹具快捷构造候选；未给的线索一律 null。 */
    private fun cand(
        id: String? = null,
        name: String? = null,
        zi: String? = null,
        dynasty: String? = null,
        birth: Int? = null,
        death: Int? = null,
        roles: List<String>? = null,
        aliases: List<String>? = null,
    ) = PersonCandidate(id, name, zi, dynasty, birth, death, roles, aliases)

    /** 夹具快捷构造上下文；未给的线索一律 null。 */
    private fun ctx(
        surface: String? = null,
        dynastyHint: String? = null,
        eraYear: Int? = null,
        cooccurIds: List<String>? = null,
        bookHint: String? = null,
        roleHint: List<String>? = null,
    ) = QueryContext(surface, dynastyHint, eraYear, cooccurIds, bookHint, roleHint)

    @Test
    fun `单候选直取唯一归属`() {
        // 红点：单候选仍走 Ambiguous，或归属 id 错位，断言会红。
        val only = cand(id = "p1", name = "张衡", dynasty = "东汉", birth = 78, death = 139)
        val result = Disambiguator.resolve(ctx(surface = "张衡", dynastyHint = "东汉", eraYear = 120), listOf(only))

        assertTrue(result is Disambiguator.Result.Resolved)
        val resolved = result as Disambiguator.Result.Resolved
        assertEquals("p1", resolved.top.candidate.id)
        assertTrue(resolved.top.score >= Disambiguator.Contract.RESOLVE_MIN_SCORE)
    }

    @Test
    fun `朝代命中压过同分同名候选`() {
        // 红点：两名同字面，未按朝代提示区分，或反向候选反超，断言会红。
        val east = cand(id = "p1", name = "张衡", dynasty = "东汉")
        val tang = cand(id = "p2", name = "张衡", dynasty = "唐")
        val context = ctx(surface = "张衡", dynastyHint = "东汉")

        val ranked = Disambiguator.rank(context, listOf(east, tang))
        assertEquals("p1", ranked.first().candidate.id)

        val result = Disambiguator.resolve(context, listOf(east, tang))
        assertTrue(result is Disambiguator.Result.Resolved)
    }

    @Test
    fun `纪元年落在生卒区间内加分落在区间外减分`() {
        // 红点：区间覆盖不加价，或出界不减分，断言会红。
        val inside = cand(id = "p1", name = "张衡", birth = 78, death = 139)
        val rankedIn = Disambiguator.rank(ctx(surface = "张衡", eraYear = 120), listOf(inside))
        val span = rankedIn.first().breakdown.items.first { it.key == "era-span" }
        assertTrue(span.delta > 0)

        val outside = cand(id = "p2", name = "张衡", birth = 1000, death = 1080)
        val rankedOut = Disambiguator.rank(ctx(surface = "张衡", eraYear = 120), listOf(outside))
        val conflict = rankedOut.first().breakdown.items.first { it.key == "era-conflict" }
        assertTrue(conflict.delta < 0)
    }

    @Test
    fun `同段共现人物 id 重合加分`() {
        // 红点：共现 id 重合不计分，断言会红。
        val person = cand(id = "p1", name = "李白")
        val ranked = Disambiguator.rank(ctx(surface = "李白", cooccurIds = listOf("p1", "p9")), listOf(person))
        val item = ranked.first().breakdown.items.first { it.key == "cooccur" }
        assertTrue(item.delta > 0)
    }

    @Test
    fun `字面直配别名或字加分`() {
        // 红点：字／别名直配未走 alias 判据，断言会红。
        val byZi = cand(id = "p1", name = "王安石", zi = "介甫")
        val rankedZi = Disambiguator.rank(ctx(surface = "介甫"), listOf(byZi))
        assertTrue(rankedZi.first().breakdown.items.any { it.key == "alias" && it.delta > 0 })

        val byAlias = cand(id = "p2", name = "李白", aliases = listOf("太白"))
        val rankedAlias = Disambiguator.rank(ctx(surface = "太白"), listOf(byAlias))
        assertTrue(rankedAlias.first().breakdown.items.any { it.key == "alias" && it.delta > 0 })
    }

    @Test
    fun `两候选同分判 Ambiguous 不硬选`() {
        // 红点：同分仍硬归头名，或 Ambiguous 留档不足两条，断言会红。
        val a = cand(id = "p1", name = "张衡")
        val b = cand(id = "p2", name = "张衡")
        val result = Disambiguator.resolve(ctx(surface = "张衡"), listOf(a, b))

        assertTrue(result is Disambiguator.Result.Ambiguous)
        val ambiguous = result as Disambiguator.Result.Ambiguous
        assertEquals(2, ambiguous.top.size)
    }

    @Test
    fun `最高分低于决胜线走 GiveUp 并列出缺的线索`() {
        // 红点：弱线索仍自动归并，或 GiveUp 不说明缺什么，断言会红。
        val a = cand(id = "p1", name = "张衡")
        val b = cand(id = "p2", name = "张衡")
        val ranked = Disambiguator.rank(ctx(surface = "张衡"), listOf(a, b))

        val decision = AmbiguityPolicyResolver.decide(ranked, ctx(surface = "张衡"))
        assertEquals(AmbiguityPolicy.GIVE_UP, decision.policy)
        assertTrue(decision.missingHints.any { it.contains("朝代") })
        assertTrue(decision.missingHints.isNotEmpty())
    }

    @Test
    fun `明细分项之和等于总分`() {
        // 红点：总分不等于分项代数和，或一行序列化丢项，断言会红。
        val items = listOf(
            ScoreItem("dynasty", 30, "朝代一致"),
            ScoreItem("era-conflict", -15, "纪年出界"),
            ScoreItem("alias", 25, "别名直配"),
        )
        val breakdown = ScoreBreakdown(items)

        assertEquals(30 - 15 + 25, breakdown.total)
        assertEquals(breakdown.items.sumOf { it.delta }, breakdown.total)
        assertTrue(breakdown.toLine().contains("dynasty=+30"))
        assertTrue(breakdown.toLine().contains("era-conflict=-15"))
    }

    @Test
    fun `平手但过决胜线交 AskUser`() {
        // 红点：平手过线被当成可定一人，断言会红。
        val a = cand(id = "p1", dynasty = "宋")
        val b = cand(id = "p2", dynasty = "宋")
        val ranked = Disambiguator.rank(ctx(dynastyHint = "宋"), listOf(a, b))

        val decision = AmbiguityPolicyResolver.decide(ranked, ctx(dynastyHint = "宋"))
        assertEquals(AmbiguityPolicy.ASK_USER, decision.policy)
    }

    @Test
    fun `头名明确占优带提示取头名`() {
        // 红点：占优头名被压成 AskUser，断言会红。
        val east = cand(id = "p1", name = "张衡", dynasty = "东汉")
        val tang = cand(id = "p2", name = "张衡", dynasty = "唐")
        val context = ctx(surface = "张衡", dynastyHint = "东汉")
        val ranked = Disambiguator.rank(context, listOf(east, tang))

        val decision = AmbiguityPolicyResolver.decide(ranked, context)
        assertEquals(AmbiguityPolicy.PICK_TOP_WITH_HINT, decision.policy)
    }

    @Test
    fun `空候选清单落 NoCandidate 且策略记 GiveUp`() {
        // 红点：空清单抛异常或返 null，断言会红。
        val result = Disambiguator.resolve(ctx(surface = "张衡"), emptyList())
        assertTrue(result is Disambiguator.Result.NoCandidate)

        val decision = AmbiguityPolicyResolver.decide(emptyList(), ctx(surface = "张衡"))
        assertEquals(AmbiguityPolicy.GIVE_UP, decision.policy)
        assertTrue(decision.missingHints.any { it.contains("人物条目") })
    }
}
