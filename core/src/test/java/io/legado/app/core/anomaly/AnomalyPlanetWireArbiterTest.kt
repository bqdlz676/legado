package io.legado.app.core.anomaly

import io.legado.app.core.anomaly.AnomalyPlanetWireArbiterContract.AnomalySubLayer
import io.legado.app.core.anomaly.AnomalyPlanetWireArbiterContract.BodyVisibility
import io.legado.app.core.anomaly.AnomalyPlanetWireArbiterContract.ChoreographySnapshot
import io.legado.app.core.anomaly.AnomalyPlanetWireArbiterContract.ConcurrentAnomaly
import io.legado.app.core.anomaly.AnomalyPlanetWireArbiterContract.DayPhase
import io.legado.app.core.anomaly.AnomalyPlanetWireArbiterContract.JudgeFate
import io.legado.app.core.anomaly.AnomalyPlanetWireArbiterContract.LayerRole
import io.legado.app.core.anomaly.AnomalyPlanetWireArbiterContract.PlanetSnapshot
import io.legado.app.core.anomaly.AnomalyPlanetWireArbiterContract.RejectReason
import io.legado.app.core.anomaly.AnomalyPlanetWireArbiterContract.RecoveryAction
import io.legado.app.core.anomaly.AnomalyPlanetWireArbiterContract.ShowTier
import io.legado.app.core.anomaly.AnomalyPlanetWireArbiterContract.StageSegment
import io.legado.app.core.anomaly.AnomalyPlanetWireArbiterContract.TheaterSnapshot
import io.legado.app.core.anomaly.AnomalyPlanetWireArbiterContract.WirePlan
import io.legado.app.core.anomaly.AnomalyPlanetWireArbiterContract.WireRequest
import io.legado.app.core.anomaly.AnomalyPlanetWireArbiterContract.WireResetSnapshot
import io.legado.app.core.anomaly.AnomalyPlanetWireArbiterContract.WireVerdict
import io.legado.app.core.layers.ArbiterLod
import io.legado.app.core.layers.PlanetLayerId
import io.legado.app.core.perf.SkyDegradeLadder.SkyLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import io.legado.app.core.anomaly.AnomalyPlanetWireArbiterContract.DayPhase
import io.legado.app.core.anomaly.AnomalyPlanetWireArbiterContract.LayerRole
import io.legado.app.core.anomaly.AnomalyPlanetWireArbiterContract.RejectReason

/**
 * 异象接线星球裁决内核单测（纯 JVM，不依赖平台界面框架运行时）。
 *
 * 锁定口径：可上星计划层归属 / 子层序 / 三段时长；四类不可上星原因逐条独立分支；
 * 降级保收束砍过程；双异象串行排队与同壳叠加两条规则；拖时间轴 / 切书两类中途打断
 * 回收；自然结束复位选中态与基线快照。测试只写不跑，执行留 B 段云端 CI。
 */
class AnomalyPlanetWireArbiterTest {

    /** 天体夹具：火星高度 25°，在视场内。 */
    private fun bodies(id: String = "body:mars", altitude: Double = 25.0, inFov: Boolean = true) =
        listOf(BodyVisibility(id, altitude, inFov))

    /** 复位基线夹具：选中心宿二，窗口中心 180°/20°，fov 60°，blend 1.0，magLimit 6.5。 */
    private fun reset() = WireResetSnapshot(
        selectedId = "star-antares",
        centerRaDeg = 180.0,
        centerDecDeg = 20.0,
        fovDeg = 60.0,
        skyBlend = 1.0f,
        magLimit = 6.5f,
    )

    /** 编排夹具：重档 6000ms，起手 2000 / 极盛 4000 / 收束 6000。 */
    private fun choreography(tier: ShowTier = ShowTier.HEAVY) = ChoreographySnapshot(
        tier = tier,
        openingMs = 2_000L,
        climaxMs = 4_000L,
        closingMs = 6_000L,
        totalMs = 6_000L,
        reset = reset(),
    )

    private fun planet(
        lod: ArbiterLod = ArbiterLod.LOD2,
        ladder: SkyLevel? = SkyLevel.L0_FULL,
        suppressedByDay: Boolean = false,
        dayPhase: DayPhase = DayPhase.NIGHT,
        visibleRoles: Set<LayerRole> = LayerRole.entries.toSet(),
        selectedId: String? = "star-antares",
        lowEndDevice: Boolean = false,
        budgetOverrun: Boolean = false,
    ) = PlanetSnapshot(
        lod = lod,
        ladder = ladder,
        suppressedByDay = suppressedByDay,
        dayPhase = dayPhase,
        visibleRoles = visibleRoles,
        selectedId = selectedId,
        lowEndDevice = lowEndDevice,
        budgetOverrun = budgetOverrun,
    )

    private fun request(
        anomalyId: String = "anomaly:yinghuo",
        fate: JudgeFate = JudgeFate.ESTABLISHED,
        tier: ShowTier = ShowTier.HEAVY,
        bodies: List<BodyVisibility> = bodies(),
        planet: PlanetSnapshot = planet(),
        choreography: ChoreographySnapshot? = choreography(),
        theater: TheaterSnapshot = TheaterSnapshot(theaterActive = false, activeSkyPerformance = false),
        concurrent: List<ConcurrentAnomaly> = emptyList(),
        requestAtMs: Long = 0L,
        progressMs: Long = 0L,
    ) = WireRequest(
        anomalyId = anomalyId,
        fate = fate,
        strength = AnomalyPlanetWireArbiterContract.Strength.MARKED,
        tier = tier,
        bodies = bodies,
        planet = planet,
        choreography = choreography,
        theater = theater,
        concurrent = concurrent,
        requestAtMs = requestAtMs,
        progressMs = progressMs,
    )

    private fun requireAdmitted(verdict: WireVerdict): WirePlan {
        assertTrue("应落 Admitted，实得 $verdict", verdict is WireVerdict.Admitted)
        return (verdict as WireVerdict.Admitted).plan
    }

    private fun requireRejected(verdict: WireVerdict): RejectReason {
        assertTrue("应落 Rejected，实得 $verdict", verdict is WireVerdict.Rejected)
        return (verdict as WireVerdict.Rejected).reason
    }

    private fun requireQueued(verdict: WireVerdict): AnomalyPlanetWireArbiterContract.QueuePosition {
        assertTrue("应落 Queued，实得 $verdict", verdict is WireVerdict.Queued)
        return (verdict as WireVerdict.Queued).queue
    }

    // ── 可上星 ──

    @Test
    fun `admitted plan wires to sky atmosphere shell with fixed sub layer order`() {
        val plan = requireAdmitted(AnomalyPlanetWireArbiter.adjudicate(request()))
        assertEquals(PlanetLayerId.SKY_ATMOSPHERE, plan.hostLayer)
        assertEquals(
            listOf(AnomalySubLayer.HIGHLIGHT_TARGETS, AnomalySubLayer.PULSE_RING,
                AnomalySubLayer.EFFECT_TRAIL, AnomalySubLayer.LABEL_TAG),
            plan.subLayerOrder,
        )
    }

    @Test
    fun `admitted stage passes through three director segments`() {
        val plan = requireAdmitted(AnomalyPlanetWireArbiter.adjudicate(request()))
        val stage = plan.stage
        assertEquals(2_000L, stage.openingMs)
        assertEquals(4_000L, stage.climaxMs)
        assertEquals(6_000L, stage.closingMs)
        assertEquals(6_000L, stage.totalMs)
        assertFalse(stage.climaxTrimmed)
        assertEquals(
            listOf(StageSegment.OPENING, StageSegment.CLIMAX, StageSegment.CLOSING),
            stage.retained,
        )
    }

    @Test
    fun `admitted plan preserves existing selection and notes no rewrite`() {
        val plan = requireAdmitted(AnomalyPlanetWireArbiter.adjudicate(request()))
        assertTrue(plan.priority.selectionPreserved)
        assertNull(plan.concurrency)
        assertEquals("star-antares", plan.recovery.reset.selectedId)
    }

    // ── 四类不可上星原因 ──

    @Test
    fun `day phase rejects with day suppression reason`() {
        val verdict = AnomalyPlanetWireArbiter.adjudicate(
            request(planet = planet(dayPhase = DayPhase.DAY)),
        )
        assertEquals(RejectReason.DAY_SUPPRESSED, requireRejected(verdict))
    }

    @Test
    fun `suppressed by polar day flag rejects with day suppression reason`() {
        val verdict = AnomalyPlanetWireArbiter.adjudicate(
            request(planet = planet(suppressedByDay = true, dayPhase = DayPhase.NAUTICAL_TWILIGHT)),
        )
        assertEquals(RejectReason.DAY_SUPPRESSED, requireRejected(verdict))
    }

    @Test
    fun `lod0 far tier rejects as degrade unsupported`() {
        val verdict = AnomalyPlanetWireArbiter.adjudicate(
            request(planet = planet(lod = ArbiterLod.LOD0)),
        )
        assertEquals(RejectReason.DEGRADED_UNSUPPORTED, requireRejected(verdict))
    }

    @Test
    fun `most severe ladder with budget overrun rejects as degrade unsupported`() {
        val verdict = AnomalyPlanetWireArbiter.adjudicate(
            request(planet = planet(ladder = SkyLevel.L4_GALAXY_OFF, budgetOverrun = true)),
        )
        assertEquals(RejectReason.DEGRADED_UNSUPPORTED, requireRejected(verdict))
    }

    @Test
    fun `subject layer hidden rejects with layer hidden reason`() {
        val roles = LayerRole.entries.toSet() - LayerRole.STAR_POINTS
        val verdict = AnomalyPlanetWireArbiter.adjudicate(
            request(planet = planet(visibleRoles = roles)),
        )
        assertEquals(RejectReason.LAYER_HIDDEN, requireRejected(verdict))
    }

    @Test
    fun `all bodies below horizon rejects with viewpoint not visible reason`() {
        val verdict = AnomalyPlanetWireArbiter.adjudicate(
            request(bodies = bodies(altitude = -10.0)),
        )
        assertEquals(RejectReason.VIEWPOINT_NOT_VISIBLE, requireRejected(verdict))
    }

    @Test
    fun `bodies outside field of view rejects with viewpoint not visible reason`() {
        val verdict = AnomalyPlanetWireArbiter.adjudicate(
            request(bodies = bodies(inFov = false)),
        )
        assertEquals(RejectReason.VIEWPOINT_NOT_VISIBLE, requireRejected(verdict))
    }

    // ── 其余硬闸门 ──

    @Test
    fun `non established judge result rejects with not established reason`() {
        val verdict = AnomalyPlanetWireArbiter.adjudicate(
            request(fate = JudgeFate.REFUTED),
        )
        assertEquals(RejectReason.NOT_ESTABLISHED, requireRejected(verdict))
    }

    @Test
    fun `missing choreography rejects with director not ready reason`() {
        val verdict = AnomalyPlanetWireArbiter.adjudicate(
            request(choreography = null),
        )
        assertEquals(RejectReason.DIRECTOR_NOT_READY, requireRejected(verdict))
    }

    @Test
    fun `negative book time rejects with invalid input reason`() {
        val verdict = AnomalyPlanetWireArbiter.adjudicate(request(requestAtMs = -1L))
        assertEquals(RejectReason.INVALID_INPUT, requireRejected(verdict))
    }

    // ── 降级保收束砍过程 ──

    @Test
    fun `downgrade trims climax to floor while opening and closing are preserved`() {
        val plan = requireAdmitted(
            AnomalyPlanetWireArbiter.adjudicate(
                request(planet = planet(lowEndDevice = true)),
            ),
        )
        val stage = plan.stage
        assertTrue(stage.climaxTrimmed)
        assertEquals(AnomalyPlanetWireArbiterContract.Contract.MIN_TRIMMED_CLIMAX_MS, stage.climaxMs)
        assertEquals(2_000L, stage.openingMs)
        assertEquals(6_000L, stage.closingMs)
        assertEquals(listOf(StageSegment.OPENING, StageSegment.CLOSING), stage.retained)
        assertNotNull(stage.trimmedReason)
    }

    @Test
    fun `ladder at l2 or harsher trims climax but keeps closing segment`() {
        val plan = requireAdmitted(
            AnomalyPlanetWireArbiter.adjudicate(
                request(planet = planet(ladder = SkyLevel.L2_DUST_OFF)),
            ),
        )
        assertTrue(plan.stage.climaxTrimmed)
        assertEquals(6_000L, plan.stage.closingMs)
    }

    // ── 双异象并发两条规则 ──

    @Test
    fun `overlapping active anomaly queues sequentially behind heavier first`() {
        val other = ConcurrentAnomaly(
            anomalyId = "anomaly:comet",
            tier = ShowTier.HEAVY,
            active = true,
            bodyIds = setOf("body:mars", "body:comet"),
            requestAtMs = 0L,
        )
        val queue = requireQueued(
            AnomalyPlanetWireArbiter.adjudicate(request(concurrent = listOf(other))),
        )
        assertEquals(AnomalyPlanetWireArbiterContract.ConcurrencyRule.SEQUENTIAL_QUEUE, queue.rule)
        assertEquals(listOf("anomaly:comet"), queue.ahead)
        assertEquals(1, queue.rank)
    }

    @Test
    fun `disjoint active anomaly admits with superpose rule`() {
        val other = ConcurrentAnomaly(
            anomalyId = "anomaly:guest",
            tier = ShowTier.MEDIUM,
            active = true,
            bodyIds = setOf("body:guest-star"),
            requestAtMs = 0L,
        )
        val plan = requireAdmitted(
            AnomalyPlanetWireArbiter.adjudicate(request(concurrent = listOf(other))),
        )
        assertEquals(AnomalyPlanetWireArbiterContract.ConcurrencyRule.SUPERPOSE, plan.concurrency)
    }

    @Test
    fun `theater active sky performance queues anomaly behind theater`() {
        val queue = requireQueued(
            AnomalyPlanetWireArbiter.adjudicate(
                request(theater = TheaterSnapshot(theaterActive = true, activeSkyPerformance = true)),
            ),
        )
        assertEquals(AnomalyPlanetWireArbiterContract.ConcurrencyRule.SEQUENTIAL_QUEUE, queue.rule)
        assertEquals(listOf("theater:sky-performance"), queue.ahead)
        assertEquals(0, queue.rank)
    }

    // ── 中途打断回收 ──

    @Test
    fun `drag timeline interrupt restores baseline and registers performed`() {
        val plan = requireAdmitted(AnomalyPlanetWireArbiter.adjudicate(request()))
        val actions = plan.recovery.onDragTimeline
        assertTrue(actions.contains(RecoveryAction.REGISTER_PERFORMED))
        assertTrue(actions.contains(RecoveryAction.RESTORE_SELECTED_ID))
        assertTrue(actions.contains(RecoveryAction.RESTORE_CAMERA))
        assertTrue(actions.contains(RecoveryAction.RESTORE_SKY_BLEND))
        assertTrue(actions.contains(RecoveryAction.RESTORE_MAG_LIMIT))
    }

    @Test
    fun `book switch interrupt detaches effect and discards queue without registering performed`() {
        val plan = requireAdmitted(AnomalyPlanetWireArbiter.adjudicate(request()))
        val actions = plan.recovery.onBookSwitch
        assertTrue(actions.contains(RecoveryAction.DISCARD_QUEUE))
        assertTrue(actions.contains(RecoveryAction.DETACH_EFFECT_LAYER))
        assertFalse(actions.contains(RecoveryAction.REGISTER_PERFORMED))
    }

    // ── 结束回收与选中态恢复 ──

    @Test
    fun `finish recovery clears highlight pulse detaches layer and restores selection id`() {
        val plan = requireAdmitted(AnomalyPlanetWireArbiter.adjudicate(request()))
        val actions = plan.recovery.finish
        assertTrue(actions.contains(RecoveryAction.RESTORE_SELECTED_ID))
        assertTrue(actions.contains(RecoveryAction.CLEAR_HIGHLIGHT))
        assertTrue(actions.contains(RecoveryAction.CLEAR_PULSE))
        assertTrue(actions.contains(RecoveryAction.DETACH_EFFECT_LAYER))
        assertEquals("star-antares", plan.recovery.reset.selectedId)
        assertEquals(180.0, plan.recovery.reset.centerRaDeg, 0.0)
        assertEquals(20.0, plan.recovery.reset.centerDecDeg, 0.0)
        assertEquals(60.0, plan.recovery.reset.fovDeg, 0.0)
        assertEquals(1.0f, plan.recovery.reset.skyBlend)
        assertEquals(6.5f, plan.recovery.reset.magLimit)
    }

    @Test
    fun `same input twice yields identical verdict`() {
        val first = AnomalyPlanetWireArbiter.adjudicate(request())
        val second = AnomalyPlanetWireArbiter.adjudicate(request())
        assertEquals(first, second)
    }
}
