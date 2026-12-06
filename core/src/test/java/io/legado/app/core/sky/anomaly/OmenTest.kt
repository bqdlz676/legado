package io.legado.app.core.sky.anomaly

import io.legado.app.core.sky.anomaly.omen.OmenLevel
import io.legado.app.core.sky.anomaly.omen.OmenOracle
import io.legado.app.core.sky.anomaly.omen.OmenProfileRecorder
import io.legado.app.core.sky.anomaly.omen.OmenRules
import io.legado.app.core.sky.anomaly.omen.OmenWitness
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 异象判定单测（批号 W617 · 纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件口径：全缺落无记录兜底、整数加权、阈值定级、规则留痕有序、
 * 越界入参先夹回；同输入重复归约结果逐字一致（确定性可复现）。
 */
class OmenTest {

    @Test
    fun `全缺记录落无记录兜底短句`() {
        // 红点：空记录进入打分链路，等级 / 留痕 / 兜底文案断言会红。
        val outcome = OmenRules.evaluate(OmenWitness.Empty)
        assertEquals(OmenLevel.NO_RECORD, outcome.level)
        assertEquals(0, outcome.score)
        assertTrue(outcome.trace.isEmpty())
        val reading = OmenOracle.oracle(OmenWitness.Empty)
        assertEquals("暂无星象记录", reading.phrase)
    }

    @Test
    fun `单流星记小异一分`() {
        // 红点：流星分档门槛错位，分数 / 等级断言会红。
        val witness = OmenWitness.Empty.copy(meteorCount = 1)
        val outcome = OmenRules.evaluate(witness)
        assertEquals(1, outcome.score)
        assertEquals(OmenLevel.OMEN_MINOR, outcome.level)
        assertTrue(outcome.trace.isNotEmpty())
    }

    @Test
    fun `五流星记四分大异`() {
        val witness = OmenWitness.Empty.copy(meteorCount = 5)
        val outcome = OmenRules.evaluate(witness)
        assertEquals(4, outcome.score)
        assertEquals(OmenLevel.OMEN_GRAVE, outcome.level)
    }

    @Test
    fun `彗星见加权四分`() {
        val witness = OmenWitness.Empty.copy(cometVisible = true)
        val outcome = OmenRules.evaluate(witness)
        assertEquals(4, outcome.score)
        assertEquals(OmenLevel.OMEN_GRAVE, outcome.level)
        assertTrue(outcome.trace.any { it.contains("彗星") })
    }

    @Test
    fun `日食重于月食分别加权`() {
        // 红点：交食类别分支错位，日月食分数断言会红。
        val solar = OmenRules.evaluate(OmenWitness.Empty.copy(eclipseKind = 2))
        assertEquals(4, solar.score)
        val lunar = OmenRules.evaluate(OmenWitness.Empty.copy(eclipseKind = 1))
        assertEquals(3, lunar.score)
    }

    @Test
    fun `客星现加权三分`() {
        val witness = OmenWitness.Empty.copy(novaFlash = true)
        val outcome = OmenRules.evaluate(witness)
        assertEquals(3, outcome.score)
        assertEquals(OmenLevel.OMEN_GRAVE, outcome.level)
    }

    @Test
    fun `色泽赤加黄对冲`() {
        // 红点：色泽分支串列，赤 / 黄分数断言会红。
        val red = OmenRules.evaluate(OmenWitness.Empty.copy(colorTint = "赤"))
        assertEquals(2, red.score)
        val yellow = OmenRules.evaluate(OmenWitness.Empty.copy(colorTint = "黄"))
        assertEquals(-1, yellow.score)
        assertEquals(OmenLevel.CALM, yellow.level)
    }

    @Test
    fun `三人同见佐证加一分`() {
        val witness = OmenWitness.Empty.copy(witnessCount = 3)
        val outcome = OmenRules.evaluate(witness)
        assertEquals(1, outcome.score)
        assertTrue(outcome.trace.any { it.contains("人同见") })
    }

    @Test
    fun `浓云掩星分数折半并留痕`() {
        // 红点：云掩折半支路缺失，折半后分数与留痕断言会红。
        val witness = OmenWitness.Empty.copy(cometVisible = true, cloudCover = 0.9)
        val outcome = OmenRules.evaluate(witness)
        assertEquals(2, outcome.score)
        assertTrue(outcome.trace.any { it.contains("浓云掩星") })
    }

    @Test
    fun `定级阈值单调分档`() {
        // 红点：阈值常量错位，临界分等级断言会红。
        assertEquals(OmenLevel.CALM, OmenRules.levelOf(0))
        assertEquals(OmenLevel.OMEN_MINOR, OmenRules.levelOf(1))
        assertEquals(OmenLevel.OMEN_GRAVE, OmenRules.levelOf(3))
        assertEquals(OmenLevel.OMEN_CRITICAL, OmenRules.levelOf(6))
    }

    @Test
    fun `谶语短句缀上分野宿名`() {
        // 红点：分野拼接缺失或留空残句，短句断言会红。
        val witness = OmenWitness.Empty.copy(meteorCount = 2, mansionFocus = "角宿")
        val reading = OmenOracle.oracle(witness)
        assertTrue(reading.phrase.contains("所犯在角宿"))
        assertTrue(reading.phrase.isNotEmpty())
    }

    @Test
    fun `同输入重复归约结果逐字一致`() {
        // 红点：引入随机 / 遍历序漂移，两次回执等级 / 分数 / 留痕会不一致。
        val witness = OmenWitness.Empty.copy(meteorCount = 4, cometVisible = true, colorTint = "赤")
        val first = OmenRules.evaluate(witness)
        val second = OmenRules.evaluate(witness)
        assertEquals(first.level, second.level)
        assertEquals(first.score, second.score)
        assertEquals(first.trace, second.trace)
    }

    @Test
    fun `越界入参先夹回不崩溃`() {
        // 红点：负数 / 超界值未夹取，会出现负分桶或除掩异常。
        val witness = OmenWitness.Empty.copy(
            meteorCount = -3,
            witnessCount = -2,
        )
        val outcome = OmenRules.evaluate(witness)
        assertEquals(OmenLevel.NO_RECORD, outcome.level)
        assertEquals(0, outcome.score)
    }

    @Test
    fun `画像按等级桶累计并算均值`() {
        // 红点：累加器漏等级桶或均值分子错位，快照断言会红。
        val recorder = OmenProfileRecorder()
        recorder.record(OmenRules.evaluate(OmenWitness.Empty.copy(meteorCount = 5)))
        recorder.record(OmenRules.evaluate(OmenWitness.Empty))
        recorder.record(OmenRules.evaluate(OmenWitness.Empty.copy(cometVisible = true)))
        val snapshot = recorder.snapshot()
        assertEquals(3L, snapshot.total)
        assertTrue(snapshot.perLevel.containsKey(OmenLevel.OMEN_GRAVE.label))
        assertTrue(snapshot.perLevel.containsKey(OmenLevel.NO_RECORD.label))
        assertTrue(snapshot.avgScore >= 0.0)
    }
}
