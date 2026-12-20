package io.legado.app.ui.map.crossing.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 活栈战役装配仓库单测（纯 JVM，无 Robolectric / Android 依赖）。
 * 把守：合法 JSON 透传 title/era；空串 / 非 JSON / 根节点非对象降级且 warning 可读；
 * 空 armies 不崩并置 degraded；同一 key 重复装配互不串态。
 */
class CampaignRepositoryTest {

    private fun repository(json: String?): CampaignRepository =
        CampaignRepository(CampaignJsonSource { json })

    @Test
    fun `合法 JSON 返回控制器且 title 与 era 透传`() {
        val controller = repository(VALID_JSON).load("test-campaign")
        assertEquals("测试战役", controller.definition.title)
        assertEquals("1935", controller.definition.era)
        assertFalse(controller.definition.degraded)
    }

    @Test
    fun `空串 非 JSON 根节点非对象 均降级且 warning 可读`() {
        val cases = listOf("", "{{{broken", "[1,2,3]")
        for (raw in cases) {
            val controller = repository(raw).load("case")
            assertTrue("输入 $raw 应置 degraded", controller.definition.degraded)
            assertTrue(
                "输入 $raw 应带可读 warning",
                controller.definition.warnings.any { it.isNotBlank() },
            )
        }
    }

    @Test
    fun `空 armies 不崩并置 degraded`() {
        val controller = repository(EMPTY_ARMIES_JSON).load("empty")
        assertTrue(controller.definition.armies.isEmpty())
        assertTrue(controller.definition.degraded)
        assertTrue(controller.definition.warnings.any { it.contains("armies") })
    }

    @Test
    fun `读取层抛错记入端口诊断台账且降级不抛`() {
        val repo = CampaignRepository(CampaignJsonSource { throw IllegalStateException("disk-broken") })
        val controller = repo.load("missing")
        assertTrue(controller.definition.degraded)
        assertTrue(
            "读取异常类别应留痕进台账",
            repo.portDiagnostics().any { it.contains("IllegalStateException") },
        )
    }

    @Test
    fun `并发追加诊断台账不丢失 快照不泄内部可变引用`() {
        val repo = CampaignRepository(CampaignJsonSource { throw IllegalStateException("disk-broken") })
        val threads = 8
        val perThread = 25
        val workers = (1..threads).map {
            Thread {
                repeat(perThread) { repo.load("missing-$it") }
            }.apply { start() }
        }
        workers.forEach { it.join() }

        // 并发追加每条故障都留痕，不丢条。
        assertEquals(threads * perThread, repo.portDiagnostics().size)

        // getter 快照是独立新表：每次取都是新实例，内容与内部台账一致。
        val snapshot = repo.portDiagnostics()
        assertNotSame(snapshot, repo.portDiagnostics())
        assertEquals(snapshot, repo.portDiagnostics())
        assertEquals(threads * perThread, repo.portDiagnostics().size)
    }

    @Test
    fun `同一 key 重复装配互不串态`() {
        val repo = repository(VALID_JSON)
        val first = repo.load("test-campaign")
        val second = repo.load("test-campaign")
        assertTrue(first !== second)

        // 推进第一份回合、改其兵力；第二份的回合数与初始兵力不受影响。
        first.step()
        first.corps.first().strength = 0.0
        assertEquals(0, second.turn)
        assertTrue(second.corps.first().strength > 0.0)
    }

    private companion object {
        const val VALID_JSON = """
        {
          "id": "test",
          "title": "测试战役",
          "era": "1935",
          "terrainFocus": { "center": [105.85, 28.35], "radius": 60 },
          "duration": 20,
          "victory": { "type": "defend", "side": "red" },
          "sides": [
            { "id": "red", "name": "甲军" },
            { "id": "blue", "name": "乙军" }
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
