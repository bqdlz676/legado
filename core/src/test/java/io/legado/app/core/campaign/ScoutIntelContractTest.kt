package io.legado.app.core.campaign

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * 斥候情报合成契约单测（纯 JVM，不依赖 Android / Compose 运行时）。
 * 口径：多路一致 → Judged 且置信随路数提升；字段分歧 → Conflicted 带区间与矛盾点；
 * 权重整体过低 → Unreliable；空表 / 兵力负 / 方位越界 / 可信度越界 / 时间戳倒序 → InsufficientData。
 */
class ScoutIntelContractTest {

    /** 参考时间戳（毫秒，0 基）；陈旧情报按早于本值若干日构造。 */
    private val now: Long = 1_700_000_000_000L

    /** 一日毫秒数，与主源码 Contract.DAY_MS 同口径，供陈旧用例构造时间差。 */
    private val dayMs: Long = 86_400_000L

    /** 情报构造器：默认老兵档 3、距敌 5 公里、晴、斥候亲探、新报、兵 300、方位 90°、进逼、自陈 0.9。 */
    private fun intel(
        id: String = "i1",
        scoutId: String = "s1",
        experience: Int = 3,
        distanceKm: Double = 5.0,
        visibility: ScoutIntelContract.Visibility = ScoutIntelContract.Visibility.CLEAR,
        source: ScoutIntelContract.IntelSource = ScoutIntelContract.IntelSource.SCOUT,
        reportedAt: Long = now,
        strength: Double = 300.0,
        bearingDeg: Double = 90.0,
        movement: ScoutIntelContract.EnemyMovement = ScoutIntelContract.EnemyMovement.ADVANCE,
        credibility: Double = 0.9,
    ) = ScoutIntelContract.ScoutIntel(
        intelId = id, scoutId = scoutId, scoutExperience = experience, distanceKm = distanceKm,
        visibility = visibility, source = source, reportedAt = reportedAt, strength = strength,
        bearingDeg = bearingDeg, movement = movement, selfCredibility = credibility,
    )

    /** 请求构造器：粮道方位默认 90°，与默认情报方位相合；背离用例另传。 */
    private fun request(
        intel: List<ScoutIntelContract.ScoutIntel>,
        grainDeg: Double = 90.0,
        now: Long = this.now,
    ) = ScoutIntelContract.ScoutIntelRequest(armyId = "a1", grainRouteDirectionDeg = grainDeg, now = now, intel = intel)

    /** 取合成快照：InsufficientData 不带快照，直接判失败，避免把边界态当结论读。 */
    private fun snapshot(outcome: ScoutIntelContract.ScoutIntelOutcome): ScoutIntelContract.SynthesizedIntel {
        when (outcome) {
            is ScoutIntelContract.ScoutIntelOutcome.Judged -> return outcome.intel
            is ScoutIntelContract.ScoutIntelOutcome.Conflicted -> return outcome.intel
            is ScoutIntelContract.ScoutIntelOutcome.Unreliable -> return outcome.intel
            is ScoutIntelContract.ScoutIntelOutcome.InsufficientData -> {
                fail("应带合成快照，实得 InsufficientData：${outcome.reason}")
                error("不可达")
            }
        }
    }

    /** 取整体置信：仅 Judged 态携带显式置信；其余态直接判失败。 */
    private fun judgedConfidence(outcome: ScoutIntelContract.ScoutIntelOutcome): Double {
        when (outcome) {
            is ScoutIntelContract.ScoutIntelOutcome.Judged -> return outcome.confidence
            else -> {
                fail("应落 Judged，实得：${outcome::class.simpleName}")
                error("不可达")
            }
        }
    }

    @Test
    fun `single scout intel yields judged conclusion`() {
        val outcome = ScoutIntelContract.Contract.judge(request(listOf(intel())))
        assertTrue("单路可靠情报应落 Judged", outcome is ScoutIntelContract.ScoutIntelOutcome.Judged)
        val judged = outcome as ScoutIntelContract.ScoutIntelOutcome.Judged
        assertTrue("置信应在 (0,1]", judged.confidence > 0.0 && judged.confidence <= 1.0)
        assertEquals(ScoutIntelContract.EnemyMovement.ADVANCE, judged.intel.candidates.first().movement)
    }

    @Test
    fun `two consistent reports raise confidence over single`() {
        val single = ScoutIntelContract.Contract.judge(request(listOf(intel(id = "i1"))))
        val pair = ScoutIntelContract.Contract.judge(
            request(listOf(intel(id = "i1"), intel(id = "i2", scoutId = "s2"))),
        )
        assertTrue("两路一致应落 Judged", pair is ScoutIntelContract.ScoutIntelOutcome.Judged)
        assertTrue("两路一致置信应高于单路", judgedConfidence(pair) > judgedConfidence(single))
    }

    @Test
    fun `conflicting strengths yield strength interval`() {
        val outcome = ScoutIntelContract.Contract.judge(
            request(listOf(intel(id = "i1", strength = 200.0), intel(id = "i2", scoutId = "s2", strength = 500.0))),
        )
        assertTrue("兵力分歧应落 Conflicted", outcome is ScoutIntelContract.ScoutIntelOutcome.Conflicted)
        val snap = snapshot(outcome)
        assertTrue("区间下限应低于上限", snap.strength.lower < snap.strength.upper)
        assertTrue("区间应覆盖两路兵力", snap.strength.lower <= 200.0 && snap.strength.upper >= 500.0)
    }

    @Test
    fun `contradiction point is annotated by field`() {
        val outcome = ScoutIntelContract.Contract.judge(
            request(listOf(intel(id = "i1", strength = 200.0), intel(id = "i2", scoutId = "s2", strength = 500.0))),
        )
        val conflicted = outcome as ScoutIntelContract.ScoutIntelOutcome.Conflicted
        assertTrue("矛盾点应标注兵力字段", conflicted.contradictions.any { it.contains("兵力") })
        assertTrue("矛盾理由非空", conflicted.reason.isNotBlank())
    }

    @Test
    fun `stale report loses weight versus fresh report`() {
        val fresh = ScoutIntelContract.Contract.judge(request(listOf(intel(id = "i1", reportedAt = now))))
        val stale = ScoutIntelContract.Contract.judge(request(listOf(intel(id = "i1", reportedAt = now - 3 * dayMs))))
        assertTrue("陈旧情报仍应可合成（不静默丢弃）", stale is ScoutIntelContract.ScoutIntelOutcome.Judged)
        assertTrue("新报置信应高于陈旧回报", judgedConfidence(fresh) > judgedConfidence(stale))
    }

    @Test
    fun `veteran scout outweights rookie`() {
        val veteran = ScoutIntelContract.Contract.judge(request(listOf(intel(id = "i1", experience = 5))))
        val rookie = ScoutIntelContract.Contract.judge(request(listOf(intel(id = "i1", experience = 0))))
        assertTrue("老将档置信应高于新兵档", judgedConfidence(veteran) > judgedConfidence(rookie))
    }

    @Test
    fun `direct scout source outweights villager rumor`() {
        val scout = ScoutIntelContract.Contract.judge(request(listOf(intel(id = "i1", source = ScoutIntelContract.IntelSource.SCOUT))))
        val villager = ScoutIntelContract.Contract.judge(request(listOf(intel(id = "i1", source = ScoutIntelContract.IntelSource.VILLAGER))))
        assertTrue("斥候亲探置信应高于乡民传闻", judgedConfidence(scout) > judgedConfidence(villager))
    }

    @Test
    fun `foggy visibility discounts report weight`() {
        val clear = ScoutIntelContract.Contract.judge(request(listOf(intel(id = "i1", visibility = ScoutIntelContract.Visibility.CLEAR))))
        val foggy = ScoutIntelContract.Contract.judge(request(listOf(intel(id = "i1", visibility = ScoutIntelContract.Visibility.FOGGY))))
        assertTrue("晴天能见度置信应高于雾天", judgedConfidence(clear) > judgedConfidence(foggy))
    }

    @Test
    fun `bearing away from grain route raises feint suspicion`() {
        val aligned = ScoutIntelContract.Contract.judge(request(listOf(intel(id = "i1", bearingDeg = 90.0)), grainDeg = 90.0))
        val away = ScoutIntelContract.Contract.judge(request(listOf(intel(id = "i1", bearingDeg = 270.0)), grainDeg = 90.0))
        assertTrue("背离粮道方位嫌疑应高于相合方位", snapshot(away).feintSuspicion > snapshot(aligned).feintSuspicion)
        assertTrue("背离嫌疑应在 [0,1]", snapshot(away).feintSuspicion in 0.0..1.0)
    }

    @Test
    fun `movement candidate prefers majority report`() {
        val outcome = ScoutIntelContract.Contract.judge(
            request(
                listOf(
                    intel(id = "i1", movement = ScoutIntelContract.EnemyMovement.ADVANCE),
                    intel(id = "i2", scoutId = "s2", movement = ScoutIntelContract.EnemyMovement.ADVANCE),
                    intel(id = "i3", scoutId = "s3", movement = ScoutIntelContract.EnemyMovement.FLANK),
                ),
            ),
        )
        val candidates = snapshot(outcome).candidates
        assertEquals(ScoutIntelContract.EnemyMovement.ADVANCE, candidates.first().movement)
        assertTrue("首候选置信应不低于次候选", candidates.first().confidence >= candidates.last().confidence)
    }

    @Test
    fun `low quality intel recommends further recon`() {
        val weak = intel(
            id = "i1", experience = 0, distanceKm = 30.0, visibility = ScoutIntelContract.Visibility.FOGGY,
            source = ScoutIntelContract.IntelSource.VILLAGER, reportedAt = now - 4 * dayMs, credibility = 0.25,
        )
        assertTrue("低质情报应建议再探", snapshot(ScoutIntelContract.Contract.judge(request(listOf(weak)))).recommendRecon)
    }

    @Test
    fun `empty intel list is rejected as insufficient data`() {
        val outcome = ScoutIntelContract.Contract.judge(request(emptyList()))
        assertTrue("空情报表应落 InsufficientData", outcome is ScoutIntelContract.ScoutIntelOutcome.InsufficientData)
        assertTrue("理由应点明情报为空", (outcome as ScoutIntelContract.ScoutIntelOutcome.InsufficientData).reason.contains("空"))
    }

    @Test
    fun `negative strength is rejected`() {
        val outcome = ScoutIntelContract.Contract.judge(request(listOf(intel(strength = -50.0))))
        assertTrue("兵力为负应落 InsufficientData", outcome is ScoutIntelContract.ScoutIntelOutcome.InsufficientData)
    }

    @Test
    fun `bearing out of range is rejected`() {
        val outcome = ScoutIntelContract.Contract.judge(request(listOf(intel(bearingDeg = 370.0))))
        assertTrue("方位越界应落 InsufficientData", outcome is ScoutIntelContract.ScoutIntelOutcome.InsufficientData)
    }

    @Test
    fun `credibility out of range is rejected`() {
        val outcome = ScoutIntelContract.Contract.judge(request(listOf(intel(credibility = 1.5))))
        assertTrue("可信度越界应落 InsufficientData", outcome is ScoutIntelContract.ScoutIntelOutcome.InsufficientData)
    }

    @Test
    fun `future timestamp is rejected as reversed order`() {
        val outcome = ScoutIntelContract.Contract.judge(request(listOf(intel(reportedAt = now + dayMs))))
        assertTrue("未来时间戳应落 InsufficientData", outcome is ScoutIntelContract.ScoutIntelOutcome.InsufficientData)
        assertTrue("理由应点明时间戳倒序", (outcome as ScoutIntelContract.ScoutIntelOutcome.InsufficientData).reason.contains("倒序"))
    }

    @Test
    fun `same input produces deterministic conclusion`() {
        val list = listOf(
            intel(id = "i1"),
            intel(id = "i2", scoutId = "s2", strength = 310.0, bearingDeg = 95.0),
        )
        val first = ScoutIntelContract.Contract.judge(request(list))
        val second = ScoutIntelContract.Contract.judge(request(list))
        assertEquals(judgedConfidence(first), judgedConfidence(second), 1e-9)
        assertEquals(snapshot(first).weightedMeanStrength, snapshot(second).weightedMeanStrength, 1e-9)
    }

    @Test
    fun `all weak reports fall back to unreliable state`() {
        val weak = { id: String, scoutId: String, offset: Int ->
            intel(
                id = id, scoutId = scoutId, experience = 0, distanceKm = 30.0,
                visibility = ScoutIntelContract.Visibility.NIGHT, source = ScoutIntelContract.IntelSource.VILLAGER,
                reportedAt = now - (4 + offset) * dayMs, credibility = 0.2,
            )
        }
        val outcome = ScoutIntelContract.Contract.judge(
            request(listOf(weak("i1", "s1", 0), weak("i2", "s2", 1), weak("i3", "s3", 2))),
        )
        assertTrue("三路低质情报应落 Unreliable", outcome is ScoutIntelContract.ScoutIntelOutcome.Unreliable)
        assertTrue("不可靠理由非空", (outcome as ScoutIntelContract.ScoutIntelOutcome.Unreliable).reason.isNotBlank())
    }
}
