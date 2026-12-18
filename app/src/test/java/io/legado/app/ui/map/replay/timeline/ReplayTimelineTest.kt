package io.legado.app.ui.map.replay.timeline

import io.legado.app.ui.map.replay.timeline.ReplayResult.Ready
import io.legado.app.ui.map.replay.timeline.ReplayResult.Unavailable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 演义时间轴与事件回放（MAP-REPLAY-01）纯 JVM 单测。
 *
 * 覆盖：乱序稳定排序、边界归属、总时长、播放 / tick 推进、暂停不推进、续播、seek、
 * 任意点退出到 Exited、退出回原文载荷、数据缺失不可起播、入口置灰不假点、恢复可点、
 * 坏 JSON / 缺字段兜底、空时间轴、重复 pause / exit 幂等。
 */
class ReplayTimelineTest {

    private fun ev(timeMs: Long, tag: String) =
        ReplayEvent(timeMs, TextCardCue(tag, "body-$tag"))

    private fun readyTimeline(vararg events: ReplayEvent): ReplayTimeline =
        when (val result = ReplayTimeline.from(events.toList())) {
            is Ready -> result.value
            is Unavailable -> throw AssertionError("装配应成功：${result.reason}")
        }

    private fun sampleTimeline(): ReplayTimeline = readyTimeline(
        ev(100L, "a"),
        ev(300L, "b"),
        ev(500L, "c"),
    )

    @Test
    fun `out of order events are stably sorted by timeMs`() {
        val result = ReplayTimeline.from(
            listOf(ev(500L, "b"), ev(100L, "a"), ev(500L, "c")),
        )
        assertTrue(result is Ready)
        val timeline = (result as Ready).value
        assertEquals(listOf(100L, 500L, 500L), timeline.events.map { it.timeMs })
        // 同刻事件保持输入相对顺序：b 先于 c。
        assertEquals("b", (timeline.events[1].cue as TextCardCue).title)
        assertEquals("c", (timeline.events[2].cue as TextCardCue).title)
    }

    @Test
    fun `viewAt boundary equals timeMs is included and earlier t excludes`() {
        val timeline = sampleTimeline()
        val atExact = timeline.viewAt(100L)
        assertEquals(0, atExact.currentIndex)
        assertEquals(1, atExact.events.size)
        val before = timeline.viewAt(99L)
        assertEquals(-1, before.currentIndex)
        assertTrue(before.events.isEmpty())
    }

    @Test
    fun `durationMs is last event time`() {
        val timeline = readyTimeline(ev(100L, "a"), ev(300L, "b"))
        assertEquals(300L, timeline.durationMs)
    }

    @Test
    fun `tick in playing advances clock and clamps at duration`() {
        val machine = ReplayStateMachine()
        machine.start(sampleTimeline(), "source-chapter-1")
        machine.tick(200L)
        assertEquals(200L, machine.clockMs)
        machine.tick(1000L)
        assertEquals(500L, machine.clockMs)
    }

    @Test
    fun `tick in paused does not advance clock`() {
        val machine = ReplayStateMachine()
        machine.start(sampleTimeline(), "source-chapter-1")
        machine.pause()
        machine.tick(500L)
        assertEquals(0L, machine.clockMs)
    }

    @Test
    fun `resume after pause continues playback`() {
        val machine = ReplayStateMachine()
        machine.start(sampleTimeline(), "source-chapter-1")
        machine.pause()
        machine.resume()
        machine.tick(300L)
        assertEquals(300L, machine.clockMs)
        assertEquals(ReplayPlaybackState.Playing, machine.state)
    }

    @Test
    fun `seek in playing sets clock and keeps playing`() {
        val machine = ReplayStateMachine()
        machine.start(sampleTimeline(), "source-chapter-1")
        machine.seek(250L)
        assertEquals(250L, machine.clockMs)
        assertEquals(ReplayPlaybackState.Playing, machine.state)
    }

    @Test
    fun `exit at arbitrary playback point reaches exited`() {
        val machine = ReplayStateMachine()
        machine.start(sampleTimeline(), "source-chapter-1")
        machine.tick(120L)
        machine.pause()
        val transition = machine.exit()
        assertEquals(ReplayPlaybackState.Exited, transition.state)
        assertEquals(ReplayPlaybackState.Exited, machine.state)
    }

    @Test
    fun `exit produces non empty source payload for back to source`() {
        val machine = ReplayStateMachine()
        machine.start(sampleTimeline(), "source-chapter-12")
        val transition = machine.exit()
        assertNotNull(transition.exit)
        assertEquals("source-chapter-12", transition.exit!!.sourceRef)
        assertTrue(transition.exit!!.sourceRef.isNotBlank())
    }

    @Test
    fun `missing timeline start lands unavailable and cannot play`() {
        val machine = ReplayStateMachine()
        val transition = machine.start(null, "source-chapter-1")
        assertEquals(ReplayPlaybackState.Unavailable, transition.state)
        machine.tick(500L)
        machine.seek(200L)
        assertEquals(ReplayPlaybackState.Unavailable, machine.state)
        assertEquals(0L, machine.clockMs)
    }

    @Test
    fun `disabled entry click returns disabled and never enters playing`() {
        val entry = ReplayEntryState.unavailable("回放数据缺失")
        assertFalse(entry.enabled)
        val click = entry.onClick()
        assertTrue(click is EntryClick.Disabled)
        assertEquals("回放数据缺失", (click as EntryClick.Disabled).reason)

        val machine = ReplayStateMachine()
        machine.start(null, "source-chapter-1")
        assertEquals(ReplayPlaybackState.Unavailable, machine.state)
    }

    @Test
    fun `recovered entry click enters playback`() {
        val entry = ReplayEntryState.available()
        assertTrue(entry.enabled)
        assertTrue(entry.onClick() is EntryClick.Enter)

        val machine = ReplayStateMachine()
        machine.start(sampleTimeline(), "source-chapter-1")
        assertEquals(ReplayPlaybackState.Playing, machine.state)
    }

    @Test
    fun `bad json returns unavailable with reason`() {
        val result = ReplayTimelineParser.parse("{not a json")
        assertTrue(result is Unavailable)
        assertTrue((result as Unavailable).reason.isNotBlank())
    }

    @Test
    fun `missing fields return unavailable with reason`() {
        val json = """
            {
              "events": [
                { "timeMs": 100 },
                { "timeMs": 200, "cue": { "type": "marker" } }
              ]
            }
        """.trimIndent()
        val result = ReplayTimelineParser.parse(json)
        assertTrue(result is Unavailable)
        assertTrue((result as Unavailable).reason.isNotBlank())
    }

    @Test
    fun `empty event list is unavailable`() {
        val result = ReplayTimeline.from(emptyList())
        assertTrue(result is Unavailable)
        assertTrue((result as Unavailable).reason.isNotBlank())
    }

    @Test
    fun `repeated pause and exit are idempotent and safe`() {
        val machine = ReplayStateMachine()
        machine.start(sampleTimeline(), "source-chapter-1")
        machine.pause()
        machine.pause()
        assertEquals(ReplayPlaybackState.Paused, machine.state)
        machine.exit()
        val secondExit = machine.exit()
        assertEquals(ReplayPlaybackState.Exited, secondExit.state)
        assertNotNull(secondExit.exit)
        assertEquals("source-chapter-1", secondExit.exit!!.sourceRef)
    }

    @Test
    fun `seek rejected when idle or unavailable`() {
        val idle = ReplayStateMachine()
        idle.seek(250L)
        assertEquals(0L, idle.clockMs)
        assertEquals(ReplayPlaybackState.Idle, idle.state)

        val unavailable = ReplayStateMachine()
        unavailable.start(null, "source-chapter-1")
        unavailable.seek(250L)
        assertEquals(0L, unavailable.clockMs)
        assertEquals(ReplayPlaybackState.Unavailable, unavailable.state)
    }

    @Test
    fun `strict order rejects reversed events`() {
        val result = ReplayTimeline.from(
            listOf(ev(300L, "b"), ev(100L, "a")),
            strictOrder = true,
        )
        assertTrue(result is Unavailable)
        assertTrue((result as Unavailable).reason.isNotBlank())
    }

    @Test
    fun `parser happy path decodes five cue kinds`() {
        val json = """
            {
              "events": [
                { "timeMs": 100, "cue": { "type": "camera", "target": "长安", "zoom": 1.2, "durationMs": 300 } },
                { "timeMs": 200, "cue": { "type": "weather", "kind": "RAIN", "intensity": 0.6 } },
                { "timeMs": 300, "cue": { "type": "light", "preset": "DUSK", "light": 0.8 } },
                { "timeMs": 400, "cue": { "type": "marker", "markerId": "m1", "highlighted": true } },
                { "timeMs": 500, "cue": { "type": "text", "title": "火攻赤壁", "body": "东南风急" } }
              ]
            }
        """.trimIndent()
        val result = ReplayTimelineParser.parse(json)
        assertTrue(result is Ready)
        val timeline = (result as Ready).value
        assertEquals(5, timeline.events.size)
        assertEquals(500L, timeline.durationMs)
        assertTrue(timeline.events[0].cue is CameraCue)
        assertTrue(timeline.events[1].cue is WeatherCue)
        assertTrue(timeline.events[2].cue is LightCue)
        assertTrue(timeline.events[3].cue is MarkerCue)
        assertTrue(timeline.events[4].cue is TextCardCue)
    }

    @Test
    fun `assess unavailable result disables entry`() {
        val result = ReplayTimeline.from(emptyList())
        val entry = ReplayEntryState.assess(result)
        assertFalse(entry.enabled)
        assertNotNull(entry.reason)
    }

    @Test
    fun `blank json returns unavailable without throwing`() {
        val nullResult = ReplayTimelineParser.parse(null)
        assertTrue(nullResult is Unavailable)
        assertTrue((nullResult as Unavailable).reason.isNotBlank())
        val blank = ReplayTimelineParser.parse("   ")
        assertTrue(blank is Unavailable)
    }
}
