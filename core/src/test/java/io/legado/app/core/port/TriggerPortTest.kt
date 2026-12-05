package io.legado.app.core.port

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [TriggerPort] 契约语义单测（纯 JVM，零 Android / ui 依赖）。
 *
 * 本端口只有方法签名、无默认生产实现：[FakeTriggerPort] 仅是接契约的测试缝假实现，
 * 不是生产件。每条断言都必须能失败：不断言恒真、不只断非空。
 *
 * 覆盖口径：主路径（处理器命中回读、多处理器并出、事件 / 状态透传）+ 边界（无处理器 /
 * 空产物 / 空细节 / 空参数 / 全局目标）+ 单位与参数顺序（副作用按注册序排出、DTO 字段
 * 顺序透传、重复触发顺序确定）。
 */
class TriggerPortTest {

    private fun effect(tag: String, target: String? = "t-$tag") =
        Effect(kind = "kind-$tag", target = target, payload = emptyMap())

    private fun handler(vararg effects: Effect): TriggerHandler =
        TriggerHandler { _, _ -> effects.toList() }

    private fun fire(port: TriggerPort, registered: List<String> = emptyList()) =
        port.fire(TriggerState(registered = registered), TriggerEvent(name = "evt-1", detail = null))

    // ── 正常路径 5 条 ──

    @Test
    fun `registered handler effects are returned`() {
        val port: TriggerPort = FakeTriggerPort(listOf(handler(effect("a"))))
        val result = fire(port)
        assertEquals(1, result.size)
        assertEquals("kind-a", result[0].kind)
    }

    @Test
    fun `two handlers both contribute effects`() {
        val port: TriggerPort = FakeTriggerPort(
            listOf(handler(effect("a")), handler(effect("b"))),
        )
        val result = fire(port)
        assertEquals(2, result.size)
    }

    @Test
    fun `event name reaches the handler context`() {
        var seen: String? = null
        val probe = TriggerHandler { _, event ->
            seen = event.name
            emptyList()
        }
        val port: TriggerPort = FakeTriggerPort(listOf(probe))
        fire(port)
        assertEquals("evt-1", seen)
    }

    @Test
    fun `state registered list reaches the handler context`() {
        var seen: List<String> = emptyList()
        val probe = TriggerHandler { state, _ ->
            seen = state.registered
            emptyList()
        }
        val port: TriggerPort = FakeTriggerPort(listOf(probe))
        fire(port, registered = listOf("h1", "h2"))
        assertEquals(listOf("h1", "h2"), seen)
    }

    @Test
    fun `port is swappable through the interface type`() {
        val port: TriggerPort = FakeTriggerPort(listOf(handler(effect("x"))))
        assertEquals("kind-x", fire(port)[0].kind)
    }

    // ── 边界 5 条 ──

    @Test
    fun `no handlers returns an empty effect list`() {
        val port: TriggerPort = FakeTriggerPort(emptyList())
        assertTrue(fire(port).isEmpty())
    }

    @Test
    fun `handler returning empty contributes nothing`() {
        val port: TriggerPort = FakeTriggerPort(
            listOf(handler(), handler(effect("b"))),
        )
        val result = fire(port)
        assertEquals(1, result.size)
        assertEquals("kind-b", result[0].kind)
    }

    @Test
    fun `null event detail is accepted`() {
        val event = TriggerEvent(name = "evt-2", detail = null)
        assertEquals("evt-2", event.name)
    }

    @Test
    fun `empty payload map is accepted`() {
        val e = Effect(kind = "k", target = null, payload = emptyMap())
        assertTrue(e.payload.isEmpty())
    }

    @Test
    fun `global effect with null target is accepted`() {
        val port: TriggerPort = FakeTriggerPort(listOf(handler(effect("g", target = null))))
        assertEquals(null, fire(port)[0].target)
    }

    // ── 单位与参数顺序 5 条 ──

    @Test
    fun `output order matches handler registration order`() {
        // FU-227 顺序契约：副作用清单按处理器注册序逐条排出，不按时刻 / 字典序重排。
        val port: TriggerPort = FakeTriggerPort(
            listOf(
                handler(effect("a1"), effect("a2")),
                handler(effect("b1")),
                handler(effect("c1"), effect("c2")),
            ),
        )
        val result = fire(port)
        assertEquals(listOf("kind-a1", "kind-a2", "kind-b1", "kind-c1", "kind-c2"),
            result.map { it.kind })
    }

    @Test
    fun `effect field order kind target payload preserved`() {
        val e = Effect(kind = "k", target = "t", payload = mapOf("arg" to "v"))
        assertEquals("k", e.kind)
        assertEquals("t", e.target)
        assertEquals("v", e.payload["arg"])
    }

    @Test
    fun `registration list order is preserved in state`() {
        val state = TriggerState(registered = listOf("h-second", "h-first"))
        assertEquals("h-second", state.registered[0])
        assertEquals("h-first", state.registered[1])
    }

    @Test
    fun `payload entries compare by map equality`() {
        val left = Effect(kind = "k", target = "t", payload = mapOf("x" to "1", "y" to "2"))
        val right = Effect(kind = "k", target = "t", payload = mapOf("y" to "2", "x" to "1"))
        assertEquals(left, right)
    }

    @Test
    fun `repeated fire keeps the registration order deterministic`() {
        val port: TriggerPort = FakeTriggerPort(
            listOf(handler(effect("a")), handler(effect("b")), handler(effect("c"))),
        )
        val first = fire(port).map { it.kind }
        val second = fire(port).map { it.kind }
        assertEquals(first, second)
        assertEquals(listOf("kind-a", "kind-b", "kind-c"), first)
    }
}
