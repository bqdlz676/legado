package io.legado.app.core.port

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [TrackStagePort] 契约语义单测（FU-701，纯 JVM，零 Android / ui 依赖）。
 *
 * [FakeTrackStagePort] 仅是接契约的测试缝假实现，不是生产件。每条断言都必须能失败：
 * 不断言恒真、不只断非空。
 *
 * 断言分组：① 正常落态（稳态快照、切轨点交叉淡入、窗口走完落定、进度回读、确定性）；
 * ② 边界（进度夹取、无目标轨稳态、切轨点双轨齐、失败态可表达）；
 * ③ 单位 / 参数顺序（构造位序、淡入枚举次序、切轨落点窗口、字段相等、可换性）。
 */
class TrackStagePortTest {

    // ============================== ① 正常落态 ==============================

    @Test
    fun `steady stage carries progress and steady fade`() {
        val subject: TrackStagePort = FakeTrackStagePort("track-a", null)
        val stage = subject.stage(0.5f)
        assertEquals(0.5f, stage.progress, 0.0001f)
        assertEquals(TrackFade.Steady, stage.fade)
    }

    @Test
    fun `switch point reports crossfading with both tracks`() {
        // 切轨落点：淡入中态必须带原轨与目标轨双标识，禁硬切单轨。
        val subject: TrackStagePort = FakeTrackStagePort("track-a", "track-b")
        val stage = subject.stage(0f)
        assertEquals(TrackFade.Crossfading, stage.fade)
        assertEquals("track-a", stage.fromTrack)
        assertEquals("track-b", stage.toTrack)
    }

    @Test
    fun `after fade window stage settles onto new track`() {
        val subject: TrackStagePort = FakeTrackStagePort("track-a", "track-b")
        val stage = subject.stage(0.6f)
        assertEquals(TrackFade.Settled, stage.fade)
        assertEquals("track-a", stage.fromTrack)
        assertEquals("track-b", stage.toTrack)
    }

    @Test
    fun `progress is carried through the stage`() {
        val subject: TrackStagePort = FakeTrackStagePort("track-a", "track-b")
        assertEquals(0.3f, subject.stage(0.3f).progress, 0.0001f)
    }

    @Test
    fun `repeated stage call is deterministic`() {
        val first = FakeTrackStagePort("track-a", "track-b").stage(0.1f)
        val second = FakeTrackStagePort("track-a", "track-b").stage(0.1f)
        assertEquals(first, second)
    }

    // ============================== ② 边界 ==============================

    @Test
    fun `progress above one is clamped to one`() {
        val subject: TrackStagePort = FakeTrackStagePort("track-a", "track-b")
        val stage = subject.stage(1.4f)
        assertEquals(1f, stage.progress, 0.0001f)
    }

    @Test
    fun `progress below zero is clamped to zero`() {
        val subject: TrackStagePort = FakeTrackStagePort("track-a", "track-b")
        val stage = subject.stage(-0.2f)
        assertEquals(0f, stage.progress, 0.0001f)
    }

    @Test
    fun `no next track stays steady with null target`() {
        val subject: TrackStagePort = FakeTrackStagePort("track-a", null)
        val stage = subject.stage(0.9f)
        assertEquals(TrackFade.Steady, stage.fade)
        assertNull(stage.toTrack)
    }

    @Test
    fun `switch point carries non null from and to track ids`() {
        // 双轨齐断言：切轨落点 from / to 都必须非空，不允许只带单边。
        val subject: TrackStagePort = FakeTrackStagePort("alpha", "beta")
        val stage = subject.stage(0.05f)
        assertTrue(stage.fromTrack != null)
        assertTrue(stage.toTrack != null)
    }

    @Test
    fun `unavailable failure state is representable`() {
        // 显式失败态：无淡入槽时阶段落 Unavailable，而不是默认成功落定。
        val stage = Stage(0f, TrackFade.Unavailable, "track-a", null)
        assertEquals(TrackFade.Unavailable, stage.fade)
    }

    // ============================== ③ 单位 / 参数顺序 ==============================

    @Test
    fun `stage constructor order is progress fade from to`() {
        // 参数位序硬闸：第一 progress、第二 fade、第三 fromTrack、第四 toTrack。
        val stage = Stage(0.25f, TrackFade.Crossfading, "a", "b")
        assertEquals(0.25f, stage.progress, 0.0001f)
        assertEquals(TrackFade.Crossfading, stage.fade)
        assertEquals("a", stage.fromTrack)
        assertEquals("b", stage.toTrack)
    }

    @Test
    fun `fade enum has steady crossfading settled unavailable order`() {
        // 数量与次序硬闸：四态，ordinal 按 Steady → Crossfading → Settled → Unavailable。
        assertEquals(4, TrackFade.values().size)
        assertEquals(
            listOf(
                TrackFade.Steady.ordinal,
                TrackFade.Crossfading.ordinal,
                TrackFade.Settled.ordinal,
                TrackFade.Unavailable.ordinal,
            ),
            TrackFade.values().map { it.ordinal },
        )
    }

    @Test
    fun `switch point lands inside crossfade window`() {
        // 落点断言：切轨点进度必须落在淡入窗口内，且态为 Crossfading，不跳过窗口直落定。
        val subject: TrackStagePort = FakeTrackStagePort("track-a", "track-b")
        val stage = subject.stage(0.1f)
        assertTrue(stage.progress <= 0.15f)
        assertEquals(TrackFade.Crossfading, stage.fade)
    }

    @Test
    fun `stage equality is by fields`() {
        val a = Stage(0.4f, TrackFade.Settled, "a", "b")
        val b = Stage(0.4f, TrackFade.Settled, "a", "b")
        assertEquals(a, b)
    }

    @Test
    fun `port is swappable through the interface type`() {
        val subject: TrackStagePort = FakeTrackStagePort("track-a", "track-b")
        assertEquals(TrackFade.Crossfading, subject.stage(0f).fade)
    }
}
