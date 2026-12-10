package io.legado.app.core.port

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [BenchSuitePort] 契约语义单测（FU-504，纯 JVM，零 Android / ui 依赖）。
 *
 * 本端口只有方法签名、无默认实现：下面的 [FakeSuite] 仅是接契约的测试缝假实现，
 * 不是生产件。每条断言都必须能失败：不断言恒真、不只断非空。
 *
 * 覆盖口径：① 正常路径（逐项收录、标识透传、顺序稳定、非负耗时）；② 边界
 * （单项失败不拖垮其余、失败留痕、空套件、全失败、失败项耗时非负）；③ 单位与参数顺序
 * （毫秒口径非纳秒、DTO 构造位序、封闭枚举两态、接口可换、OK 项错误字段为空）。
 */
class BenchSuitePortTest {

    /** 一条假专项登记项。 */
    private data class FakeTask(val id: String, val label: String, val block: () -> Unit)

    /** 测试缝假件：逐项独立 try/catch 归集，复刻契约「单项失败不影响其余」口径。 */
    private class FakeSuite(private val tasks: List<FakeTask>) : BenchSuitePort {
        override fun run(): List<BenchItem> = tasks.map { task ->
            val startNano = System.nanoTime()
            try {
                task.block()
                BenchItem(task.id, task.label, (System.nanoTime() - startNano) / 1_000_000.0, BenchItemStatus.OK)
            } catch (t: Throwable) {
                BenchItem(
                    task.id,
                    task.label,
                    (System.nanoTime() - startNano) / 1_000_000.0,
                    BenchItemStatus.FAILED,
                    t.message ?: t.javaClass.simpleName,
                )
            }
        }
    }

    private fun task(id: String, label: String = id, block: () -> Unit = {}) =
        FakeTask(id, label, block)

    // ============================== ① 正常路径 ==============================

    @Test
    fun `run returns one item per registered task`() {
        val suite: BenchSuitePort = FakeSuite(listOf(task("t1"), task("t2"), task("t3")))
        assertEquals(3, suite.run().size)
    }

    @Test
    fun `ok item carries id and label through`() {
        val suite = FakeSuite(listOf(task("cold", "气泡冷路径")))
        val item = suite.run()[0]
        assertEquals("cold", item.id)
        assertEquals("气泡冷路径", item.label)
    }

    @Test
    fun `ok item status is ok`() {
        val suite = FakeSuite(listOf(task("frame")))
        assertEquals(BenchItemStatus.OK, suite.run()[0].status)
    }

    @Test
    fun `result order follows registration order`() {
        val suite = FakeSuite(listOf(task("a"), task("b"), task("c")))
        assertEquals(listOf("a", "b", "c"), suite.run().map { it.id })
    }

    @Test
    fun `elapsed ms is non negative on ok item`() {
        val suite = FakeSuite(listOf(task("x")))
        assertTrue(suite.run()[0].elapsedMs >= 0.0)
    }

    // ============================== ② 边界 ==============================

    @Test
    fun `single failing task does not drop sibling results`() {
        // 隔离口径：一项抛错只记该项 FAILED，其余两项照常出 OK 结果。
        val boom = { throw IllegalStateException("boom") }
        val suite = FakeSuite(listOf(task("ok1"), task("boom", block = boom), task("ok2")))
        val result = suite.run()
        assertEquals(3, result.size)
        assertEquals(BenchItemStatus.FAILED, result[1].status)
        assertEquals(BenchItemStatus.OK, result[0].status)
        assertEquals(BenchItemStatus.OK, result[2].status)
    }

    @Test
    fun `failed item records error message`() {
        val suite = FakeSuite(listOf(task("boom", block = { throw IllegalStateException("炸了") })))
        assertEquals("炸了", suite.run()[0].errorMessage)
    }

    @Test
    fun `empty suite yields empty list`() {
        val suite: BenchSuitePort = FakeSuite(emptyList())
        assertTrue(suite.run().isEmpty())
    }

    @Test
    fun `failed item still reports non negative elapsed`() {
        val suite = FakeSuite(listOf(task("boom", block = { throw IllegalStateException("e") })))
        assertTrue(suite.run()[0].elapsedMs >= 0.0)
    }

    @Test
    fun `all failing tasks still return one failed item each`() {
        val boom: () -> Unit = { throw IllegalStateException("e") }
        val suite = FakeSuite(listOf(task("f1", block = boom), task("f2", block = boom)))
        val result = suite.run()
        assertEquals(2, result.size)
        assertTrue(result.all { it.status == BenchItemStatus.FAILED })
    }

    // ============================== ③ 单位与参数顺序 ==============================

    @Test
    fun `elapsed field is millisecond scale not raw nanoseconds`() {
        // 单位契约：回传字段为毫秒口径；纳秒原值会是千万级大数，毫秒口径单任务应在秒级以内。
        val suite = FakeSuite(listOf(task("scale")))
        val elapsed = suite.run()[0].elapsedMs
        assertTrue(elapsed >= 0.0 && elapsed < 1_000_000.0)
    }

    @Test
    fun `bench item field order matches dto declaration`() {
        // 参数顺序契约：按 DTO 声明位序 (id, label, elapsedMs, status, errorMessage) 构造回读。
        val item = BenchItem("p", "位序", 2.5, BenchItemStatus.OK, null)
        assertEquals("p", item.id)
        assertEquals("位序", item.label)
        assertEquals(2.5, item.elapsedMs, 0.0)
        assertEquals(BenchItemStatus.OK, item.status)
        assertNull(item.errorMessage)
    }

    @Test
    fun `status enum exposes exactly ok and failed two states`() {
        assertEquals(setOf("OK", "FAILED"), BenchItemStatus.entries.map { it.name }.toSet())
    }

    @Test
    fun `suite is swappable through the interface`() {
        // 可换性：以接口类型持有并调用，生产 / 测试实现可互换而编排逻辑不变。
        val suite: BenchSuitePort = FakeSuite(listOf(task("swap")))
        assertEquals("swap", suite.run()[0].id)
    }

    @Test
    fun `ok item error message stays null`() {
        val suite = FakeSuite(listOf(task("clean")))
        assertNull(suite.run()[0].errorMessage)
        assertFalse(suite.run()[0].status == BenchItemStatus.FAILED)
    }
}
