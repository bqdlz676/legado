package io.legado.app.core.audio

import io.legado.app.core.audio.GainEnvelopePlanner.AudioEvent
import io.legado.app.core.audio.GainEnvelopePlanner.DuckingParams
import io.legado.app.core.audio.GainEnvelopePlanner.EnvelopeVerdict
import io.legado.app.core.audio.GainEnvelopePlanner.Keyframe
import io.legado.app.core.audio.GainEnvelopePlanner.Segment
import io.legado.app.core.audio.GainEnvelopePlanner.Track
import io.legado.app.core.audio.GainEnvelopePlanner.Type
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [GainEnvelopePlanner] 增益包络与朗读闪避裁决单测（纯 JVM，只用 org.junit）。
 * 断言回源生产件口径：起压 / 恢复时长与增益、轨首轨尾走向、同刻不重复落点、
 * 单调不回退、增益区间、sealed 边界、交叉淡变判定；每条用例标注改坏哪条会红。
 */
class GainEnvelopePlannerTest {

    /** 夹具快捷构造事件。 */
    private fun ev(type: Type, ts: Long, label: String = ""): AudioEvent =
        AudioEvent(type = type, timestampMs = ts, label = label)

    /** 夹具快捷裁决。 */
    private fun plan(
        events: List<AudioEvent>,
        gains: Map<Track, Float> = emptyMap(),
        params: DuckingParams = DuckingParams(),
    ): EnvelopeVerdict = GainEnvelopePlanner.plan(events, gains, params)

    /** 取正常结论某轨曲线；红点：结论不是 Normal。 */
    private fun curveOf(verdict: EnvelopeVerdict, track: Track): List<Keyframe> {
        val normal = verdict as EnvelopeVerdict.Normal
        return normal.curves.getValue(track)
    }

    @Test
    fun `空事件序列判事件不足不出曲线`() {
        val verdict = plan(emptyList())
        assertTrue(verdict is EnvelopeVerdict.InsufficientEvents)
    }

    @Test
    fun `单页面切换事件正常出结论且只留锚点`() {
        val verdict = plan(listOf(ev(Type.PAGE_SWITCH, 120L)))
        val normal = verdict as EnvelopeVerdict.Normal
        assertEquals(120L, normal.totalDurationMs)
        assertTrue(normal.curves.values.all { it.isEmpty() })
        assertEquals(1, normal.ignored.size)
        assertEquals(Type.PAGE_SWITCH, normal.ignored.first().type)
    }

    @Test
    fun `朗读起压背景轨到闪避值结束后恢复原值`() {
        // 红点：背景轨没压下去、压到错的值，或恢复段时间 / 增益不对。
        val verdict = plan(listOf(ev(Type.SPEECH_START, 0L), ev(Type.SPEECH_END, 1000L)))
        val bg = curveOf(verdict, Track.BACKGROUND)
        assertEquals(Segment.FADE_OUT, bg.first().segment)
        assertEquals(0f, bg.first().gainDb, 1e-3f)
        val ducked = bg.first { it.timestampMs == 500L }
        assertEquals(-10.46f, ducked.gainDb, 1e-2f)
        val recover = bg.single { it.segment == Segment.RECOVERY }
        assertEquals(1000L, recover.timestampMs)
        assertEquals(-10.46f, recover.gainDb, 1e-2f)
        val back = bg.last()
        assertEquals(1800L, back.timestampMs)
        assertEquals(0f, back.gainDb, 1e-3f)
    }

    @Test
    fun `音效起同样压背景轨结束恢复`() {
        // 红点：音效帧背景轨不闪避，或恢复口径与朗读路径不一致。
        val verdict = plan(listOf(ev(Type.SFX_START, 0L), ev(Type.SFX_END, 1000L)))
        val bg = curveOf(verdict, Track.BACKGROUND)
        assertTrue(bg.any { it.gainDb == -10.46f })
        assertEquals(0f, bg.last().gainDb, 1e-3f)
    }

    @Test
    fun `朗读与音效同时开始背景轨只压一次不重复落点`() {
        // 红点：双源同刻各出一条压低斜坡，背景轨在 t=0 出现重复关键点。
        val verdict = plan(listOf(ev(Type.SPEECH_START, 0L), ev(Type.SFX_START, 0L)))
        val bg = curveOf(verdict, Track.BACKGROUND)
        assertEquals(1, bg.count { it.timestampMs == 0L })
    }

    @Test
    fun `朗读在播时音效切入记让位中断留痕`() {
        // 红点：音效让位没留痕，或中断轨道 / 原因取错。
        val verdict = plan(listOf(ev(Type.SPEECH_START, 0L), ev(Type.SFX_START, 100L, "sfx-1")))
        val normal = verdict as EnvelopeVerdict.Normal
        val hit = normal.interrupted.single { it.track == Track.SFX }
        assertEquals("sfx-1", hit.label)
        assertTrue(hit.reason.contains("让位"))
    }

    @Test
    fun `朗读起始朗读轨升起与背景轨压下构成交叉淡变`() {
        // 红点：交叉淡变漏判；朗读轨 FADE_IN 升起与背景轨 FADE_OUT 压下区间相交反向。
        val verdict = plan(listOf(ev(Type.SPEECH_START, 0L)))
        assertTrue((verdict as EnvelopeVerdict.Normal).hasCrossfade)
    }

    @Test
    fun `仅退后台瞬时静音不出斜坡故无交叉淡变`() {
        val verdict = plan(listOf(ev(Type.GO_BACKGROUND, 0L)))
        assertFalse((verdict as EnvelopeVerdict.Normal).hasCrossfade)
    }

    @Test
    fun `朗读轨首淡入从地板起升到原值`() {
        // 红点：轨首不从地板起坡，或淡入段类型 / 终点增益取错。
        val verdict = plan(listOf(ev(Type.SPEECH_START, 0L)))
        val speech = curveOf(verdict, Track.SPEECH)
        assertEquals(Segment.FADE_IN, speech.first().segment)
        assertEquals(-60f, speech.first().gainDb, 1e-3f)
        assertEquals(150L, speech[1].timestampMs)
        assertEquals(0f, speech[1].gainDb, 1e-3f)
    }

    @Test
    fun `朗读结束朗读轨淡出到地板`() {
        // 红点：轨尾没落到 -60，或淡出段类型取成恢复 / 淡入。
        val verdict = plan(listOf(ev(Type.SPEECH_START, 0L), ev(Type.SPEECH_END, 1000L)))
        val speech = curveOf(verdict, Track.SPEECH)
        assertEquals(Segment.FADE_OUT, speech.single { it.timestampMs == 1000L }.segment)
        assertEquals(-60f, speech.last().gainDb, 1e-3f)
    }

    @Test
    fun `同刻多事件不产生同轨重复时间戳关键点`() {
        // 红点：同刻两事件在同一轨上落两个同时间戳关键点。
        val verdict = plan(listOf(ev(Type.SPEECH_START, 0L), ev(Type.SFX_START, 0L)))
        Track.entries.forEach { track ->
            val stamps = curveOf(verdict, track).map { it.timestampMs }
            assertEquals(stamps.toSet().size, stamps.size)
        }
    }

    @Test
    fun `时间戳回退判不可受理`() {
        // 红点：回退序列照算，或回 null 兜底。
        val verdict = plan(listOf(ev(Type.SPEECH_START, 100L), ev(Type.SPEECH_END, 50L)))
        assertTrue(verdict is EnvelopeVerdict.Rejected)
    }

    @Test
    fun `初始增益越界判不可受理`() {
        // 红点：越界初始增益被静默夹取或照算。
        val verdict = plan(listOf(ev(Type.PAGE_SWITCH, 0L)), gains = mapOf(Track.SPEECH to 5f))
        assertTrue(verdict is EnvelopeVerdict.Rejected)
    }

    @Test
    fun `闪避参数时长为零按瞬时切档不出斜坡终点关键点`() {
        // 红点：零时长被当成负时长拒绝，或仍拉出一条斜坡。
        val params = DuckingParams(fadeInMs = 0L, fadeOutMs = 0L, recoveryMs = 0L)
        val verdict = plan(listOf(ev(Type.SPEECH_START, 0L)), params = params)
        val bg = curveOf(verdict, Track.BACKGROUND)
        assertEquals(-10.46f, bg.first().gainDb, 1e-2f)
        assertTrue(bg.none { it.segment == Segment.FADE_OUT })
    }

    @Test
    fun `闪避目标低于地板夹到地板并留痕`() {
        // 红点：低于 -60 的目标照算穿地板，或不留夹取痕迹。
        val params = DuckingParams(duckTargetDb = -80f)
        val verdict = plan(listOf(ev(Type.SPEECH_START, 0L)), params = params)
        val normal = verdict as EnvelopeVerdict.Normal
        val bg = curveOf(normal, Track.BACKGROUND)
        assertEquals(-60f, bg.first { it.gainDb <= -60f + 1e-3f }.gainDb, 1e-3f)
        assertTrue(normal.notes.any { it.contains("夹到") })
    }

    @Test
    fun `闪避目标高于天花板夹到天花板`() {
        val params = DuckingParams(duckTargetDb = 6f)
        val verdict = plan(listOf(ev(Type.SPEECH_START, 0L)), params = params)
        val bg = curveOf(verdict, Track.BACKGROUND)
        assertTrue(bg.all { it.gainDb <= 0f + 1e-3f })
    }

    @Test
    fun `闪避恢复时长为负判不可受理`() {
        // 红点：负时长被兜底成零或照算。
        val params = DuckingParams(recoveryMs = -1L)
        val verdict = plan(listOf(ev(Type.SPEECH_START, 0L)), params = params)
        assertTrue(verdict is EnvelopeVerdict.Rejected)
    }

    @Test
    fun `朗读恢复中途再次开始从当前dB续坡不跳变`() {
        // 红点：二次起压从 0dB 硬跳，或续坡起点落在闪避值 / 原值端点上。
        val events = listOf(
            ev(Type.SPEECH_START, 0L),
            ev(Type.SPEECH_END, 400L),
            ev(Type.SPEECH_START, 600L),
        )
        val verdict = plan(events)
        val bg = curveOf(verdict, Track.BACKGROUND)
        val resume = bg.single { it.timestampMs == 600L }
        assertTrue(resume.gainDb > -10.46f && resume.gainDb < 0f)
        assertEquals(Segment.FADE_OUT, resume.segment)
    }

    @Test
    fun `连续一万事件正常出包络不崩`() {
        // 红点：长序列递归爆栈 / 漏事件 / 总时长取错。
        val events = (0 until 10_000).flatMap {
            listOf(ev(Type.SPEECH_START, it.toLong()), ev(Type.SPEECH_END, it.toLong() + 1L))
        }
        val verdict = plan(events)
        val normal = verdict as EnvelopeVerdict.Normal
        // 总时长取末个关键点时刻；末次结束事件触发背景轨恢复斜坡，尾帧落在事件时刻 + 恢复时长 800ms。
        assertEquals(10_800L, normal.totalDurationMs)
    }

    @Test
    fun `退到后台全部轨道瞬时静音并留中断原因`() {
        // 红点：后台静音没落到 -60，或在播轨道中断不留痕。
        val verdict = plan(listOf(ev(Type.SPEECH_START, 0L), ev(Type.GO_BACKGROUND, 1000L, "bg")))
        val normal = verdict as EnvelopeVerdict.Normal
        Track.entries.forEach { track ->
            assertEquals(-60f, curveOf(normal, track).last().gainDb, 1e-3f)
        }
        assertTrue(normal.interrupted.any { it.reason.contains("后台") })
    }

    @Test
    fun `后台静音态后再来朗读开始不恢复增益`() {
        // 红点：后台后开始事件把轨道拉回原值。
        val verdict = plan(listOf(ev(Type.GO_BACKGROUND, 0L), ev(Type.SPEECH_START, 100L)))
        val normal = verdict as EnvelopeVerdict.Normal
        // 后台静音已给各轨（含未在播的 SPEECH）落一条地板静音帧；静音态下开始事件被忽略，
        // 未拉起任何淡入斜坡，曲线上不出现高于地板的增益。
        assertTrue(curveOf(normal, Track.SPEECH).all { it.gainDb == GainEnvelopePlanner.GAIN_FLOOR_DB })
        assertTrue(normal.ignored.any { it.type == Type.SPEECH_START })
    }

    @Test
    fun `朗读重复开始不重复出关键点并留忽略痕`() {
        // 红点：重复开始二次拉起一条淡入斜坡。
        val verdict = plan(listOf(ev(Type.SPEECH_START, 0L), ev(Type.SPEECH_START, 100L)))
        val normal = verdict as EnvelopeVerdict.Normal
        assertEquals(2, curveOf(normal, Track.SPEECH).size)
        assertTrue(normal.ignored.any { it.type == Type.SPEECH_START })
    }

    @Test
    fun `无在播朗读的结束事件不改档位`() {
        val verdict = plan(listOf(ev(Type.SPEECH_END, 0L)))
        val normal = verdict as EnvelopeVerdict.Normal
        assertTrue(curveOf(normal, Track.SPEECH).isEmpty())
        assertTrue(normal.ignored.any { it.type == Type.SPEECH_END })
    }

    @Test
    fun `页面切换留锚点且三轨曲线均不变`() {
        // 红点：页面切换压低 / 拉起背景轨。
        val verdict = plan(listOf(ev(Type.PAGE_SWITCH, 0L), ev(Type.PAGE_SWITCH, 300L)))
        val normal = verdict as EnvelopeVerdict.Normal
        assertTrue(normal.curves.values.all { it.isEmpty() })
        assertEquals(2, normal.ignored.size)
    }

    @Test
    fun `全部关键点增益落在负六十到零闭区间`() {
        // 红点：任一点 dB 穿出 [-60, 0]。
        val verdict = plan(
            listOf(
                ev(Type.SPEECH_START, 0L),
                ev(Type.SFX_START, 50L),
                ev(Type.SPEECH_END, 400L),
                ev(Type.SFX_END, 600L),
                ev(Type.GO_BACKGROUND, 800L),
            ),
        )
        val normal = verdict as EnvelopeVerdict.Normal
        normal.curves.values.flatten().forEach { kf ->
            assertTrue(kf.gainDb >= -60f - 1e-3f && kf.gainDb <= 0f + 1e-3f)
        }
    }

    @Test
    fun `各轨关键点时间严格非递减`() {
        // 红点：同轨出现时间倒退的关键点。
        val verdict = plan(
            listOf(
                ev(Type.SPEECH_START, 0L),
                ev(Type.SFX_START, 100L),
                ev(Type.SPEECH_END, 300L),
                ev(Type.SFX_END, 500L),
            ),
        )
        val normal = verdict as EnvelopeVerdict.Normal
        normal.curves.values.forEach { list ->
            list.zipWithNext().forEach { (a, b) -> assertTrue(b.timestampMs >= a.timestampMs) }
        }
    }

    @Test
    fun `同输入两次裁决结果逐字段一致`() {
        // 红点：纯函数被时钟 / 随机量污染，两次结果漂移。
        val events = listOf(ev(Type.SPEECH_START, 0L), ev(Type.SFX_START, 80L), ev(Type.SPEECH_END, 500L))
        val first = plan(events) as EnvelopeVerdict.Normal
        val second = plan(events) as EnvelopeVerdict.Normal
        assertEquals(first.curves.toString(), second.curves.toString())
        assertEquals(first.hasCrossfade, second.hasCrossfade)
        assertEquals(first.totalDurationMs, second.totalDurationMs)
    }

    @Test
    fun `音效同轨重复触发记顶替中断留痕`() {
        // 红点：重复音效没记上一声效被顶替。
        val verdict = plan(listOf(ev(Type.SFX_START, 0L, "a"), ev(Type.SFX_START, 120L, "b")))
        val normal = verdict as EnvelopeVerdict.Normal
        assertTrue(normal.interrupted.any { it.track == Track.SFX && it.reason.contains("顶替") })
    }

    @Test
    fun `自定义闪避档位关键点时间与增益按参数落地`() {
        // 红点：自定义参数被兜底默认值覆盖，或时间窗算错。
        val params = DuckingParams(duckTargetDb = -20f, fadeInMs = 100L, fadeOutMs = 200L, recoveryMs = 400L)
        val verdict = plan(listOf(ev(Type.SPEECH_START, 0L), ev(Type.SPEECH_END, 500L)), params = params)
        val bg = curveOf(verdict, Track.BACKGROUND)
        assertEquals(-20f, bg.single { it.timestampMs == 200L }.gainDb, 1e-3f)
        assertEquals(0f, bg.single { it.timestampMs == 900L }.gainDb, 1e-3f)
    }

    @Test
    fun `无在播音效的结束事件留忽略痕`() {
        val verdict = plan(listOf(ev(Type.SFX_END, 0L)))
        val normal = verdict as EnvelopeVerdict.Normal
        assertTrue(curveOf(normal, Track.SFX).isEmpty())
        assertTrue(normal.ignored.any { it.type == Type.SFX_END })
    }

    @Test
    fun `音效结束与朗读结束叠加背景不提前恢复`() {
        // 红点：双源在播时任一结束就把背景拉回原值（恢复闸应看闪避源清零）。
        val verdict = plan(
            listOf(
                ev(Type.SPEECH_START, 0L),
                ev(Type.SFX_START, 0L),
                ev(Type.SPEECH_END, 300L),
            ),
        )
        val bg = curveOf(verdict, Track.BACKGROUND)
        assertTrue(bg.none { it.segment == Segment.RECOVERY })
    }
}
