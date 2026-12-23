package io.legado.app.core.people.dossier

import io.legado.app.core.people.dossier.disambig.DisambigCandidate
import io.legado.app.core.people.dossier.disambig.DisambigProcessor
import io.legado.app.core.people.dossier.disambig.DisambigScored
import io.legado.app.core.people.dossier.disambig.DisambigScorer
import io.legado.app.core.people.dossier.disambig.DisambigVerdict
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [DisambigProcessor] 同名消歧打分排序与裁决纯函数单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖：空候选／非法标识出口；朝代一致＋事迹重合＋双源可定一人；朝代冲突扣分易位；
 * 孤证降档存疑并留依据；低分低于决胜线；平手存疑；总分降序；事迹封顶；来源去重计数；
 * 依据明细回源；朝代提示缺失不启用；无重合事迹不产 deed 行；同输入两次一致。
 */
class DisambigTest {

    /** 夹具快捷构造候选；未给线索一律空表／单来源。 */
    private fun cand(
        id: String,
        name: String = "李白",
        dynasty: String = "唐",
        deeds: List<String> = emptyList(),
        sources: List<String> = listOf("s1"),
    ) = DisambigCandidate(id, name, dynasty, deeds, sources, null, null)

    /** 从 Resolved／Doubtful 取排序表；其余结论直接断类型。 */
    private fun rankedOf(verdict: DisambigVerdict): List<DisambigScored> = when (verdict) {
        is DisambigVerdict.Resolved -> verdict.ranked
        is DisambigVerdict.Doubtful -> verdict.ranked
        else -> throw AssertionError("期望可排序结论，实际：${verdict::class.simpleName}")
    }

    @Test
    fun `空候选清单落 NoCandidate`() {
        val verdict = DisambigProcessor.resolve(emptyList(), "唐", listOf())
        assertTrue(verdict is DisambigVerdict.NoCandidate)
        assertTrue((verdict as DisambigVerdict.NoCandidate).reason.isNotBlank())
    }

    @Test
    fun `空白候选标识落 Unacceptable`() {
        val verdict = DisambigProcessor.resolve(listOf(cand("")), "唐", listOf())
        assertTrue(verdict is DisambigVerdict.Unacceptable)
        assertTrue((verdict as DisambigVerdict.Unacceptable).reason.contains("标识"))
    }

    @Test
    fun `朝代一致加事迹重合加双源可定一人`() {
        val verdict = DisambigProcessor.resolve(
            listOf(cand("c-1", deeds = listOf("咏月"), sources = listOf("s1", "s2"))),
            hintDynasty = "唐", hintDeeds = listOf("咏月"),
        )
        assertTrue(verdict is DisambigVerdict.Resolved)
        val resolved = verdict as DisambigVerdict.Resolved
        assertEquals("c-1", resolved.best.candidateId)
        assertTrue(resolved.best.totalScore >= 35)
        assertEquals(2, resolved.best.sourceCount)
    }

    @Test
    fun `朝代冲突扣分使一致朝代候选胜出`() {
        val verdict = DisambigProcessor.resolve(
            listOf(
                cand("a-tang", dynasty = "唐", deeds = listOf("从军"), sources = listOf("s1", "s2")),
                cand("b-song", dynasty = "宋", deeds = listOf("从军"), sources = listOf("s1", "s2")),
            ),
            hintDynasty = "宋", hintDeeds = listOf("从军"),
        )
        val ranked = rankedOf(verdict)
        assertEquals("b-song", ranked.first().candidateId)
        assertTrue(ranked.first().totalScore > ranked.last().totalScore)
    }

    @Test
    fun `孤证单来源降档存疑并留依据`() {
        val verdict = DisambigProcessor.resolve(
            listOf(cand("c-1", deeds = listOf("咏月"), sources = listOf("s1"))),
            hintDynasty = "唐", hintDeeds = listOf("咏月"),
        )
        assertTrue(verdict is DisambigVerdict.Doubtful)
        val doubtful = verdict as DisambigVerdict.Doubtful
        assertTrue(doubtful.reason.contains("孤证"))
        assertTrue(doubtful.ranked.isNotEmpty())
        assertTrue(doubtful.evidence.any { it.contains("c-1") })
    }

    @Test
    fun `总分低于决胜线落存疑`() {
        val verdict = DisambigProcessor.resolve(
            listOf(cand("c-1", dynasty = "唐", sources = listOf("s1"))),
            hintDynasty = "宋", hintDeeds = listOf(),
        )
        assertTrue(verdict is DisambigVerdict.Doubtful)
        assertTrue((verdict as DisambigVerdict.Doubtful).reason.contains("决胜线"))
    }

    @Test
    fun `前两名平手落存疑不硬挑`() {
        val verdict = DisambigProcessor.resolve(
            listOf(
                cand("c-a", deeds = listOf("咏月"), sources = listOf("s1", "s2")),
                cand("c-b", deeds = listOf("咏月"), sources = listOf("s1", "s2")),
            ),
            hintDynasty = "唐", hintDeeds = listOf("咏月"),
        )
        assertTrue(verdict is DisambigVerdict.Doubtful)
        assertTrue((verdict as DisambigVerdict.Doubtful).reason.contains("平手"))
    }

    @Test
    fun `排序按总分降序强候选居首`() {
        val verdict = DisambigProcessor.resolve(
            listOf(
                cand("weak", deeds = listOf(), sources = listOf("s1")),
                cand("strong", deeds = listOf("咏月", "边塞"), sources = listOf("s1", "s2")),
            ),
            hintDynasty = "唐", hintDeeds = listOf("咏月", "边塞"),
        )
        val ranked = rankedOf(verdict)
        assertEquals("strong", ranked.first().candidateId)
        assertTrue(ranked.first().totalScore >= ranked.last().totalScore)
    }

    @Test
    fun `重合事迹条数封顶且分项按封顶计`() {
        val manyDeeds = listOf("a", "b", "c", "d", "e")
        val scored = DisambigScorer.score(
            cand("c-1", deeds = manyDeeds, sources = listOf("s1", "s2")), "唐", manyDeeds,
        )
        assertEquals(3, scored.matchedDeeds.size)
        assertTrue(scored.lines.any { it.key == "deed" && it.score == 15 * 3 })
    }

    @Test
    fun `独立来源去重计数`() {
        val scored = DisambigScorer.score(
            cand("c-1", sources = listOf("s1", "s1", "s2")), "唐", listOf(),
        )
        assertEquals(2, scored.sourceCount)
    }

    @Test
    fun `存疑依据明细含候选标识与分项键`() {
        val verdict = DisambigProcessor.resolve(
            listOf(cand("c-9", dynasty = "唐", sources = listOf("s1"))),
            hintDynasty = "宋", hintDeeds = listOf(),
        )
        assertTrue(verdict is DisambigVerdict.Doubtful)
        val doubtful = verdict as DisambigVerdict.Doubtful
        assertTrue(doubtful.evidence.any { it.contains("c-9") && it.contains("dynasty-conflict") })
    }

    @Test
    fun `朝代提示缺失不启用朝代判据`() {
        val scored = DisambigScorer.score(cand("c-1", sources = listOf("s1", "s2")), "", listOf())
        assertFalse(scored.lines.any { it.key == "dynasty" || it.key == "dynasty-conflict" })
    }

    @Test
    fun `事迹无重合不产 deed 分项`() {
        val scored = DisambigScorer.score(
            cand("c-1", deeds = listOf("怀古"), sources = listOf("s1", "s2")),
            "唐", listOf("咏月"),
        )
        assertFalse(scored.lines.any { it.key == "deed" })
        assertTrue(scored.matchedDeeds.isEmpty())
    }

    @Test
    fun `同输入两次裁决结论逐字段一致`() {
        val candidates = listOf(
            cand("c-a", deeds = listOf("咏月"), sources = listOf("s1", "s2")),
            cand("c-b", deeds = listOf("边塞"), sources = listOf("s1")),
        )
        val first = rankedOf(DisambigProcessor.resolve(candidates, "唐", listOf("咏月")))
        val second = rankedOf(DisambigProcessor.resolve(candidates, "唐", listOf("咏月")))
        assertEquals(first.map { it.candidateId }, second.map { it.candidateId })
        assertEquals(first.map { it.totalScore }, second.map { it.totalScore })
    }
}
