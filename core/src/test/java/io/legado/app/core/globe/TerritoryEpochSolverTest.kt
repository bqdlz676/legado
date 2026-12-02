package io.legado.app.core.globe

import io.legado.app.core.layers.ArbiterLod
import io.legado.app.core.layers.DegradationStep
import io.legado.app.core.layers.TerritoryFaction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [TerritoryEpochSolver] 疆域更迭演算单测（纯 JVM，只用 org.junit）。
 * 锁定切片-20:64 三档不透明度 0.12/0.10/0.08、切片-05:66 year ∈ [from,to] 过滤、
 * 切片-06:84 ≤12 同时渲染；覆盖单政权、并立、公元前跨公元边界、缺起始 / 缺结束 / 双缺 /
 * 倒置、首尾端点归属、全区间外最近兜底、更迭三方案（延续 / 换色 / 淡出淡入）、可见层集
 * 剔除、LOD 上限留痕、重复 id 拒入、确定性。无 `@Ignore`、无恒真断言、无空断言。
 */
class TerritoryEpochSolverTest {

    private fun query(
        year: Int,
        coeval: Boolean = false,
        primaryRegimeId: String? = null,
        visibleTiers: Set<RankTier>? = null,
        lod: ArbiterLod = ArbiterLod.LOD3,
        prior: PriorEpochSnapshot? = null,
        degradation: List<DegradationStep> = emptyList(),
    ) = EpochQuery(
        year = year,
        lod = lod,
        degradation = degradation,
        visibleTiers = visibleTiers,
        coeval = coeval,
        primaryRegimeId = primaryRegimeId,
        priorSnapshot = prior,
    )

    private fun block(
        id: String,
        start: Int? = null,
        end: Int? = null,
        regime: String = "r-$id",
        tier: RankTier = RankTier.KINGDOM,
        faction: TerritoryFaction? = null,
        name: String = id,
    ) = TerritoryBlock(
        id = id,
        name = name,
        regimeId = regime,
        tier = tier,
        startYear = start,
        endYear = end,
        faction = faction,
    )

    private fun face(decision: EpochDecision, id: String): ActiveFace =
        decision.faces.first { it.id == id }

    // ─────────────────────────── 单政权 ───────────────────────────

    @Test
    fun `single polity inside interval resolves normal face`() {
        val blocks = listOf(block("han", start = -206, end = 220, regime = "han", faction = TerritoryFaction.OWN))
        val decision = TerritoryEpochSolver.solve(query(year = 100), blocks)
        assertTrue("应落 Normal，实得 ${decision.verdict}", decision.verdict is EpochVerdict.Normal)
        assertEquals(1, decision.faces.size)
        val f = face(decision, "han")
        assertEquals("han", f.regimeId)
        assertFalse(f.epochUnknown)
        assertFalse(decision.degraded)
    }

    @Test
    fun `single own empire maps primary opacity and primary view`() {
        val blocks = listOf(
            block("qin", start = -221, end = -207, tier = RankTier.EMPIRE, faction = TerritoryFaction.OWN),
        )
        val decision = TerritoryEpochSolver.solve(query(year = -210), blocks)
        val f = decision.faces.single()
        assertEquals(OpacityTier.PRIMARY, f.opacityTier)
        assertEquals(TerritoryEpochSolver.OPACITY_PRIMARY, f.opacity, 1e-12)
        assertTrue(f.isPrimaryView)
        assertEquals(3, f.strokeLevel)
    }

    // ─────────────────────────── 并立政权 ───────────────────────────

    @Test
    fun `coeval primary keeps tier secondary empire steps down one notch`() {
        val blocks = listOf(
            block("qin", start = -403, end = -221, regime = "qin", tier = RankTier.EMPIRE, faction = TerritoryFaction.OWN),
            block("qi", start = -403, end = -221, regime = "qi", tier = RankTier.EMPIRE, faction = null),
        )
        val decision = TerritoryEpochSolver.solve(
            query(year = -350, coeval = true, primaryRegimeId = "qin"),
            blocks,
        )
        assertEquals(2, decision.faces.size)
        val primary = face(decision, "qin")
        val secondary = face(decision, "qi")
        assertTrue(primary.isPrimaryView)
        assertFalse(secondary.isPrimaryView)
        assertEquals(OpacityTier.PRIMARY, primary.opacityTier)
        assertEquals(OpacityTier.SECONDARY, secondary.opacityTier)
        assertEquals(TerritoryEpochSolver.OPACITY_SECONDARY, secondary.opacity, 1e-12)
    }

    @Test
    fun `coeval faces ordered primary first then rank weight then start year`() {
        val blocks = listOf(
            block("wei", start = -403, end = -221, regime = "wei", tier = RankTier.KINGDOM, faction = TerritoryFaction.ENEMY),
            block("zhao", start = -403, end = -221, regime = "zhao", tier = RankTier.KINGDOM, faction = TerritoryFaction.ENEMY),
            block("qin", start = -450, end = -221, regime = "qin", tier = RankTier.EMPIRE, faction = TerritoryFaction.OWN),
        )
        val decision = TerritoryEpochSolver.solve(query(year = -300, coeval = true), blocks)
        assertEquals(listOf("qin", "wei", "zhao"), decision.faces.map { it.id })
    }

    // ─────────────────────────── 公元前跨公元边界 ───────────────────────────

    @Test
    fun `bc negative year inside pre ad interval matches`() {
        val blocks = listOf(block("han", start = -206, end = 8, regime = "han"))
        val decision = TerritoryEpochSolver.solve(query(year = -100), blocks)
        assertEquals(1, decision.faces.size)
        assertEquals("han", decision.faces.single().id)
    }

    @Test
    fun `bc to ad boundary year eight still active year nine falls outside`() {
        val blocks = listOf(block("han", start = -206, end = 8, regime = "han"))
        val atEnd = TerritoryEpochSolver.solve(query(year = 8), blocks)
        assertTrue("端点 8 应命中，实得 ${atEnd.verdict}", atEnd.faces.any { it.id == "han" })
        val afterEnd = TerritoryEpochSolver.solve(query(year = 9), blocks)
        assertTrue("端点 9 应走兜底，实得 ${afterEnd.verdict}", afterEnd.verdict is EpochVerdict.FallbackNearest)
    }

    // ─────────────────────────── 缺起止年份 ───────────────────────────

    @Test
    fun `missing start year open ended still matches ancient year`() {
        val blocks = listOf(block("unknown-start", start = null, end = 220, regime = "x"))
        val decision = TerritoryEpochSolver.solve(query(year = -500), blocks)
        val f = decision.faces.single()
        assertFalse("单侧缺始不判年代未知", f.epochUnknown)
        assertEquals("unknown-start", f.id)
    }

    @Test
    fun `missing end year open ended still matches modern year`() {
        val blocks = listOf(block("unknown-end", start = 960, end = null, regime = "song"))
        val decision = TerritoryEpochSolver.solve(query(year = 1200), blocks)
        val f = decision.faces.single()
        assertFalse("单侧缺止不判年代未知", f.epochUnknown)
        assertEquals(OpacityTier.SECONDARY, f.opacityTier)
    }

    @Test
    fun `both missing years flagged epoch unknown and forced low tier`() {
        val blocks = listOf(block("lost", start = null, end = null, regime = "lost", tier = RankTier.EMPIRE))
        val decision = TerritoryEpochSolver.solve(query(year = 300), blocks)
        val f = decision.faces.single()
        assertTrue(f.epochUnknown)
        assertEquals(OpacityTier.TERTIARY, f.opacityTier)
        assertEquals(TerritoryEpochSolver.OPACITY_TERTIARY, f.opacity, 1e-12)
    }

    @Test
    fun `reversed interval treated epoch unknown not dropped silently`() {
        val blocks = listOf(block("reversed", start = 220, end = -206, regime = "rev"))
        val decision = TerritoryEpochSolver.solve(query(year = 100), blocks)
        assertEquals(1, decision.faces.size)
        val f = decision.faces.single()
        assertTrue(f.epochUnknown)
    }

    // ─────────────────────────── 端点归属 ───────────────────────────

    @Test
    fun `start endpoint inclusive belongs to interval`() {
        val blocks = listOf(block("song", start = 960, end = 1279, regime = "song"))
        val decision = TerritoryEpochSolver.solve(query(year = 960), blocks)
        assertTrue(decision.faces.any { it.id == "song" })
    }

    @Test
    fun `end endpoint inclusive belongs to interval`() {
        val blocks = listOf(block("song", start = 960, end = 1279, regime = "song"))
        val decision = TerritoryEpochSolver.solve(query(year = 1279), blocks)
        assertTrue(decision.faces.any { it.id == "song" })
    }

    // ─────────────────────────── 全区间外兜底 ───────────────────────────

    @Test
    fun `year outside every interval falls back to nearest interval`() {
        val blocks = listOf(
            block("tang", start = 618, end = 907, regime = "tang", tier = RankTier.EMPIRE),
            block("sui", start = 581, end = 618, regime = "sui", tier = RankTier.KINGDOM),
        )
        val decision = TerritoryEpochSolver.solve(query(year = 1000), blocks)
        assertTrue("应落 FallbackNearest，实得 ${decision.verdict}", decision.verdict is EpochVerdict.FallbackNearest)
        assertTrue(decision.degraded)
        assertEquals(907, decision.fallbackYear)
        assertEquals("tang", decision.faces.single().id)
    }

    @Test
    fun `nearest interval tie picks earlier start year`() {
        val blocks = listOf(
            block("later", start = 300, end = 400, regime = "later"),
            block("earlier", start = 100, end = 200, regime = "earlier"),
        )
        // 年份 250 距两端点各 50，并列取更早起始年 earlier。
        val decision = TerritoryEpochSolver.solve(query(year = 250), blocks)
        assertEquals("earlier", decision.faces.single().id)
    }

    @Test
    fun `empty block list yields empty faces verdict`() {
        val decision = TerritoryEpochSolver.solve(query(year = 100), emptyList())
        assertTrue(decision.verdict is EpochVerdict.EmptyFaces)
        assertTrue(decision.faces.isEmpty())
    }

    // ─────────────────────────── 更迭过渡三方案 ───────────────────────────

    @Test
    fun `same regime continued block produces continuous succession`() {
        val prior = PriorEpochSnapshot(listOf(PriorEpochRef("han", "han", TerritoryFaction.OWN, RankTier.EMPIRE)))
        val blocks = listOf(block("han", start = -206, end = 220, regime = "han", faction = TerritoryFaction.OWN))
        val decision = TerritoryEpochSolver.solve(query(year = 100, prior = prior), blocks)
        val transition = decision.transition as EpochTransition.Resolved
        assertEquals(TransitionScheme.CONTINUOUS_SUCCESSION, transition.scheme)
        assertEquals(TransitionKind.CONTINUATION, transition.links.single().kind)
    }

    @Test
    fun `same block different regime produces recolor in place`() {
        val prior = PriorEpochSnapshot(listOf(PriorEpochRef("north", "wei", TerritoryFaction.ENEMY, RankTier.KINGDOM)))
        val blocks = listOf(block("north", start = 386, end = 589, regime = "jin", faction = TerritoryFaction.ENEMY))
        val decision = TerritoryEpochSolver.solve(query(year = 450, prior = prior), blocks)
        val transition = decision.transition as EpochTransition.Resolved
        assertEquals(TransitionScheme.RECOLOR_IN_PLACE, transition.scheme)
        val link = transition.links.single()
        assertEquals(TransitionKind.RECOLOR, link.kind)
        assertEquals("wei", link.priorRegimeId)
        assertEquals("jin", link.currentRegimeId)
    }

    @Test
    fun `dropped and new blocks produce fade cross`() {
        val prior = PriorEpochSnapshot(listOf(PriorEpochRef("old", "wei", TerritoryFaction.ENEMY, RankTier.KINGDOM)))
        val blocks = listOf(block("new", start = 220, end = 280, regime = "wu", faction = TerritoryFaction.ALLY))
        val decision = TerritoryEpochSolver.solve(query(year = 250, prior = prior), blocks)
        val transition = decision.transition as EpochTransition.Resolved
        assertEquals(TransitionScheme.FADE_CROSS, transition.scheme)
        val out = transition.links.first { it.kind == TransitionKind.FADE_OUT }
        val in_ = transition.links.first { it.kind == TransitionKind.FADE_IN }
        assertEquals("old", out.blockId)
        assertEquals("new", in_.blockId)
    }

    @Test
    fun `first frame without prior snapshot reports no prior epoch`() {
        val blocks = listOf(block("han", start = -206, end = 220, regime = "han"))
        val decision = TerritoryEpochSolver.solve(query(year = 100), blocks)
        assertTrue(decision.transition is EpochTransition.NoPriorEpoch)
    }

    // ─────────────────────────── 可见层集 / LOD 上限 / 校验 ───────────────────────────

    @Test
    fun `visible tier set suppresses other ranks with ledger reason`() {
        val blocks = listOf(
            block("empire", start = 618, end = 907, tier = RankTier.EMPIRE),
            block("warlord", start = 618, end = 907, tier = RankTier.WARLORD),
        )
        val decision = TerritoryEpochSolver.solve(
            query(year = 700, visibleTiers = setOf(RankTier.EMPIRE)),
            blocks,
        )
        assertEquals(listOf("empire"), decision.faces.map { it.id })
        assertEquals(listOf("warlord"), decision.suppressed.map { it.id })
        assertTrue(decision.suppressed.single().reason.isNotBlank())
    }

    @Test
    fun `lod far view caps face count and ledger excess`() {
        val blocks = (1..8).map {
            block("p$it", start = 618, end = 907, regime = "r$it", tier = RankTier.KINGDOM)
        }
        val decision = TerritoryEpochSolver.solve(query(year = 700, lod = ArbiterLod.LOD0), blocks)
        assertEquals(TerritoryEpochSolver.MAX_FACES_LOD0_FALLBACK, decision.faces.size)
        assertEquals(8 - TerritoryEpochSolver.MAX_FACES_LOD0_FALLBACK, decision.suppressed.size)
    }

    @Test
    fun `duplicate block id rejected as insufficient data`() {
        val blocks = listOf(
            block("dup", start = 1, end = 100),
            block("dup", start = 200, end = 300),
        )
        val decision = TerritoryEpochSolver.solve(query(year = 50), blocks)
        assertTrue(decision.verdict is EpochVerdict.InsufficientData)
        assertTrue(decision.faces.isEmpty())
    }

    @Test
    fun `blank block id rejected as insufficient data`() {
        val blocks = listOf(block("  ", start = 1, end = 100))
        val decision = TerritoryEpochSolver.solve(query(year = 50), blocks)
        assertTrue(decision.verdict is EpochVerdict.InsufficientData)
    }

    @Test
    fun `same input twice yields identical decision`() {
        val blocks = listOf(
            block("qin", start = -403, end = -221, regime = "qin", tier = RankTier.EMPIRE, faction = TerritoryFaction.OWN),
            block("qi", start = -403, end = -221, regime = "qi", tier = RankTier.KINGDOM, faction = TerritoryFaction.ENEMY),
        )
        val first = TerritoryEpochSolver.solve(query(year = -350, coeval = true), blocks)
        val second = TerritoryEpochSolver.solve(query(year = -350, coeval = true), blocks)
        assertEquals(first.faces.map { it.id }, second.faces.map { it.id })
        assertEquals(first.faces.map { it.opacityTier }, second.faces.map { it.opacityTier })
        assertEquals(first.verdict::class, second.verdict::class)
    }
}
