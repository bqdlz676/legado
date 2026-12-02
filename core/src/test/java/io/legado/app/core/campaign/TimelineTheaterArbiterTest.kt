package io.legado.app.core.campaign

import io.legado.app.core.layers.ArbiterLod
import io.legado.app.core.layers.DegradationStep
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 剧场模式时间轴裁决内核单测（纯 JVM，不依赖平台运行时）。
 *
 * 锁定口径：四态播放（播放 / 暂停 / 结束 / 反向）各 ≥2 例；三档倍速各 ≥1 例；
 * 拖拽吸附「窗口内吸附 / 窗口外自由」两条规则各 ≥1 例；跨事件跳转正向 / 反向两条路径
 * 各 ≥1 例；空序列 / 单事件兜底 ≥2 例；天象触发请求同一锚点只发一次 ≥1 例。
 */
class TimelineTheaterArbiterTest {

    private fun event(
        id: String,
        offset: Long,
        participants: List<String> = listOf("A"),
        intent: TimelineTheaterArbiterContract.MarchIntent =
            TimelineTheaterArbiterContract.MarchIntent.ADVANCE,
        strength: Double = 0.0,
        anchor: String? = null,
        place: String? = null,
    ) = TimelineTheaterArbiterContract.CampaignEvent(
        id = id,
        offsetMs = offset,
        participants = participants,
        placeId = place,
        intent = intent,
        pillarStrength = strength,
        skyAnchor = anchor,
    )

    private fun input(
        events: List<TimelineTheaterArbiterContract.CampaignEvent>,
        state: TimelineTheaterArbiterContract.PlaybackState =
            TimelineTheaterArbiterContract.PlaybackState.PLAYING,
        speed: TimelineTheaterArbiterContract.SpeedTier =
            TimelineTheaterArbiterContract.SpeedTier.NORMAL_1,
        currentMs: Long = 0L,
        elapsedMs: Long = 1000L,
        dragTarget: Long? = null,
        performed: Set<String> = emptySet(),
        lod: ArbiterLod = ArbiterLod.LOD2,
        degradation: List<DegradationStep> = emptyList(),
        selectedId: String? = null,
        mode: CampaignModeArbiter.EngineMode = CampaignModeArbiter.EngineMode.SANDBOX,
        replayRequested: Boolean = false,
    ) = TimelineTheaterArbiterContract.TheaterInput(
        events = events,
        state = state,
        speed = speed,
        currentMs = currentMs,
        elapsedMs = elapsedMs,
        dragTargetMs = dragTarget,
        performedEventIds = performed,
        lod = lod,
        degradation = degradation,
        selectedId = selectedId,
        mode = mode,
        replayRequested = replayRequested,
    )

    private fun admit(
        verdict: TimelineTheaterArbiterContract.TheaterVerdict,
    ): TimelineTheaterArbiterContract.TheaterDecision {
        assertTrue(verdict is TimelineTheaterArbiterContract.TheaterVerdict.Admitted)
        return (verdict as TimelineTheaterArbiterContract.TheaterVerdict.Admitted).decision
    }

    private val threeEvents = listOf(
        event("e1", 1000L, participants = listOf("A")),
        event("e2", 3000L, participants = listOf("B"), strength = 0.8),
        event("e3", 6000L, participants = listOf("A", "B"), anchor = "meteor"),
    )

    // ── 播放态（PLAYING）≥2 ──

    @Test
    fun `playing advances forward by one beat`() {
        val decision = admit(TimelineTheaterArbiter.adjudicate(input(threeEvents)))
        assertEquals(1000L, decision.momentMs)
        assertEquals(
            TimelineTheaterArbiterContract.PlaybackState.PLAYING,
            decision.state,
        )
        assertEquals(listOf("e1"), decision.occurredEvents.map { it.id })
    }

    @Test
    fun `playing reaching end switches to finished`() {
        val decision = admit(
            TimelineTheaterArbiter.adjudicate(
                input(threeEvents, currentMs = 5500L, elapsedMs = 1000L),
            ),
        )
        assertEquals(6000L, decision.momentMs)
        assertEquals(
            TimelineTheaterArbiterContract.PlaybackState.FINISHED,
            decision.state,
        )
    }

    // ── 暂停态（PAUSED）≥2 ──

    @Test
    fun `paused freezes moment and ignores elapsed beat`() {
        val decision = admit(
            TimelineTheaterArbiter.adjudicate(
                input(
                    threeEvents,
                    state = TimelineTheaterArbiterContract.PlaybackState.PAUSED,
                    currentMs = 2000L,
                    elapsedMs = 1000L,
                ),
            ),
        )
        assertEquals(2000L, decision.momentMs)
        assertEquals(
            TimelineTheaterArbiterContract.PlaybackState.PAUSED,
            decision.state,
        )
    }

    @Test
    fun `paused drag seek keeps performed baseline and does not retrigger`() {
        val first = admit(
            TimelineTheaterArbiter.adjudicate(
                input(threeEvents, currentMs = 0L, elapsedMs = 1000L),
            ),
        )
        val second = admit(
            TimelineTheaterArbiter.adjudicate(
                input(
                    threeEvents,
                    state = TimelineTheaterArbiterContract.PlaybackState.PAUSED,
                    currentMs = 1000L,
                    dragTarget = 3000L,
                    performed = first.performedEventIds,
                ),
            ),
        )
        assertEquals(3000L, second.momentMs)
        assertTrue(second.skyRequests.none { it.eventId == "e1" })
    }

    // ── 结束态（FINISHED）≥2 ──

    @Test
    fun `finished stays at end and emits no new sky request`() {
        val decision = admit(
            TimelineTheaterArbiter.adjudicate(
                input(
                    threeEvents,
                    state = TimelineTheaterArbiterContract.PlaybackState.FINISHED,
                    currentMs = 6000L,
                ),
            ),
        )
        assertEquals(6000L, decision.momentMs)
        assertEquals(
            TimelineTheaterArbiterContract.PlaybackState.FINISHED,
            decision.state,
        )
        assertTrue(decision.skyRequests.isEmpty())
        assertTrue(decision.newlyTriggered.isEmpty())
    }

    @Test
    fun `finished replay request restarts to zero and resets performed set`() {
        val decision = admit(
            TimelineTheaterArbiter.adjudicate(
                input(
                    threeEvents,
                    state = TimelineTheaterArbiterContract.PlaybackState.FINISHED,
                    currentMs = 6000L,
                    performed = setOf("e1", "e2", "e3"),
                    replayRequested = true,
                ),
            ),
        )
        assertEquals(0L, decision.momentMs)
        assertTrue(decision.replayRestarted)
        assertTrue(decision.performedEventIds.isEmpty())
        assertEquals(
            TimelineTheaterArbiterContract.PlaybackState.PLAYING,
            decision.state,
        )
    }

    // ── 反向态（REVERSE）≥2 ──

    @Test
    fun `reverse moves backward by one beat`() {
        val decision = admit(
            TimelineTheaterArbiter.adjudicate(
                input(
                    threeEvents,
                    state = TimelineTheaterArbiterContract.PlaybackState.REVERSE,
                    currentMs = 3000L,
                ),
            ),
        )
        assertEquals(2000L, decision.momentMs)
        assertEquals(
            TimelineTheaterArbiterContract.PlaybackState.REVERSE,
            decision.state,
        )
    }

    @Test
    fun `reverse reaching start settles into paused`() {
        val decision = admit(
            TimelineTheaterArbiter.adjudicate(
                input(
                    threeEvents,
                    state = TimelineTheaterArbiterContract.PlaybackState.REVERSE,
                    currentMs = 500L,
                    elapsedMs = 1000L,
                ),
            ),
        )
        assertEquals(0L, decision.momentMs)
        assertEquals(
            TimelineTheaterArbiterContract.PlaybackState.PAUSED,
            decision.state,
        )
    }

    // ── 三档倍速各 ≥1 ──

    @Test
    fun `slow half speed advances half beat`() {
        val decision = admit(
            TimelineTheaterArbiter.adjudicate(
                input(threeEvents, speed = TimelineTheaterArbiterContract.SpeedTier.SLOW_05),
            ),
        )
        assertEquals(500L, decision.momentMs)
    }

    @Test
    fun `normal speed advances full beat`() {
        val decision = admit(
            TimelineTheaterArbiter.adjudicate(
                input(threeEvents, speed = TimelineTheaterArbiterContract.SpeedTier.NORMAL_1),
            ),
        )
        assertEquals(1000L, decision.momentMs)
    }

    @Test
    fun `double speed advances two beats`() {
        val decision = admit(
            TimelineTheaterArbiter.adjudicate(
                input(threeEvents, speed = TimelineTheaterArbiterContract.SpeedTier.FAST_2),
            ),
        )
        assertEquals(2000L, decision.momentMs)
    }

    // ── 拖拽吸附两条规则各 ≥1 ──

    @Test
    fun `drag within snap window adheres to nearest event`() {
        val decision = admit(
            TimelineTheaterArbiter.adjudicate(
                input(threeEvents, currentMs = 0L, dragTarget = 1300L),
            ),
        )
        assertTrue(decision.snap is TimelineTheaterArbiterContract.SnapResult.Snapped)
        val snapped = decision.snap as TimelineTheaterArbiterContract.SnapResult.Snapped
        assertEquals("e1", snapped.eventId)
        assertEquals(1000L, snapped.momentMs)
        assertEquals(300L, snapped.distanceMs)
    }

    @Test
    fun `drag outside snap window stays free moment`() {
        val decision = admit(
            TimelineTheaterArbiter.adjudicate(
                input(threeEvents, currentMs = 0L, dragTarget = 5000L),
            ),
        )
        assertTrue(decision.snap is TimelineTheaterArbiterContract.SnapResult.Free)
        assertEquals(5000L, decision.momentMs)
    }

    // ── 跨越事件跳转两条路径各 ≥1 ──

    @Test
    fun `forward jump crosses events via transition segment`() {
        val decision = admit(
            TimelineTheaterArbiter.adjudicate(
                input(threeEvents, currentMs = 0L, dragTarget = 6000L),
            ),
        )
        assertTrue(decision.transition is TimelineTheaterArbiterContract.TransitionPlan.TransitionSegment)
        val segment = decision.transition as TimelineTheaterArbiterContract.TransitionPlan.TransitionSegment
        assertEquals(0L, segment.fromMs)
        assertEquals(6000L, segment.toMs)
        assertTrue(segment.reason.startsWith("正向"))
    }

    @Test
    fun `backward jump crosses events via transition segment`() {
        val decision = admit(
            TimelineTheaterArbiter.adjudicate(
                input(threeEvents, currentMs = 6000L, dragTarget = 0L),
            ),
        )
        assertTrue(decision.transition is TimelineTheaterArbiterContract.TransitionPlan.TransitionSegment)
        val segment = decision.transition as TimelineTheaterArbiterContract.TransitionPlan.TransitionSegment
        assertTrue(segment.reason.startsWith("反向"))
    }

    // ── 空 / 单事件兜底 ≥2 ──

    @Test
    fun `empty event sequence is insufficient data`() {
        val verdict = TimelineTheaterArbiter.adjudicate(input(emptyList()))
        assertTrue(verdict is TimelineTheaterArbiterContract.TheaterVerdict.InsufficientData)
    }

    @Test
    fun `single event sequence admits baseline decision`() {
        val single = listOf(event("only", 1000L))
        val decision = admit(
            TimelineTheaterArbiter.adjudicate(input(single, elapsedMs = 0L)),
        )
        assertEquals(0L, decision.momentMs)
        assertTrue(decision.occurredEvents.isEmpty())
    }

    // ── 天象触发请求只发一次 ≥1 ──

    @Test
    fun `sky anchor request emits once and not again after performed`() {
        val anchored = listOf(event("s1", 1000L, anchor = "eclipse"))
        val first = admit(
            TimelineTheaterArbiter.adjudicate(input(anchored, currentMs = 0L, elapsedMs = 1000L)),
        )
        assertEquals(1, first.skyRequests.size)
        assertEquals("eclipse", first.skyRequests.first().anchorCode)

        val second = admit(
            TimelineTheaterArbiter.adjudicate(
                input(
                    anchored,
                    currentMs = 1000L,
                    elapsedMs = 1000L,
                    performed = first.performedEventIds,
                ),
            ),
        )
        assertTrue(second.skyRequests.isEmpty())
    }

    // ── 附加边界与档位收口 ──

    @Test
    fun `mode none suppresses march line`() {
        val decision = admit(
            TimelineTheaterArbiter.adjudicate(
                input(threeEvents, mode = CampaignModeArbiter.EngineMode.NONE),
            ),
        )
        val lineToggles = decision.toggles.filter {
            it.kind == TimelineTheaterArbiterContract.VisualElementKind.MARCH_LINE
        }
        assertTrue(lineToggles.all { !it.enabled })
        assertTrue(lineToggles.all { it.lineStyle == TimelineTheaterArbiterContract.MarchLineStyle.NONE })
    }

    @Test
    fun `pillar tier follows strength and lod cap`() {
        val strong = admit(
            TimelineTheaterArbiter.adjudicate(
                input(listOf(event("f", 1000L, strength = 0.9)), currentMs = 1000L),
            ),
        )
        val strongPillar = strong.toggles.first {
            it.kind == TimelineTheaterArbiterContract.VisualElementKind.LIGHT_PILLAR
        }
        assertEquals(TimelineTheaterArbiterContract.PillarTier.STRONG, strongPillar.pillar)

        val capped = admit(
            TimelineTheaterArbiter.adjudicate(
                input(
                    listOf(event("f", 1000L, strength = 0.9)),
                    currentMs = 1000L,
                    lod = ArbiterLod.LOD0,
                ),
            ),
        )
        val cappedPillar = capped.toggles.first {
            it.kind == TimelineTheaterArbiterContract.VisualElementKind.LIGHT_PILLAR
        }
        assertEquals(TimelineTheaterArbiterContract.PillarTier.WEAK, cappedPillar.pillar)
    }

    @Test
    fun `particle trim degrades pillar one tier`() {
        val decision = admit(
            TimelineTheaterArbiter.adjudicate(
                input(
                    listOf(event("f", 1000L, strength = 0.9)),
                    currentMs = 1000L,
                    degradation = listOf(DegradationStep.PARTICLE_TRIM),
                ),
            ),
        )
        val pillar = decision.toggles.first {
            it.kind == TimelineTheaterArbiterContract.VisualElementKind.LIGHT_PILLAR
        }
        assertEquals(TimelineTheaterArbiterContract.PillarTier.STANDARD, pillar.pillar)
    }

    @Test
    fun `selected participant territory face emphasized`() {
        val decision = admit(
            TimelineTheaterArbiter.adjudicate(
                input(threeEvents, currentMs = 1000L, selectedId = "A"),
            ),
        )
        val face = decision.toggles.first {
            it.kind == TimelineTheaterArbiterContract.VisualElementKind.TERRITORY_FACE &&
                it.targetId == "A"
        }
        assertEquals(TimelineTheaterArbiterContract.TerritoryOpacity.EMPHASIZED, face.territory)
    }

    @Test
    fun `negative current moment unacceptable`() {
        val verdict = TimelineTheaterArbiter.adjudicate(input(threeEvents, currentMs = -1L))
        assertTrue(verdict is TimelineTheaterArbiterContract.TheaterVerdict.Unacceptable)
    }

    @Test
    fun `duplicate event id insufficient data`() {
        val dup = listOf(event("x", 1000L), event("x", 3000L))
        val verdict = TimelineTheaterArbiter.adjudicate(input(dup))
        assertTrue(verdict is TimelineTheaterArbiterContract.TheaterVerdict.InsufficientData)
    }

    @Test
    fun `pillar strength out of range unacceptable`() {
        val bad = listOf(event("x", 1000L, strength = 1.5))
        val verdict = TimelineTheaterArbiter.adjudicate(input(bad))
        assertTrue(verdict is TimelineTheaterArbiterContract.TheaterVerdict.Unacceptable)
    }

    @Test
    fun `speed change does not reorder events or alter terminal clamp`() {
        val slow = admit(
            TimelineTheaterArbiter.adjudicate(
                input(
                    threeEvents,
                    speed = TimelineTheaterArbiterContract.SpeedTier.SLOW_05,
                    elapsedMs = 12000L,
                ),
            ),
        )
        val fast = admit(
            TimelineTheaterArbiter.adjudicate(
                input(
                    threeEvents,
                    speed = TimelineTheaterArbiterContract.SpeedTier.FAST_2,
                    elapsedMs = 3000L,
                ),
            ),
        )
        assertEquals(6000L, slow.momentMs)
        assertEquals(6000L, fast.momentMs)
        assertEquals(slow.occurredEvents.map { it.id }, fast.occurredEvents.map { it.id })
        assertEquals(
            TimelineTheaterArbiterContract.PlaybackState.FINISHED,
            slow.state,
        )
    }
}
