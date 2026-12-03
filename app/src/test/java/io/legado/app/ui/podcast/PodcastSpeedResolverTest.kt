package io.legado.app.ui.podcast

import io.legado.app.ui.podcast.PodcastSpeedBoundary.DURATION_MISSING
import io.legado.app.ui.podcast.PodcastSpeedBoundary.POSITION_NEGATIVE
import io.legado.app.ui.podcast.PodcastSpeedBoundary.SPEED_INVALID
import io.legado.app.ui.podcast.PodcastSpeedBoundary.SPEED_TABLE_EMPTY
import io.legado.app.ui.podcast.PodcastSpeedBoundary.STEP_OUT_OF_RANGE
import io.legado.app.ui.podcast.PodcastSpeedBoundary.SKIP_INTERVAL_EXCEEDS_DURATION
import io.legado.app.ui.podcast.PodcastSpeedBoundary.SKIP_INTERVAL_INVALID
import io.legado.app.ui.podcast.PodcastSpeedEvent.CycleDown
import io.legado.app.ui.podcast.PodcastSpeedEvent.CycleUp
import io.legado.app.ui.podcast.PodcastSpeedEvent.Settle
import io.legado.app.ui.podcast.PodcastSpeedEvent.SkipBackward
import io.legado.app.ui.podcast.PodcastSpeedEvent.SkipForward
import io.legado.app.ui.podcast.PodcastSpeedVerdict.Accepted
import io.legado.app.ui.podcast.PodcastSpeedVerdict.Clamped
import io.legado.app.ui.podcast.PodcastSpeedVerdict.Rejected
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [PodcastSpeedResolver] 速度档位与快进快退间隔判定单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：档位表校验、速度 >0 有限、时长 >0、位置非负、间隔非负且不超
 * 时长、档位步进越界拒绝、表外速度按最近档归位、位置夹回 `[0, 总时长]` 并留痕；六类边界
 * 各有封闭分支；纯函数同输入两次一致。每条用例标注「改坏哪条生产规则会让它红」。
 */
class PodcastSpeedResolverTest {

    /** 夹具：五档倍速表 0.5 / 1 / 1.5 / 2 / 3。 */
    private val speedTable = listOf<Float>(0.5f, 1f, 1.5f, 2f, 3f)

    /** 夹具：总时长 45s，当前位置 10s。 */
    private val durationMs = 45_000L
    private val positionMs = 10_000L

    private fun rejected(verdict: PodcastSpeedVerdict): Rejected = verdict as Rejected

    @Test
    fun `驻留主路径位置与档位原样受理`() {
        // 红点：驻留被当成步进改了档位或位置，字段断言会红。
        val verdict = PodcastSpeedResolver.resolve(1f, positionMs, durationMs, Settle, speedTable)
        val accepted = verdict as Accepted
        assertEquals(1f, accepted.newSpeed, 0f)
        assertEquals(positionMs, accepted.newPositionMs)
    }

    @Test
    fun `档位表为空拒绝为表空边界`() {
        // 红点：空表被静默给基准档，类型断言 / 边界码会红。
        val verdict = PodcastSpeedResolver.resolve(1f, positionMs, durationMs, Settle, emptyList())
        assertEquals(SPEED_TABLE_EMPTY, rejected(verdict).code)
    }

    @Test
    fun `速度为零拒绝为倍速非法`() {
        val verdict = PodcastSpeedResolver.resolve(0f, positionMs, durationMs, Settle, speedTable)
        assertEquals(SPEED_INVALID, rejected(verdict).code)
    }

    @Test
    fun `速度为负拒绝为倍速非法`() {
        val verdict = PodcastSpeedResolver.resolve(-0.5f, positionMs, durationMs, Settle, speedTable)
        assertEquals(SPEED_INVALID, rejected(verdict).code)
    }

    @Test
    fun `速度 NaN 拒绝为倍速非法`() {
        val verdict = PodcastSpeedResolver.resolve(Float.NaN, positionMs, durationMs, Settle, speedTable)
        assertEquals(SPEED_INVALID, rejected(verdict).code)
    }

    @Test
    fun `总时长为零拒绝为时长缺失`() {
        val verdict = PodcastSpeedResolver.resolve(1f, positionMs, 0L, Settle, speedTable)
        assertEquals(DURATION_MISSING, rejected(verdict).code)
    }

    @Test
    fun `总时长为负拒绝为时长缺失`() {
        val verdict = PodcastSpeedResolver.resolve(1f, positionMs, -1_000L, Settle, speedTable)
        assertEquals(DURATION_MISSING, rejected(verdict).code)
    }

    @Test
    fun `当前位置为负拒绝为位置非法`() {
        val verdict = PodcastSpeedResolver.resolve(1f, -1L, durationMs, Settle, speedTable)
        assertEquals(POSITION_NEGATIVE, rejected(verdict).code)
    }

    @Test
    fun `位置超总时长夹取上界并留痕原始值`() {
        // 红点：越界位置被拒绝或丢掉原始值，类型断言 / 字段断言会红。
        val verdict = PodcastSpeedResolver.resolve(1f, 50_000L, durationMs, Settle, speedTable)
        val clamped = verdict as Clamped
        assertEquals(durationMs, clamped.newPositionMs)
        assertEquals(50_000L, clamped.originalPositionMs)
        assertTrue(clamped.notes.first().contains("归位"))
    }

    @Test
    fun `升档落到表内下一档`() {
        // 红点：步进算错相邻档，newSpeed 断言会红。
        val verdict = PodcastSpeedResolver.resolve(1f, positionMs, durationMs, CycleUp, speedTable)
        val accepted = verdict as Accepted
        assertEquals(1.5f, accepted.newSpeed, 0f)
        assertEquals(positionMs, accepted.newPositionMs)
    }

    @Test
    fun `降档落到表内上一档`() {
        val verdict = PodcastSpeedResolver.resolve(1.5f, positionMs, durationMs, CycleDown, speedTable)
        val accepted = verdict as Accepted
        assertEquals(1f, accepted.newSpeed, 0f)
    }

    @Test
    fun `表尾再升档拒绝为档位越界`() {
        // 红点：表尾步进被循环回绕到表首，类型断言 / 边界码会红。
        val verdict = PodcastSpeedResolver.resolve(3f, positionMs, durationMs, CycleUp, speedTable)
        assertEquals(STEP_OUT_OF_RANGE, rejected(verdict).code)
    }

    @Test
    fun `表首再降档拒绝为档位越界`() {
        val verdict = PodcastSpeedResolver.resolve(0.5f, positionMs, durationMs, CycleDown, speedTable)
        assertEquals(STEP_OUT_OF_RANGE, rejected(verdict).code)
    }

    @Test
    fun `快进主路径位置累加间隔`() {
        // 红点：间隔未累加或串到倍速，newPositionMs 断言会红。
        val verdict = PodcastSpeedResolver.resolve(1f, positionMs, durationMs, SkipForward(10_000L), speedTable)
        val accepted = verdict as Accepted
        assertEquals(20_000L, accepted.newPositionMs)
        assertEquals(1f, accepted.newSpeed, 0f)
    }

    @Test
    fun `快退主路径位置扣减间隔`() {
        val verdict = PodcastSpeedResolver.resolve(1f, positionMs, durationMs, SkipBackward(4_000L), speedTable)
        val accepted = verdict as Accepted
        assertEquals(6_000L, accepted.newPositionMs)
    }

    @Test
    fun `快进越过时长夹取上界为总时长`() {
        // 红点：越界快进被拒绝或夹取值不是总时长，类型断言 / 字段断言会红。
        val verdict = PodcastSpeedResolver.resolve(1f, 40_000L, durationMs, SkipForward(10_000L), speedTable)
        val clamped = verdict as Clamped
        assertEquals(durationMs, clamped.newPositionMs)
        assertEquals(50_000L, clamped.originalPositionMs)
        assertTrue(clamped.notes.last().contains("上界"))
    }

    @Test
    fun `快退越过起点夹取下界为零`() {
        val verdict = PodcastSpeedResolver.resolve(1f, 2_000L, durationMs, SkipBackward(4_000L), speedTable)
        val clamped = verdict as Clamped
        assertEquals(0L, clamped.newPositionMs)
        assertEquals(-2_000L, clamped.originalPositionMs)
        assertTrue(clamped.notes.last().contains("下界"))
    }

    @Test
    fun `快进间隔为零拒绝为间隔非法`() {
        val verdict = PodcastSpeedResolver.resolve(1f, positionMs, durationMs, SkipForward(0L), speedTable)
        assertEquals(SKIP_INTERVAL_INVALID, rejected(verdict).code)
    }

    @Test
    fun `快退间隔为负拒绝为间隔非法`() {
        val verdict = PodcastSpeedResolver.resolve(1f, positionMs, durationMs, SkipBackward(-1L), speedTable)
        assertEquals(SKIP_INTERVAL_INVALID, rejected(verdict).code)
    }

    @Test
    fun `间隔大于总时长拒绝为时长小于间隔`() {
        // 红点：长间隔被夹取后放行，类型断言 / 边界码会红。
        val verdict = PodcastSpeedResolver.resolve(1f, positionMs, 5_000L, SkipForward(10_000L), speedTable)
        assertEquals(SKIP_INTERVAL_EXCEEDS_DURATION, rejected(verdict).code)
    }

    @Test
    fun `表内条目为负拒绝为倍速非法`() {
        val badTable = listOf<Float>(-1f, 1f)
        val verdict = PodcastSpeedResolver.resolve(1f, positionMs, durationMs, Settle, badTable)
        assertEquals(SPEED_INVALID, rejected(verdict).code)
    }

    @Test
    fun `表外低速按最近档归位表首`() {
        // 红点：表外速度被静默保留原值，newSpeed 断言会红。
        val verdict = PodcastSpeedResolver.resolve(0.2f, positionMs, durationMs, Settle, speedTable)
        val accepted = verdict as Accepted
        assertEquals(0.5f, accepted.newSpeed, 0f)
    }

    @Test
    fun `表外高速按最近档归位表尾`() {
        val verdict = PodcastSpeedResolver.resolve(4f, positionMs, durationMs, Settle, speedTable)
        val accepted = verdict as Accepted
        assertEquals(3f, accepted.newSpeed, 0f)
    }

    @Test
    fun `纯函数同输入两次判定逐字段一致`() {
        // 红点：内核持有可变累积态或读时钟，两次结果会漂移。
        val first = PodcastSpeedResolver.resolve(1.5f, positionMs, durationMs, SkipForward(5_000L), speedTable)
        val second = PodcastSpeedResolver.resolve(1.5f, positionMs, durationMs, SkipForward(5_000L), speedTable)
        assertEquals(first, second)
        assertFalse(first === second)
    }

    @Test
    fun `公开基准倍速常量锚定一档`() {
        assertEquals(1f, PodcastSpeedResolver.BASELINE_SPEED, 0f)
        assertTrue(PodcastSpeedResolver.BASELINE_SPEED > 0f)
    }
}
