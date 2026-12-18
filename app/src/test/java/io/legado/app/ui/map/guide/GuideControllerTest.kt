package io.legado.app.ui.map.guide

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 引导状态机 + 资源解析单测（MAP-GUIDE-01）。
 *
 * 纯 JVM，无 Android 依赖；覆盖首次出现一次、跳过 / 完成抑制、主动重看、复位、
 * 资源缺失不阻断、坏状态 / 未知枚举回落、空步骤、持久化往返、读存储异常兜底。
 */
class GuideControllerTest {

    /** 内存 fake 持久化：可注入坏值、可模拟读流异常，不碰平台存储。 */
    private class FakeStore(var raw: String? = null) : GuideStateStore {
        var cleared = false
        var loadThrows = false

        override fun loadRaw(): String? {
            if (loadThrows) throw IllegalStateException("store read boom")
            return raw
        }

        override fun saveRaw(raw: String) {
            this.raw = raw
        }

        override fun clear() {
            cleared = true
            raw = null
        }
    }

    /** 内存 fake 资源源：喂脚本 JSON 串，null 模拟资源缺失。 */
    private class FakeSource(private val raw: String?) : GuideResourceSource {
        override fun readScriptJson(): String? = raw
    }

    private fun controller(store: FakeStore = FakeStore()) = GuideController(store)

    @Test
    fun `首次运行允许自动展示一次`() {
        val c = controller()
        assertTrue(c.shouldAutoShow())
        assertTrue(c.enterAutomatically())
        assertEquals(GuideLifecycle.Showing, c.record().lifecycle)
    }

    @Test
    fun `跳过之后不再自动出现`() {
        val c = controller()
        c.enterAutomatically()
        c.skip()

        assertEquals(GuideLifecycle.Skipped, c.record().lifecycle)
        assertFalse(c.shouldAutoShow())
        assertFalse(c.enterAutomatically())
    }

    @Test
    fun `走完引导之后不再自动出现`() {
        val c = controller()
        c.complete()

        assertEquals(GuideLifecycle.Completed, c.record().lifecycle)
        assertFalse(c.shouldAutoShow())
        assertFalse(c.enterAutomatically())
    }

    @Test
    fun `跳过后主动重看仍可进入`() {
        val c = controller()
        c.skip()

        val prior = c.enterManually()
        assertEquals(GuideLifecycle.Skipped, prior)
        assertEquals(GuideLifecycle.Showing, c.record().lifecycle)

        c.closeManually(prior)
        assertEquals(GuideLifecycle.Skipped, c.record().lifecycle)
        assertFalse(c.shouldAutoShow())
    }

    @Test
    fun `完成后主动重看仍可进入`() {
        val c = controller()
        c.complete()

        val prior = c.enterManually()
        assertEquals(GuideLifecycle.Completed, prior)

        c.closeManually(prior)
        assertEquals(GuideLifecycle.Completed, c.record().lifecycle)
        assertFalse(c.shouldAutoShow())
    }

    @Test
    fun `复位后回到未展示状态`() {
        val store = FakeStore()
        val c = controller(store)
        c.skip()
        assertFalse(store.cleared)

        c.reset()
        assertTrue(store.cleared)
        assertEquals(GuideLifecycle.NotShown, c.record().lifecycle)
        assertTrue(c.shouldAutoShow())
    }

    @Test
    fun `资源缺失不阻断进入地图`() {
        val repo = GuideRepository(FakeSource(null))
        val outcome = repo.load()

        assertEquals(GuideResourceOutcome.Missing, outcome)
        // 状态判定不被资源缺失拖垮：宿主据此决定不挂载叠加层，而不是卡住入口。
        assertTrue(controller().shouldAutoShow())
    }

    @Test
    fun `损坏持久化回落未展示`() {
        val store = FakeStore(raw = "{broken json")
        val c = controller(store)

        assertEquals(GuideLifecycle.NotShown, c.record().lifecycle)
        assertTrue(c.shouldAutoShow())
    }

    @Test
    fun `未知枚举值回落未展示`() {
        val store = FakeStore(raw = """{"lifecycle":"Bogus","openCount":2}""")
        val c = controller(store)

        assertEquals(GuideLifecycle.NotShown, c.record().lifecycle)
        assertEquals(2, c.record().openCount)
    }

    @Test
    fun `空步骤脚本判为空资源`() {
        val repo = GuideRepository(FakeSource("""{"id":"x","version":1,"steps":[]}"""))
        assertEquals(GuideResourceOutcome.Empty, repo.load())
    }

    @Test
    fun `持久化往返后状态与计数一致`() {
        val store = FakeStore()
        val first = controller(store)
        first.skip()

        val second = GuideController(store)
        assertEquals(GuideLifecycle.Skipped, second.record().lifecycle)
        assertTrue(second.record().openCount >= 1)
    }

    @Test
    fun `读存储异常回落未展示且不崩溃`() {
        val store = FakeStore()
        store.loadThrows = true
        val c = controller(store)

        assertEquals(GuideLifecycle.NotShown, c.record().lifecycle)
        assertTrue(c.shouldAutoShow())
    }

    @Test
    fun `非法 JSON 判为无效资源`() {
        val repo = GuideRepository(FakeSource("{not a json"))
        assertEquals(GuideResourceOutcome.Invalid, repo.load())
    }

    @Test
    fun `合法脚本解析出步骤与语义锚点`() {
        val json = """
            {
              "id": "map-sandbox-guide",
              "version": 1,
              "steps": [
                { "id": "guide-compass", "title": "认识罗盘", "body": "朝向", "anchor": "compass" },
                { "id": "guide-scale", "title": "比例尺对照", "body": "距离", "anchor": "scale" },
                { "id": "guide-gesture", "title": "手势浏览", "body": "手势", "anchor": "gesture" }
              ]
            }
        """.trimIndent()
        val outcome = GuideScriptParser.parse(json)

        assertTrue(outcome is GuideResourceOutcome.Ready)
        val script = (outcome as GuideResourceOutcome.Ready).script
        assertEquals(3, script.steps.size)
        assertEquals(listOf("compass", "scale", "gesture"), script.steps.map { it.anchor })
    }
}
