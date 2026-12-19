package io.legado.app.ui.map.crossing.shell

import io.legado.app.ui.map.crossing.model.ArmyType
import io.legado.app.ui.map.crossing.model.BattleStatus
import io.legado.app.ui.map.crossing.model.Cell
import io.legado.app.ui.map.crossing.model.CorpsView
import io.legado.app.ui.map.crossing.model.EventAttribution
import io.legado.app.ui.map.crossing.model.EventEntry
import io.legado.app.ui.map.crossing.model.FactionRole
import io.legado.app.ui.map.crossing.model.Intent
import io.legado.app.ui.map.crossing.model.Morale
import io.legado.app.ui.map.crossing.model.SideDef
import io.legado.app.ui.map.crossing.model.TurnSnapshot
import io.legado.app.ui.map.crossing.engine.DiplomacySystem
import io.legado.app.ui.map.crossing.engine.FireAttackOutcome
import io.legado.app.ui.map.crossing.engine.FireAttackRule
import io.legado.app.ui.map.crossing.engine.ScoutIntel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * GOTY-46 军令面板壳层纯函数单测（纯 JVM，不启 Compose 运行时）。
 *
 * 把守口径：
 * 1. 火攻候选只收存活、已观测、非己方军；己方军、盲区敌军、阵亡军不进候选。
 * 2. 外交候选排除己方；盟约 / 未结盟标记按盟友视图判定。
 * 3. 侦察执行军取己方存活军，探测目标取存活非己方军；null 快照与空军队回落空表不抛。
 * 4. 四类回执文案对 null / 未探明 / 已探明 / 暴露与否 / 空白入参都给非空兜底句，且不含禁词。
 */
class CommandPanelWireTest {

    private val sides = listOf(
        SideDef("A", "己方", null),
        SideDef("B", "敌方", null),
        SideDef("C", "中立", null),
    )

    private fun view(
        id: String,
        sideId: String = "A",
        name: String = id,
        alive: Boolean = true,
        observed: Boolean = true,
    ): CorpsView = CorpsView(
        id = id,
        name = name,
        sideId = sideId,
        role = FactionRole.OWN,
        type = ArmyType.REGULAR,
        strength = 100.0,
        fatigue = 0.0,
        morale = Morale.STEADY,
        intent = Intent.HOLD,
        lat = 28.0,
        lng = 105.0,
        targetLat = null,
        targetLng = null,
        alive = alive,
        surrendered = false,
        route = emptyList(),
        observed = observed,
    )

    private fun snap(corps: List<CorpsView>): TurnSnapshot = TurnSnapshot(
        turn = 1,
        elapsedDays = 1,
        status = BattleStatus.ONGOING,
        winnerSide = "A",
        corps = corps,
        events = emptyList(),
    )

    /** ① 火攻候选：排除己方军、未观测盲区敌军、阵亡军；只留存活已观测的非己方军并带阵营名。 */
    @Test
    fun `火攻目标排除己方 盲区敌军与阵亡军`() {
        val snapshot = snap(
            listOf(
                view("own", sideId = "A", name = "己方军"),
                view("enemy", sideId = "B", name = "敌方军"),
                view("blind", sideId = "C", name = "盲区军", observed = false),
                view("dead", sideId = "B", name = "阵亡军", alive = false),
            ),
        )

        val targets = CommandPanelWire.fireTargets(snapshot, ownSideId = "A", sides = sides)

        assertEquals(1, targets.size)
        val target = targets.single()
        assertEquals("enemy", target.id)
        assertEquals("敌方军", target.name)
        assertEquals("B", target.sideId)
        assertEquals("敌方", target.sideName)
    }

    /** ② 外交候选：排除己方；盟友视图内标盟约，其余标未结盟。 */
    @Test
    fun `外交选项排除己方 按盟友视图判盟约未结盟`() {
        val options = CommandPanelWire.diplomacyOptions(
            sides = sides,
            ownSideId = "A",
            alliedSideIds = setOf("B"),
        )

        assertEquals(2, options.size)
        val enemy = options.single { it.sideId == "B" }
        assertTrue(enemy.allied)
        assertEquals("敌方", enemy.sideName)
        val neutral = options.single { it.sideId == "C" }
        assertFalse(neutral.allied)
        assertEquals("中立", neutral.sideName)
        assertTrue(options.none { it.sideId == "A" })
    }

    /** ③ 侦察执行军只取己方存活军；探测目标取存活非己方军。 */
    @Test
    fun `侦察执行军取己方存活军 探测目标取存活非己方军`() {
        val snapshot = snap(
            listOf(
                view("own", sideId = "A", name = "己方军"),
                view("own-dead", sideId = "A", name = "己方溃军", alive = false),
                view("enemy", sideId = "B", name = "敌方军"),
                view("neutral", sideId = "C", name = "中立军"),
            ),
        )

        val scouts = CommandPanelWire.scoutCorps(snapshot, ownSideId = "A")
        val targets = CommandPanelWire.probeTargets(snapshot, ownSideId = "A", sides = sides)

        assertEquals(1, scouts.size)
        assertEquals("own", scouts.single().id)
        assertEquals(2, targets.size)
        assertTrue(targets.any { it.id == "enemy" })
        assertTrue(targets.any { it.id == "neutral" })
    }

    /** ④ null 快照 / 空军队：三类候选集回落空表，不抛异常。 */
    @Test
    fun `null 快照与空军队 候选集回落空表`() {
        val nullSnapshot: TurnSnapshot? = null
        assertTrue(CommandPanelWire.fireTargets(nullSnapshot, "A", sides).isEmpty())
        assertTrue(CommandPanelWire.diplomacyOptions(null, "A", null).isEmpty())
        assertTrue(CommandPanelWire.scoutCorps(nullSnapshot, "A").isEmpty())
        assertTrue(CommandPanelWire.probeTargets(nullSnapshot, "A", null).isEmpty())

        val empty = snap(emptyList())
        assertTrue(CommandPanelWire.fireTargets(empty, "A", sides).isEmpty())
        assertTrue(CommandPanelWire.scoutCorps(empty, "A").isEmpty())
        assertTrue(CommandPanelWire.probeTargets(empty, "A", sides).isEmpty())
    }

    /** ⑤ 火攻回执：null 给缺失兜底句；非空带裁决档位与折损刻度；备注空白不拼空句。 */
    @Test
    fun `火攻回执 null 兜底与非空刻度`() {
        val missing = CommandPanelWire.fireOutcomeText(null)
        assertTrue(missing.isNotBlank())
        assertTrue(missing.contains("不在军册"))

        val spread = FireAttackOutcome(
            rule = FireAttackRule.SPREAD,
            damageFrac = 0.3,
            moraleDrops = true,
            note = "",
        )
        val text = CommandPanelWire.fireOutcomeText(spread)
        assertTrue(text.contains(FireAttackRule.SPREAD.label))
        assertTrue(text.contains("30.0%"))
        assertTrue(text.contains("士气降一级"))
    }

    /** ⑥ 外交回执：null 兜底；有条目取条目文案；条目空白时按转移与事件理由组合。 */
    @Test
    fun `外交回执 null 兜底 条目优先 空条目组合`() {
        val missing = CommandPanelWire.diplomacyOutcomeText(null)
        assertTrue(missing.isNotBlank())
        assertTrue(missing.contains("未生效"))

        val withEntry = DiplomacySystem.DiplomacyOutcome(
            state = DiplomacySystem.empty(),
            events = emptyList(),
            entries = listOf(EventEntry(EventAttribution.NEUTRAL, "双方缔结盟约")),
            changed = true,
        )
        assertEquals("双方缔结盟约", CommandPanelWire.diplomacyOutcomeText(withEntry))

        val rejected = DiplomacySystem.DiplomacyOutcome(
            state = DiplomacySystem.empty(),
            events = emptyList(),
            entries = listOf(EventEntry(EventAttribution.NEUTRAL, "  ")),
            changed = false,
        )
        val rejectedText = CommandPanelWire.diplomacyOutcomeText(rejected)
        assertTrue(rejectedText.isNotBlank())
        assertTrue(rejectedText.contains("关系未转移"))
    }

    /** ⑦ 探测回执：null 军册兜底；未探明附视野格数；已探明带格距一位小数。 */
    @Test
    fun `探测回执 null 未探明 已探明 三态兜底`() {
        val missing = CommandPanelWire.contactText(null, null)
        assertTrue(missing.isNotBlank())
        assertTrue(missing.contains("不在军册"))

        val notDetected = CommandPanelWire.contactText(ScoutIntel.ScoutContact.NotDetected, radiusCells = 4)
        assertTrue(notDetected.contains("未探明"))
        assertTrue(notDetected.contains("4 格"))

        val detected = CommandPanelWire.contactText(
            ScoutIntel.ScoutContact.Detected(Cell(col = 3, row = 5), distanceCells = 3.0),
            radiusCells = 6,
        )
        assertTrue(detected.contains("已探明"))
        assertTrue(detected.contains("3.0 格"))
    }

    /** ⑧ 侦察代价回执：null 兜底；暴露 / 未暴露分别落事实刻度；强度越界钳档。 */
    @Test
    fun `侦察代价回执 null 暴露与否 钳档兜底`() {
        val missing = CommandPanelWire.costText(null, intensity = 2)
        assertTrue(missing.isNotBlank())
        assertTrue(missing.contains("不在军册"))

        val exposed = ScoutIntel.ScoutCost(fatigueAdded = 0.5, resultingFatigue = 10.0, exposed = true)
        val exposedText = CommandPanelWire.costText(exposed, intensity = 2)
        assertTrue(exposedText.contains("强度 2"))
        assertTrue(exposedText.contains("疲劳 +0.5"))
        assertTrue(exposedText.contains("残余疲劳 10.0"))
        assertTrue(exposedText.contains("阵位暴露"))

        val hidden = ScoutIntel.ScoutCost(fatigueAdded = 1.0, resultingFatigue = 4.0, exposed = false)
        val hiddenText = CommandPanelWire.costText(hidden, intensity = 9)
        assertTrue(hiddenText.contains("强度 3"))
        assertTrue(hiddenText.contains("阵位未暴露"))
    }

    /** ⑨ 全部回执文案不含禁词（必胜 / 命运 / 奇迹 / 加油 / 必将 / 宿命 / 天意）。 */
    @Test
    fun `回执文案不含禁词`() {
        val banned = listOf("必胜", "命运", "奇迹", "加油", "必将", "宿命", "天意")
        val samples = listOf(
            CommandPanelWire.fireOutcomeText(null),
            CommandPanelWire.fireOutcomeText(
                FireAttackOutcome(FireAttackRule.BACKFIRE, 0.1, false, "风势反噬"),
            ),
            CommandPanelWire.diplomacyOutcomeText(null),
            CommandPanelWire.diplomacyOutcomeText(
                DiplomacySystem.DiplomacyOutcome(
                    state = DiplomacySystem.empty(),
                    events = emptyList(),
                    entries = listOf(EventEntry(EventAttribution.NEUTRAL, "关系转移")),
                    changed = true,
                ),
            ),
            CommandPanelWire.contactText(null, null),
            CommandPanelWire.contactText(ScoutIntel.ScoutContact.NotDetected, 3),
            CommandPanelWire.contactText(
                ScoutIntel.ScoutContact.Detected(Cell(1, 2), 2.5),
                5,
            ),
            CommandPanelWire.costText(null, 1),
            CommandPanelWire.costText(ScoutIntel.ScoutCost(0.5, 8.0, true), 3),
        )
        for (sample in samples) {
            assertTrue(sample.isNotBlank())
            for (word in banned) {
                assertFalse("回执文案命中禁词 $word：$sample", sample.contains(word))
            }
        }
    }
}
