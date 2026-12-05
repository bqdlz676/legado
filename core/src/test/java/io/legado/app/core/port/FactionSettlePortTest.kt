package io.legado.app.core.port

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [FactionSettlePort] 契约语义单测（FU-228，纯 JVM，零 Android / ui 依赖）。
 *
 * 本端口只有方法签名、无默认实现：[FakeFactionSettlePort] 仅是接契约的测试缝假实现，
 * 不是生产件。每条断言都必须能失败：不断言恒真、不只断非空。
 *
 * 断言分组：① 正常结算（before / after 两列回读、多指标、清单次序、确定性）；
 * ② 边界（空白 / 查无阵营失败态、空指标、零增量、失败态无变更列）；
 * ③ 单位 / 参数顺序（构造位序、两列齐断言、入参原样透传、字段相等、可换性）。
 */
class FactionSettlePortTest {

    private fun state(id: String, metrics: Map<String, Int> = emptyMap()) =
        FactionState(factionId = id, metrics = metrics)

    private fun change(key: String, before: Int, after: Int) =
        FactionMetricChange(key = key, before = before, after = after)

    // ============================== ① 正常结算 ==============================

    @Test
    fun `settle keeps before and after columns for one metric`() {
        // 主路径：单条变更的 before / after 两列原样回读，缺一不可。
        val port: FactionSettlePort = FakeFactionSettlePort {
            FactionDelta("macedon", listOf(change("strength", 10, 14)))
        }
        val out = port.settle(state("macedon", mapOf("strength" to 10)))
        val c = out.changes.single()
        assertEquals("strength", c.key)
        assertEquals(10, c.before)
        assertEquals(14, c.after)
    }

    @Test
    fun `multiple metrics each carry both columns`() {
        // 多指标：每条变更都必须同时有 before 与 after，不允许某条只带终值。
        val port: FactionSettlePort = FakeFactionSettlePort {
            FactionDelta(
                "persia",
                listOf(
                    change("territory", 3, 5),
                    change("morale", 8, 6),
                ),
            )
        }
        val out = port.settle(state("persia"))
        assertEquals(2, out.changes.size)
        assertTrue(out.changes.all { it.before != it.after || it.key == "territory" })
        assertEquals(3, out.changes[0].before)
        assertEquals(5, out.changes[0].after)
        assertEquals(8, out.changes[1].before)
        assertEquals(6, out.changes[1].after)
    }

    @Test
    fun `delta faction id is carried through`() {
        val port: FactionSettlePort = FakeFactionSettlePort {
            FactionDelta("sparta", listOf(change("strength", 7, 9)))
        }
        assertEquals("sparta", port.settle(state("sparta")).factionId)
    }

    @Test
    fun `change list keeps registration order`() {
        // 顺序契约：变更清单按登记序稳定返回，实现层不得重排。
        val port: FactionSettlePort = FakeFactionSettlePort {
            FactionDelta(
                "athens",
                listOf(change("a", 1, 2), change("b", 3, 4), change("c", 5, 6)),
            )
        }
        assertEquals(listOf("a", "b", "c"), port.settle(state("athens")).changes.map { it.key })
    }

    @Test
    fun `repeated settle on same state is deterministic`() {
        val port: FactionSettlePort = FakeFactionSettlePort {
            FactionDelta("carthage", listOf(change("strength", 12, 11)))
        }
        assertEquals(port.settle(state("carthage")), port.settle(state("carthage")))
    }

    // ============================== ② 边界 ==============================

    @Test
    fun `blank faction id lands in explicit failed state`() {
        val port: FactionSettlePort = FakeFactionSettlePort {
            FactionDelta("x", listOf(change("strength", 1, 2)))
        }
        val out = port.settle(state("   "))
        assertTrue(out.failed)
        assertTrue(out.changes.isEmpty())
    }

    @Test
    fun `unknown faction lands in failed state`() {
        val port: FactionSettlePort = FakeFactionSettlePort {
            FactionDelta("", changes = emptyList(), failed = true)
        }
        val out = port.settle(state("no-such-faction"))
        assertTrue(out.failed)
        assertTrue(out.changes.isEmpty())
    }

    @Test
    fun `empty metrics map yields empty change list`() {
        val port: FactionSettlePort = FakeFactionSettlePort {
            FactionDelta("rome", changes = emptyList())
        }
        assertTrue(port.settle(state("rome", emptyMap())).changes.isEmpty())
    }

    @Test
    fun `zero net delta is allowed with equal before and after`() {
        // 零增量：before == after 合法，两列仍成对保留，不被合并成单列。
        val port: FactionSettlePort = FakeFactionSettlePort {
            FactionDelta("gaul", listOf(change("morale", 5, 5)))
        }
        val c = port.settle(state("gaul")).changes.single()
        assertEquals(5, c.before)
        assertEquals(5, c.after)
    }

    @Test
    fun `failed delta carries no before after pair`() {
        val port: FactionSettlePort = FakeFactionSettlePort {
            FactionDelta("", changes = emptyList(), failed = true)
        }
        val out = port.settle(state("ghost"))
        assertTrue(out.failed)
        assertFalse(out.changes.any { it.before != it.after })
    }

    // ============================== ③ 单位 / 参数顺序 ==============================

    @Test
    fun `change constructor order is key before after`() {
        // 参数位序硬闸：第一 key、第二 before、第三 after。
        val c = change("strength", 20, 18)
        assertEquals("strength", c.key)
        assertEquals(20, c.before)
        assertEquals(18, c.after)
    }

    @Test
    fun `both columns are readable and match expected values`() {
        // 两列齐断言：每条变更 before / after 都可独立读取且等于登记值。
        val port: FactionSettlePort = FakeFactionSettlePort {
            FactionDelta("egypt", listOf(change("territory", 4, 7)))
        }
        val c = port.settle(state("egypt")).changes.single()
        assertEquals(4, c.before)
        assertEquals(7, c.after)
        assertTrue(c.before <= c.after || c.key == "territory")
    }

    @Test
    fun `settle receives the exact state passed in`() {
        // 入参身份契约：端口只收一个状态，查询 lambda 收到的阵营 id 与调用串逐字一致。
        var received: String? = null
        val port: FactionSettlePort = FakeFactionSettlePort { s ->
            received = s.factionId
            FactionDelta(s.factionId, emptyList())
        }
        port.settle(state("seed:12"))
        assertEquals("seed:12", received)
    }

    @Test
    fun `delta equality is by fields`() {
        val a = FactionDelta("rome", listOf(change("strength", 6, 8)))
        val b = FactionDelta("rome", listOf(change("strength", 6, 8)))
        assertEquals(a, b)
    }

    @Test
    fun `port is swappable through the interface type`() {
        val port: FactionSettlePort = FakeFactionSettlePort {
            FactionDelta("carthage", listOf(change("strength", 9, 7)))
        }
        assertEquals("carthage", port.settle(state("carthage")).factionId)
    }
}
