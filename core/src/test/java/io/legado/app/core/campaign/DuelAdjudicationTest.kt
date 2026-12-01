package io.legado.app.core.campaign
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
/**
 * 两将对位裁决契约单测（纯 JVM，不依赖 Android / Compose 运行时）。
 * 锁定：强胜弱 / 同条件对齐弱方不能胜 / 持平判平 / 诈败 / 同归于尽 / 地形·士气·兵器·体力
 * 单项翻转 / 缺项补中位数并标记；双零武力 / 武将缺位 / 地形未登记 / 权重和 0 / 负带宽落
 * InsufficientData；同输入两次裁决一致（确定性）。
 */
class DuelAdjudicationTest {
    private fun general(
        id: String = "ga", name: String = "甲将", valor: Double? = 80.0,
        weapon: DuelAdjudicationContract.WeaponType? = DuelAdjudicationContract.WeaponType.LANCE,
        vitality: Double? = 80.0,
        morale: DefendHoldContract.MoraleGrade = DefendHoldContract.MoraleGrade.STEADY,
        feint: Boolean = false,
    ) = DuelAdjudicationContract.GeneralProfile(
        id, name, valor, weapon, vitality, morale, feint,
    )
    private fun terrain(attacker: Double = 1.0, defender: Double = 1.0) =
        DuelAdjudicationContract.TerrainModifier("plain", attacker, defender)
    private fun context(
        terrainId: String = "plain",
        register: Map<String, DuelAdjudicationContract.TerrainModifier> = mapOf("plain" to terrain()),
        peers: List<DuelAdjudicationContract.GeneralProfile> = listOf(general(), general(id = "peer-2")),
    ) = DuelAdjudicationContract.DuelContext(
        terrainId, register, DuelAdjudicationContract.DuelSide.A, peers,
    )
    private fun duel(r: DuelAdjudicationContract.DuelResult) =
        r as DuelAdjudicationContract.DuelResult.Duel
    private fun draw(r: DuelAdjudicationContract.DuelResult) =
        r as DuelAdjudicationContract.DuelResult.Draw
    private fun mutual(r: DuelAdjudicationContract.DuelResult) =
        r as DuelAdjudicationContract.DuelResult.Mutual
    private fun blocked(r: DuelAdjudicationContract.DuelResult) =
        r as DuelAdjudicationContract.DuelResult.InsufficientData
    @Test
    fun `stronger valor wins as duel with win rate interval`() {
        // 武力 100 对 40 其余对齐 → A 胜；胜率区间下界过半，区间非单点。
        val a = general(id = "gao", name = "高强", valor = 100.0)
        val b = general(id = "ruo", name = "弱手", valor = 40.0)
        val result = DuelAdjudicationContract.Contract.adjudicate(a, b, context())
        assertTrue(result is DuelAdjudicationContract.DuelResult.Duel)
        val winner = duel(result)
        assertEquals(DuelAdjudicationContract.DuelSide.A, winner.winnerSide)
        assertEquals("gao", winner.winnerId)
        assertTrue(winner.winRate.lower >= 0.5)
        assertTrue(winner.winRate.upper >= winner.winRate.lower)
        assertTrue(winner.reasons.isNotEmpty())
        assertNull(winner.feignedRetreatSideId)
    }
    @Test
    fun `weaker valor cannot win when all other conditions aligned`() {
        // 除武力外逐项相同；调换传入顺序各判一次，胜方始终是武力较高者。
        val weak = general(id = "ruo", name = "弱手", valor = 40.0)
        val strong = general(id = "gao", name = "高强", valor = 100.0)
        val first = DuelAdjudicationContract.Contract.adjudicate(weak, strong, context())
        val second = DuelAdjudicationContract.Contract.adjudicate(strong, weak, context())
        assertEquals(DuelAdjudicationContract.DuelSide.B, duel(first).winnerSide)
        assertEquals(DuelAdjudicationContract.DuelSide.A, duel(second).winnerSide)
    }
    @Test
    fun `equal profiles on neutral terrain adjudicate draw`() {
        // 全项相同、地形无偏 → 优势差为 0，判平，不硬凑胜负。
        val a = general(id = "jia", name = "甲")
        val b = general(id = "yi", name = "乙")
        val result = DuelAdjudicationContract.Contract.adjudicate(a, b, context())
        assertTrue(result is DuelAdjudicationContract.DuelResult.Draw)
        val flat = draw(result)
        assertEquals("jia", flat.sideA.generalId)
        assertEquals("yi", flat.sideB.generalId)
        assertTrue(flat.reasons.any { it.contains("平局带宽") })
    }
    @Test
    fun `planned feigned retreat within deficit band yields feint duel`() {
        // B 预定诈败，武力差 20（Δ 在诈败带宽内、超出平局带宽）→ A 胜，败方回标诈败。
        val a = general(id = "zhan", name = "战胜方", valor = 80.0)
        val b = general(id = "zha", name = "诈败方", valor = 60.0, feint = true)
        val result = DuelAdjudicationContract.Contract.adjudicate(a, b, context())
        assertTrue(result is DuelAdjudicationContract.DuelResult.Duel)
        val winner = duel(result)
        assertEquals(DuelAdjudicationContract.DuelSide.A, winner.winnerSide)
        assertEquals("zha", winner.feignedRetreatSideId)
        assertTrue(winner.reasons.any { it.contains("诈败") })
    }
    @Test
    fun `both depleted vitality yields mutual destruction`() {
        // 双方体力同时触底（≤10%）→ 同归于尽；名义胜方取优势较高者 A。
        val a = general(id = "tui-a", name = "甲残", valor = 70.0, vitality = 5.0)
        val b = general(id = "tui-b", name = "乙残", valor = 60.0, vitality = 5.0)
        val result = DuelAdjudicationContract.Contract.adjudicate(a, b, context())
        assertTrue(result is DuelAdjudicationContract.DuelResult.Mutual)
        val dead = mutual(result)
        assertEquals(DuelAdjudicationContract.DuelSide.A, dead.winnerSide)
        assertEquals("tui-a", dead.winnerId)
        assertTrue(dead.reasons.any { it.contains("同归于尽") })
    }
    @Test
    fun `terrain advantage flips winner between favorable registers`() {
        // 档案相同；攻方得地利 → A 胜，守方得地利 → B 胜。
        val terrainWeights = DuelAdjudicationContract.DuelWeights(
            0.10, 0.10, 0.10, 0.60, 0.10,
        )
        val a = general(id = "ta", name = "甲")
        val b = general(id = "tb", name = "乙")
        val attackSide = context(register = mapOf("plain" to terrain(1.0, 0.5)))
        val defenseSide = context(register = mapOf("plain" to terrain(0.5, 1.0)))
        val first = DuelAdjudicationContract.Contract.adjudicate(a, b, attackSide, terrainWeights)
        val second = DuelAdjudicationContract.Contract.adjudicate(a, b, defenseSide, terrainWeights)
        assertEquals(DuelAdjudicationContract.DuelSide.A, duel(first).winnerSide)
        assertEquals(DuelAdjudicationContract.DuelSide.B, duel(second).winnerSide)
    }
    @Test
    fun `higher morale wins when other dimensions equal`() {
        // A 高昂对 B 溃散，其余对齐 → A 胜。
        val a = general(id = "mo-a", name = "气盛", morale = DefendHoldContract.MoraleGrade.HIGH)
        val b = general(id = "mo-b", name = "气沮", morale = DefendHoldContract.MoraleGrade.BROKEN)
        val result = DuelAdjudicationContract.Contract.adjudicate(a, b, context())
        assertTrue(result is DuelAdjudicationContract.DuelResult.Duel)
        assertEquals(DuelAdjudicationContract.DuelSide.A, duel(result).winnerSide)
        assertTrue(duel(result).reasons.any { it.contains("士气") })
    }
    @Test
    fun `countering weapon wins otherwise equal`() {
        // 长兵克短兵；A 长兵对 B 短兵 → A 胜，反向方位再判为 B 胜。
        val weaponWeights = DuelAdjudicationContract.DuelWeights(
            0.075, 0.70, 0.075, 0.075, 0.075,
        )
        val lance = general(id = "lance", name = "长兵", weapon = DuelAdjudicationContract.WeaponType.LANCE)
        val blade = general(id = "blade", name = "短兵", weapon = DuelAdjudicationContract.WeaponType.BLADE)
        val first = DuelAdjudicationContract.Contract.adjudicate(lance, blade, context(), weaponWeights)
        val second = DuelAdjudicationContract.Contract.adjudicate(blade, lance, context(), weaponWeights)
        assertEquals(DuelAdjudicationContract.DuelSide.A, duel(first).winnerSide)
        assertEquals(DuelAdjudicationContract.DuelSide.B, duel(second).winnerSide)
        assertTrue(duel(first).reasons.any { it.contains("克制") })
    }
    @Test
    fun `higher vitality wins when other dimensions equal`() {
        // A 满体力对 B 残体力，其余对齐 → A 胜。
        val a = general(id = "hp-a", name = "体全", vitality = 100.0)
        val b = general(id = "hp-b", name = "体残", vitality = 40.0)
        val result = DuelAdjudicationContract.Contract.adjudicate(a, b, context())
        assertTrue(result is DuelAdjudicationContract.DuelResult.Duel)
        assertEquals(DuelAdjudicationContract.DuelSide.A, duel(result).winnerSide)
    }
    @Test
    fun `missing dimension imputed from peer median and flagged in reasons`() {
        // A 武力缺记载，参照群 70 / 80 → 中位 75 补记；B 武力 75，补位后持平判平，理由表标记补位。
        val peers = listOf(general(id = "pw", valor = 70.0), general(id = "ps", valor = 80.0))
        val a = general(id = "miss", name = "缺武者", valor = null)
        val b = general(id = "have", name = "有武者", valor = 75.0)
        val result = DuelAdjudicationContract.Contract.adjudicate(a, b, context(peers = peers))
        assertTrue(result !is DuelAdjudicationContract.DuelResult.InsufficientData)
        assertTrue(draw(result).reasons.any { it.contains("武力") && it.contains("补记") })
    }
    @Test
    fun `both valor zero rejected as insufficient data`() {
        // 双方武力同为 0，无可比对基准，显式拒绝。
        val a = general(id = "za", name = "甲零", valor = 0.0)
        val b = general(id = "zb", name = "乙零", valor = 0.0)
        val result = DuelAdjudicationContract.Contract.adjudicate(a, b, context())
        assertTrue(result is DuelAdjudicationContract.DuelResult.InsufficientData)
        assertTrue(blocked(result).reason.contains("武力同为 0"))
    }
    @Test
    fun `unregistered terrain rejected as insufficient data`() {
        // 地形不在登记册 → 数据不足，不按「无地形影响」兜底。
        val a = general(id = "ta", name = "甲")
        val b = general(id = "tb", name = "乙")
        val result = DuelAdjudicationContract.Contract.adjudicate(
            a, b, context(terrainId = "marsh", register = emptyMap()),
        )
        assertTrue(result is DuelAdjudicationContract.DuelResult.InsufficientData)
        assertTrue(blocked(result).reason.contains("未在地形登记册中登记"))
    }
    @Test
    fun `zero weight sum rejected as insufficient data`() {
        // 五项权重全 0，权重和 ≤ 0，无法加权，显式拒绝。
        val zeroWeights = DuelAdjudicationContract.DuelWeights(0.0, 0.0, 0.0, 0.0, 0.0)
        val a = general(id = "wa", name = "甲")
        val b = general(id = "wb", name = "乙")
        val result = DuelAdjudicationContract.Contract.adjudicate(a, b, context(), zeroWeights)
        assertTrue(result is DuelAdjudicationContract.DuelResult.InsufficientData)
        assertTrue(blocked(result).reason.contains("权重和"))
    }
    @Test
    fun `negative draw bandwidth rejected as insufficient data`() {
        // 平局带宽为负，非负区间半径无口径可解释，显式拒绝。
        val a = general(id = "ba", name = "甲")
        val b = general(id = "bb", name = "乙")
        val result = DuelAdjudicationContract.Contract.adjudicate(
            a, b, context(), drawBandwidth = -0.01,
        )
        assertTrue(result is DuelAdjudicationContract.DuelResult.InsufficientData)
        assertTrue(blocked(result).reason.contains("平局阈值带宽为负"))
    }
    @Test
    fun `missing general profile rejected as insufficient data`() {
        // 任一侧档案为 null，不按「空手上阵」兜底，直接落数据不足。
        val b = general(id = "only", name = "独将")
        val result = DuelAdjudicationContract.Contract.adjudicate(null, b, context())
        assertTrue(result is DuelAdjudicationContract.DuelResult.InsufficientData)
        assertTrue(blocked(result).reason.contains("档案缺失"))
    }
    @Test
    fun `same input twice yields identical result`() {
        // 确定性闸：同输入两次裁决 sealed 结论逐项相等，理由表顺序固定不随遍历序漂移。
        val a = general(id = "da", name = "甲", valor = 88.0)
        val b = general(id = "db", name = "乙", valor = 66.0)
        val first = DuelAdjudicationContract.Contract.adjudicate(a, b, context())
        val second = DuelAdjudicationContract.Contract.adjudicate(a, b, context())
        assertEquals(first, second)
    }
}
