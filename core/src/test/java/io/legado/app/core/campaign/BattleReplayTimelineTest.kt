package io.legado.app.core.campaign

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 战局回放时间轴与关键帧索引契约单测（纯 JVM，不依赖 Android / Compose 运行时）。
 *
 * 锁定口径：单回合 / 多回合建轴与回合 → 时间戳映射；开战 / 转折 / 失守 / 终局关键帧识别；
 * 拖动与跳转定位求时点状态；时间戳重复、时长 0、负兵力等非法输入落 InsufficientData；
 * 回合跳号落 SparseTimeline 并逐项列明缺回合；空帧表落 Empty；规则无命中仍可回放；
 * 同输入两次建轴结果一致，拖动往返状态一致。
 */
class BattleReplayTimelineTest {

    private fun side(
        sideId: String = "red",
        sideName: String = "红方",
        strength: Double = 100.0,
        supply: Double = 30.0,
    ) = BattleReplayTimelineContract.ReplaySideSnapshot(
        sideId = sideId,
        sideName = sideName,
        strength = strength,
        supply = supply,
    )

    private fun cityChange(
        cityId: String,
        cityName: String,
        from: String?,
        to: String?,
        turn: Int,
    ) = BattleOutcomeSummaryContract.CityChange(
        cityId = cityId,
        cityName = cityName,
        fromSideId = from,
        toSideId = to,
        turn = turn,
    )

    private fun frame(
        turn: Int,
        timestamp: Long,
        sides: List<BattleReplayTimelineContract.ReplaySideSnapshot>,
        cityChanges: List<BattleOutcomeSummaryContract.CityChange> = emptyList(),
        terminal: Boolean = false,
        durationMillis: Long = 1_000L,
        note: String? = null,
    ) = BattleReplayTimelineContract.ReplayTurnFrame(
        turn = turn,
        timestamp = timestamp,
        durationMillis = durationMillis,
        sides = sides,
        cityChanges = cityChanges,
        terminal = terminal,
        note = note,
    )

    private fun twoSides(
        redStrength: Double = 100.0,
        blueStrength: Double = 90.0,
    ) = listOf(
        side("red", "红方", redStrength),
        side("blue", "蓝方", blueStrength),
    )

    private fun timeline(
        result: BattleReplayTimelineContract.BattleReplayResult,
    ) = result as BattleReplayTimelineContract.BattleReplayResult.Timeline

    private fun sparse(
        result: BattleReplayTimelineContract.BattleReplayResult,
    ) = result as BattleReplayTimelineContract.BattleReplayResult.SparseTimeline

    private fun insufficient(
        result: BattleReplayTimelineContract.BattleReplayResult,
    ) = result as BattleReplayTimelineContract.BattleReplayResult.InsufficientData

    private fun found(
        lookup: BattleReplayTimelineContract.ReplayLookup,
    ) = lookup as BattleReplayTimelineContract.ReplayLookup.Found

    // ── 主路径 ────────────────────────────────────────────────

    @Test
    fun `single turn replay builds timeline with opening anchor`() {
        // 单回合回放：一帧即完整时间轴；开战关键帧锚定首帧，终局标志缺省不出终局帧。
        val result = BattleReplayTimelineContract.Contract.build(
            listOf(frame(turn = 1, timestamp = 0L, sides = twoSides())),
        )
        assertTrue("单回合帧表应建成完整时间轴", result is BattleReplayTimelineContract.BattleReplayResult.Timeline)
        val timeline = timeline(result)
        assertEquals("帧表应只含一帧", 1, timeline.frames.size)
        assertEquals("首帧回合号应为 1", 1, timeline.frames.first().turn)
        val opening = timeline.keyframes.single { it.kind == BattleReplayTimelineContract.KeyframeKind.OPENING }
        assertEquals("开战关键帧应锚定首帧回合", 1, opening.turn)
        assertFalse("非终局帧不应出终局关键帧", timeline.keyframes.any { it.kind == BattleReplayTimelineContract.KeyframeKind.FINALE })
    }

    @Test
    fun `multi turn replay maps turn to strictly increasing timestamp`() {
        // 多回合映射：三帧按回合升序，时间戳随回合严格递增，回合 → 时间戳一一对应。
        val frames = listOf(
            frame(turn = 1, timestamp = 0L, sides = twoSides()),
            frame(turn = 2, timestamp = 1_000L, sides = twoSides(redStrength = 90.0, blueStrength = 80.0)),
            frame(turn = 3, timestamp = 2_500L, sides = twoSides(redStrength = 80.0, blueStrength = 60.0)),
        )
        val result = BattleReplayTimelineContract.Contract.build(frames)
        val timeline = timeline(result)
        assertEquals("帧表应含三帧", 3, timeline.frames.size)
        assertEquals("回合 1 时间戳应为 0", 0L, timeline.frames[0].timestamp)
        assertEquals("回合 2 时间戳应为 1000", 1_000L, timeline.frames[1].timestamp)
        assertEquals("回合 3 时间戳应为 2500", 2_500L, timeline.frames[2].timestamp)
        val timestamps = timeline.frames.map { it.timestamp }
        assertEquals("时间戳应严格递增", timestamps, timestamps.sorted())
    }

    @Test
    fun `opening keyframe marked on first frame`() {
        // 关键帧识别开战：首帧无论态势如何都记开战锚点，标注回合与时间戳可回源。
        val frames = listOf(
            frame(turn = 5, timestamp = 200L, sides = twoSides()),
            frame(turn = 6, timestamp = 1_200L, sides = twoSides(redStrength = 95.0, blueStrength = 85.0)),
        )
        val timeline = timeline(BattleReplayTimelineContract.Contract.build(frames))
        val opening = timeline.keyframes.first { it.kind == BattleReplayTimelineContract.KeyframeKind.OPENING }
        assertEquals("开战锚点回合应为 5", 5, opening.turn)
        assertEquals("开战锚点时间戳应为 200", 200L, opening.timestamp)
        assertTrue("开战标注应为中文短句", opening.description.contains("开战"))
    }

    @Test
    fun `turning point keyframe marked on heavy strength drop`() {
        // 关键帧识别转折：红方第二帧兵力 100 → 70，折损 0.30 ≥ 0.25 门槛，记转折关键帧。
        val frames = listOf(
            frame(turn = 1, timestamp = 0L, sides = twoSides(redStrength = 100.0, blueStrength = 90.0)),
            frame(turn = 2, timestamp = 1_000L, sides = twoSides(redStrength = 70.0, blueStrength = 85.0)),
        )
        val timeline = timeline(BattleReplayTimelineContract.Contract.build(frames))
        val turning = timeline.keyframes.filter { it.kind == BattleReplayTimelineContract.KeyframeKind.TURNING_POINT }
        assertEquals("应只命中一条转折关键帧", 1, turning.size)
        assertEquals("转折目标应为红方", "red", turning.first().targetId)
        assertEquals("转折命中回合应为 2", 2, turning.first().turn)
    }

    @Test
    fun `locate by timestamp returns state with occurred events and strength summary`() {
        // 跳转求状态：定位到第二帧时点，已发生事件含前两回合，兵力摘要取各阵营最新帧快照。
        val frames = listOf(
            frame(turn = 1, timestamp = 0L, sides = twoSides(redStrength = 100.0, blueStrength = 90.0)),
            frame(turn = 2, timestamp = 1_000L, sides = twoSides(redStrength = 80.0, blueStrength = 70.0)),
            frame(turn = 3, timestamp = 2_000L, sides = twoSides(redStrength = 75.0, blueStrength = 50.0)),
        )
        val result = BattleReplayTimelineContract.Contract.build(frames)
        val lookup = BattleReplayTimelineContract.Contract.locate(result, 1_000L)
        val found = found(lookup)
        assertEquals("命中帧应为回合 2", 2, found.frame.turn)
        assertEquals("已发生回合应为前两回合", listOf(1, 2), found.state.occurredTurns)
        val red = found.state.sides.first { it.sideId == "red" }
        assertEquals("红方兵力应取第二帧快照 80", 80.0, red.strength, 1e-9)
        val blue = found.state.sides.first { it.sideId == "blue" }
        assertEquals("蓝方兵力应取第二帧快照 70", 70.0, blue.strength, 1e-9)
    }

    @Test
    fun `breach keyframe marked on city changing hands`() {
        // 失守识别：泸州由蓝方转红方，第二帧记失守关键帧，城池标识回源可查。
        val frames = listOf(
            frame(
                turn = 1, timestamp = 0L, sides = twoSides(),
                cityChanges = listOf(cityChange("luzhou", "泸州", null, "blue", 1)),
            ),
            frame(
                turn = 2, timestamp = 1_000L, sides = twoSides(),
                cityChanges = listOf(cityChange("luzhou", "泸州", "blue", "red", 2)),
            ),
        )
        val timeline = timeline(BattleReplayTimelineContract.Contract.build(frames))
        val breach = timeline.keyframes.filter { it.kind == BattleReplayTimelineContract.KeyframeKind.BREACH }
        assertEquals("应只命中一条失守关键帧", 1, breach.size)
        assertEquals("失守目标应为泸州", "luzhou", breach.first().targetId)
    }

    @Test
    fun `finale keyframe marked on terminal last frame`() {
        // 终局识别：末帧 terminal = true 记终局关键帧；非终局末帧不出终局条目。
        val frames = listOf(
            frame(turn = 1, timestamp = 0L, sides = twoSides()),
            frame(turn = 2, timestamp = 1_000L, sides = twoSides(redStrength = 60.0, blueStrength = 20.0), terminal = true),
        )
        val timeline = timeline(BattleReplayTimelineContract.Contract.build(frames))
        val finale = timeline.keyframes.filter { it.kind == BattleReplayTimelineContract.KeyframeKind.FINALE }
        assertEquals("终局帧应命中一条终局关键帧", 1, finale.size)
        assertEquals("终局回合应为 2", 2, finale.first().turn)
    }

    // ── 边界与拒绝分支 ────────────────────────────────────────

    @Test
    fun `duplicate timestamp rejected as insufficient data`() {
        // 时间戳重复：两回合占用同一时间戳，滑条定位会并列歧义，显式拒绝落数据不足。
        val frames = listOf(
            frame(turn = 1, timestamp = 500L, sides = twoSides()),
            frame(turn = 2, timestamp = 500L, sides = twoSides()),
        )
        val result = BattleReplayTimelineContract.Contract.build(frames)
        assertTrue("重复时间戳应落数据不足", result is BattleReplayTimelineContract.BattleReplayResult.InsufficientData)
        assertTrue("理由应写明时间戳重复", insufficient(result).reason.contains("时间戳"))
    }

    @Test
    fun `missing turn numbers marked sparse with listed gaps`() {
        // 回合跳号：回合 1 与 3 之间缺回合 2；落稀疏时间轴，缺项逐条列明，已得帧仍可回放。
        val frames = listOf(
            frame(turn = 1, timestamp = 0L, sides = twoSides()),
            frame(turn = 3, timestamp = 2_000L, sides = twoSides(redStrength = 80.0, blueStrength = 70.0)),
        )
        val result = BattleReplayTimelineContract.Contract.build(frames)
        assertTrue("跳号应落稀疏时间轴", result is BattleReplayTimelineContract.BattleReplayResult.SparseTimeline)
        val sparse = sparse(result)
        assertEquals("已得帧应含两帧", 2, sparse.frames.size)
        assertEquals("缺项应列明回合 2", listOf("回合 2 记录缺失"), sparse.missing)
        assertTrue("稀疏理由应说明断档口径", sparse.reason.contains("缺失"))
    }

    @Test
    fun `empty replay lands empty state without fallback`() {
        // 空回放：帧表为空落 Empty，不补默认帧、不出空白滑条状态。
        val result = BattleReplayTimelineContract.Contract.build(emptyList())
        assertTrue("空帧表应落空回放态", result is BattleReplayTimelineContract.BattleReplayResult.Empty)
        val lookup = BattleReplayTimelineContract.Contract.locate(result, 0L)
        assertTrue("空回放不可定位", lookup is BattleReplayTimelineContract.ReplayLookup.Unavailable)
    }

    @Test
    fun `no event driven keyframe rule hit still replayable`() {
        // 关键帧规则无命中：兵力小幅波动、无城池易手、非终局；除结构性开战锚点外无事件关键帧，
        // 时间轴仍可正常定位回放。
        val frames = listOf(
            frame(turn = 1, timestamp = 0L, sides = twoSides(redStrength = 100.0, blueStrength = 90.0)),
            frame(turn = 2, timestamp = 1_000L, sides = twoSides(redStrength = 96.0, blueStrength = 88.0)),
        )
        val timeline = timeline(BattleReplayTimelineContract.Contract.build(frames))
        assertFalse("不应出转折关键帧", timeline.keyframes.any { it.kind == BattleReplayTimelineContract.KeyframeKind.TURNING_POINT })
        assertFalse("不应出失守关键帧", timeline.keyframes.any { it.kind == BattleReplayTimelineContract.KeyframeKind.BREACH })
        assertFalse("不应出终局关键帧", timeline.keyframes.any { it.kind == BattleReplayTimelineContract.KeyframeKind.FINALE })
        val lookup = BattleReplayTimelineContract.Contract.locate(
            BattleReplayTimelineContract.BattleReplayResult.Timeline(timeline.frames, timeline.keyframes),
            1_000L,
        )
        assertTrue("无事件关键帧仍应可定位", lookup is BattleReplayTimelineContract.ReplayLookup.Found)
    }

    @Test
    fun `zero total replay duration rejected as insufficient data`() {
        // 时长 0：各帧时长皆为 0，整局无可播时段，显式落数据不足，不按单帧静默读盘兜底。
        val frames = listOf(
            frame(turn = 1, timestamp = 0L, sides = twoSides(), durationMillis = 0L),
            frame(turn = 2, timestamp = 1_000L, sides = twoSides(), durationMillis = 0L),
        )
        val result = BattleReplayTimelineContract.Contract.build(frames)
        assertTrue("时长 0 应落数据不足", result is BattleReplayTimelineContract.BattleReplayResult.InsufficientData)
        assertTrue("理由应写明回放时长为 0", insufficient(result).reason.contains("时长为 0"))
    }

    @Test
    fun `boundary timestamps resolve before start on exact edges and after end`() {
        // 边界时间点：早于起点落 BeforeStart（空战线）；恰等于末帧时间戳命中末帧；晚于终点落 AfterEnd。
        val frames = listOf(
            frame(turn = 1, timestamp = 0L, sides = twoSides()),
            frame(turn = 2, timestamp = 1_000L, sides = twoSides(redStrength = 80.0, blueStrength = 70.0)),
        )
        val result = BattleReplayTimelineContract.Contract.build(frames)

        val before = BattleReplayTimelineContract.Contract.locate(result, -1L)
        assertTrue("早于起点应落 BeforeStart", before is BattleReplayTimelineContract.ReplayLookup.BeforeStart)
        assertTrue("起点之前无已发生回合",
            (before as BattleReplayTimelineContract.ReplayLookup.BeforeStart).state.occurredTurns.isEmpty())

        val exactEnd = BattleReplayTimelineContract.Contract.locate(result, 1_000L)
        assertTrue("恰等于末帧时间戳应命中末帧", exactEnd is BattleReplayTimelineContract.ReplayLookup.Found)
        assertEquals("命中帧应为末帧回合 2", 2, found(exactEnd).frame.turn)

        val after = BattleReplayTimelineContract.Contract.locate(result, 5_000L)
        assertTrue("晚于终点应落 AfterEnd", after is BattleReplayTimelineContract.ReplayLookup.AfterEnd)
        assertEquals("终点之后应含全部已发生回合", listOf(1, 2),
            (after as BattleReplayTimelineContract.ReplayLookup.AfterEnd).state.occurredTurns)
    }

    @Test
    fun `build result is deterministic across repeated calls`() {
        // 确定性：同一帧表两次建轴，帧序、关键帧类别 / 目标 / 描述逐条相等，不依赖集合遍历顺序。
        val frames = listOf(
            frame(turn = 1, timestamp = 0L, sides = twoSides()),
            frame(
                turn = 2, timestamp = 1_000L, sides = twoSides(redStrength = 60.0, blueStrength = 80.0),
                cityChanges = listOf(cityChange("luzhou", "泸州", "blue", "red", 2)),
            ),
            frame(turn = 3, timestamp = 2_000L, sides = twoSides(redStrength = 55.0, blueStrength = 30.0), terminal = true),
        )
        val first = timeline(BattleReplayTimelineContract.Contract.build(frames))
        val second = timeline(BattleReplayTimelineContract.Contract.build(frames))
        assertEquals("两次建轴帧表应一致", first.frames.map { it.turn }, second.frames.map { it.turn })
        assertEquals("两次建轴关键帧类别序列应一致", first.keyframes.map { it.kind }, second.keyframes.map { it.kind })
        assertEquals("两次建轴关键帧目标序列应一致", first.keyframes.map { it.targetId }, second.keyframes.map { it.targetId })
        assertEquals("两次建轴关键帧描述应逐条一致", first.keyframes.map { it.description }, second.keyframes.map { it.description })
    }

    @Test
    fun `drag forward then back yields consistent state`() {
        // 拖动后状态一致：先拖到第三帧、再拖回第一帧，回退后已发生回合与兵力摘要与直达第一帧一致。
        val frames = listOf(
            frame(turn = 1, timestamp = 0L, sides = twoSides(redStrength = 100.0, blueStrength = 90.0)),
            frame(turn = 2, timestamp = 1_000L, sides = twoSides(redStrength = 80.0, blueStrength = 70.0)),
            frame(turn = 3, timestamp = 2_000L, sides = twoSides(redStrength = 70.0, blueStrength = 50.0)),
        )
        val result = BattleReplayTimelineContract.Contract.build(frames)

        val forwarded = found(BattleReplayTimelineContract.Contract.locate(result, 2_000L))
        assertEquals("拖到第三帧应含三回合", listOf(1, 2, 3), forwarded.state.occurredTurns)

        val back = found(BattleReplayTimelineContract.Contract.locate(result, 0L))
        val direct = found(BattleReplayTimelineContract.Contract.locate(result, 0L))
        assertEquals("回退第一帧已发生回合应只含回合 1", listOf(1), back.state.occurredTurns)
        assertEquals("回退后红方兵力应回到第一帧 100", 100.0, back.state.sides.first { it.sideId == "red" }.strength, 1e-9)
        assertEquals("往返后状态与直达一致", direct.state.occurredTurns, back.state.occurredTurns)
        assertEquals("往返后兵力摘要与直达一致", direct.state.sides, back.state.sides)
    }

    // ── 补充边界 ──────────────────────────────────────────────

    @Test
    fun `locate by turn jumps exactly to matching frame`() {
        // 跳转定位：按回合号精确命中帧；稀疏段内缺失回合回退最近已得帧，不抛异常。
        val frames = listOf(
            frame(turn = 1, timestamp = 0L, sides = twoSides()),
            frame(turn = 3, timestamp = 2_000L, sides = twoSides(redStrength = 80.0, blueStrength = 70.0)),
        )
        val result = BattleReplayTimelineContract.Contract.build(frames)

        val exact = BattleReplayTimelineContract.Contract.locateTurn(result, 3)
        assertTrue("回合 3 应精确命中", exact is BattleReplayTimelineContract.ReplayLookup.Found)
        assertEquals("命中帧应为回合 3", 3, found(exact).frame.turn)

        val gap = BattleReplayTimelineContract.Contract.locateTurn(result, 2)
        assertTrue("缺失回合 2 应回退最近已得帧", gap is BattleReplayTimelineContract.ReplayLookup.Found)
        assertEquals("回退帧应为回合 1", 1, found(gap).frame.turn)
    }

    @Test
    fun `state at time carries city holdings accumulated from occurred frames`() {
        // 时点战线摘要：截至第二帧，城池归属取已发生易手累计；未发生帧的归属不预读。
        val frames = listOf(
            frame(
                turn = 1, timestamp = 0L, sides = twoSides(),
                cityChanges = listOf(cityChange("luzhou", "泸州", null, "blue", 1)),
            ),
            frame(
                turn = 2, timestamp = 1_000L, sides = twoSides(),
                cityChanges = listOf(cityChange("luzhou", "泸州", "blue", "red", 2)),
            ),
            frame(turn = 3, timestamp = 2_000L, sides = twoSides()),
        )
        val result = BattleReplayTimelineContract.Contract.build(frames)
        val atSecond = found(BattleReplayTimelineContract.Contract.locate(result, 1_000L))
        assertEquals("第二帧时点泸州应归属红方", "red", atSecond.state.holdings["luzhou"])
        val atFirst = found(BattleReplayTimelineContract.Contract.locate(result, 0L))
        assertEquals("第一帧时点泸州应归属蓝方", "blue", atFirst.state.holdings["luzhou"])
    }
}
