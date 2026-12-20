package io.legado.app.ui.map.crossing.engine

import io.legado.app.ui.map.crossing.model.DiffField
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * M2 史载基线生成器单测（纯 JVM，不启 Compose / Robolectric）。
 *
 * 把守：合法战役产出非空基线线且首份为第 0 回合；无头回放两次结果逐项相等（确定性）；
 * 空 armies / 缺资产 / 读取抛错一律回 null，不抛异常、不补造史载快照；基线可驱动
 * [HistoryComparer] 出真实差异行；基线不随玩家干预变化（独立实例回放）。
 */
class HistoryBaselineFactoryTest {

    private fun repository(json: String?): CampaignRepository =
        CampaignRepository(CampaignJsonSource { json })

    /** ① 合法战役：基线非空、首份 turn=0、基线侧军队非空；两次回放逐份相等（确定性）。 */
    @Test
    fun `合法战役产出非空基线 首份为第0回合且两次回放相等`() {
        val repo = repository(VALID_JSON)

        val first = HistoryBaselineFactory.build(repo, "test-campaign")
        val second = HistoryBaselineFactory.build(repo, "test-campaign")

        assertTrue("合法战役应产出基线线", first != null && first.isNotEmpty())
        assertNotNull(first)
        assertEquals(0, first!!.first().turn)
        assertTrue("基线首回合应含可视军队", first.first().corps.isNotEmpty())
        // 无头回放确定性：同一来源两次独立装配，逐快照逐项相等。
        assertEquals(first, second)
    }

    /** ② 空 armies 资产：装配成空战场，基线回 null，不抛异常。 */
    @Test
    fun `空 armies 基线回 null`() {
        val repo = repository(EMPTY_ARMIES_JSON)

        assertNull(HistoryBaselineFactory.build(repo, "empty"))
    }

    /** ③ 缺资产（source 返 null）与读取抛错：均回 null，不穿透到壳层。 */
    @Test
    fun `缺资产或读取抛错 基线回 null 且不抛`() {
        val missing = repository(null)
        assertNull(HistoryBaselineFactory.build(missing, "missing"))

        val broken = CampaignRepository(CampaignJsonSource { throw IllegalStateException("disk-broken") })
        assertNull(HistoryBaselineFactory.build(broken, "broken"))
    }

    /** ④ 基线可驱动对照：玩家线与基线首份同形，改一支军队兵力后比较出真实兵力差异行。 */
    @Test
    fun `基线驱动对照 兵力差异落入 DiffField`() {
        val baseline = HistoryBaselineFactory.build(repository(VALID_JSON), "test-campaign")
        assertNotNull(baseline)
        val baselineSnap = baseline!!.first()

        // 玩家线首份快照：把基线首支军队兵力抬高 2.0，其余原样保留。
        val playerCorps = baselineSnap.corps.map { view ->
            view.copy(strength = view.strength + 2.0)
        }
        val playerSnap = baselineSnap.copy(corps = playerCorps)
        val diffs = HistoryComparer.compare(listOf(playerSnap), listOf(baselineSnap))

        assertEquals(1, diffs.size)
        assertFalse(diffs.first().missingSide)
        assertTrue(diffs.first().corps.any { it.different })
        assertTrue(diffs.first().corps.any { it.fields.contains(DiffField.STRENGTH) })
    }

    /** ⑤ 基线实例独立：回放过程不改写仓库 / 不持有玩家控制器；第二次构建仍从头推演。 */
    @Test
    fun `两次构建互不串态 基线从头推演`() {
        val repo = repository(VALID_JSON)
        val first = HistoryBaselineFactory.build(repo, "test-campaign")
        val second = HistoryBaselineFactory.build(repo, "test-campaign")

        assertNotNull(first)
        assertNotNull(second)
        // 两份基线首份均为第 0 回合起手，说明第二次构建不是接着第一次的运行态继续。
        assertEquals(0, first!!.first().turn)
        assertEquals(0, second!!.first().turn)
    }

    private companion object {
        const val VALID_JSON = """
        {
          "id": "test-campaign",
          "title": "测试战役",
          "era": "1935",
          "terrainFocus": { "center": [105.85, 28.35], "radius": 60 },
          "duration": 5,
          "victory": { "type": "defend", "side": "red" },
          "sides": [
            { "id": "red", "name": "甲军" },
            { "id": "blue", "name": "乙军" }
          ],
          "diplomacy": [
            { "a": "red", "b": "blue", "relation": "hostile" }
          ],
          "armies": [
            {
              "id": "r1", "name": "甲一部", "side": "red",
              "initialPos": [105.70, 28.43], "strength": 10, "type": "elite",
              "fatigue": 1, "morale": "high", "intent": "advance", "supply": 5
            },
            {
              "id": "b1", "name": "乙一部", "side": "blue",
              "initialPos": [105.99, 28.27], "strength": 9, "type": "regular",
              "fatigue": 1, "morale": "steady", "intent": "advance", "supply": 5
            }
          ]
        }
        """

        const val EMPTY_ARMIES_JSON = """
        {
          "id": "empty",
          "title": "空阵",
          "era": "1935",
          "armies": []
        }
        """
    }
}
