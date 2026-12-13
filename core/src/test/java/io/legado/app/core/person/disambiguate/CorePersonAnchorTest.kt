package io.legado.app.core.person.disambiguate

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 人物同名锚点补测（纯 JVM，只用 org.junit，不引 Android / Compose / Room）。
 *
 * 回源实现：[Disambiguator] 六判据打分排序——
 *  - 锚点优先：字 / 别名直配（alias 判据，[Disambiguator.Contract.W_ALIAS]）区分度高于裸同名；
 *  - 当年君主兜底：无锚点时按正文纪元年落在候选生卒区间（era-span 判据，
 *    [Disambiguator.Contract.W_ERA_SPAN]）兜底排他；区间外反向压制。
 *  - 查不到：空候选清单落 [Disambiguator.Result.NoCandidate]，策略层记 GiveUp，返空不崩。
 *
 * 每条用例标注「改坏哪条生产规则会让它红」；期望值按真实打分明细回读，不凭想象写绿。
 */
class CorePersonAnchorTest {

    /** 夹具快捷构造候选；未给线索一律 null。 */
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

    /** 夹具快捷构造上下文；未给线索一律 null。 */
    private fun ctx(
        surface: String? = null,
        dynastyHint: String? = null,
        eraYear: Int? = null,
        cooccurIds: List<String>? = null,
        bookHint: String? = null,
        roleHint: List<String>? = null,
    ) = QueryContext(surface, dynastyHint, eraYear, cooccurIds, bookHint, roleHint)

    @Test
    fun `anchor courtesy name outranks plain same-name candidate`() {
        // 红点：字 / 别名直配未走 alias 判据，或裸同名反超锚点，排名首条断言会红。
        val anchor = cand(id = "p1", name = "桓公", zi = "小白", dynasty = "春秋", birth = -716, death = -643)
        val plain = cand(id = "p2", name = "桓公", dynasty = "齐")
        val context = ctx(surface = "小白")

        val ranked = Disambiguator.rank(context, listOf(anchor, plain))
        assertEquals("p1", ranked.first().candidate.id)

        val anchorItems = ranked.first().breakdown.items
        assertTrue(anchorItems.any { it.key == "alias" && it.delta > 0 })
        // 裸同名候选无字 / 别名直配，无 alias 分项。
        val plainScored = ranked.first { it.candidate.id == "p2" }
        assertTrue(plainScored.breakdown.items.none { it.key == "alias" })
    }

    @Test
    fun `fallback to candidate whose life span covers era year when no anchor`() {
        // 红点：生卒覆盖纪元年不加价、或区间外不减分，兜底排名 / 明细分项断言会红。
        val inside = cand(id = "p1", name = "楚子", birth = -790, death = -760)
        val outside = cand(id = "p2", name = "楚子", birth = -600, death = -550)
        val context = ctx(surface = "楚子", eraYear = -770)

        val ranked = Disambiguator.rank(context, listOf(inside, outside))
        assertEquals("p1", ranked.first().candidate.id)

        val insideItems = ranked.first().breakdown.items
        val span = insideItems.first { it.key == "era-span" }
        assertTrue(span.delta > 0)

        val outsideScored = ranked.first { it.candidate.id == "p2" }
        val conflict = outsideScored.breakdown.items.first { it.key == "era-conflict" }
        assertTrue(conflict.delta < 0)
    }

    @Test
    fun `unresolved name returns empty candidate result without crash`() {
        // 红点：空清单抛异常 / 返 null，或策略层未记 GiveUp，类型断言会红。
        val context = ctx(surface = "楚子")
        val result = Disambiguator.resolve(context, emptyList())
        assertTrue(result is Disambiguator.Result.NoCandidate)

        val decision = AmbiguityPolicyResolver.decide(emptyList(), context)
        assertEquals(AmbiguityPolicy.GIVE_UP, decision.policy)
        assertTrue(decision.missingHints.isNotEmpty())
        assertTrue(decision.missingHints.any { it.contains("人物条目") })
    }
}
