package io.legado.app.core.port

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 端口假实现集契约单测（纯 JVM，零平台依赖）。
 *
 * 钉四件脚本 / 内存桩的「预置脚本 + 事后取证」双向口径：序列次序、留痕计数、失败注入、
 * 路径裁决、回滚与并发边界。每条断言上方回源对应端口接口的既有签名；不锁生产实现。
 */
class PortFakesTest {

    // ---- ScriptedClock ----

    @Test
    fun `clock serves scripted values in order and records history`() {
        // 依据：ClockPort.nowMillis —— 返回 epoch 毫秒；ScriptedClock 按脚本逐个回读
        val clock = ScriptedClock(listOf(1_000L, 2_000L, 1_500L))
        assertEquals(1_000L, clock.nowMillis())
        assertEquals(2_000L, clock.nowMillis())
        assertEquals(1_500L, clock.nowMillis())
        assertEquals(3, clock.readCount)
        assertEquals(listOf(1_000L, 2_000L, 1_500L), clock.history())
        assertEquals(true, clock.lastOutcome is ScriptedClock.ClockReadOutcome.Served)
    }

    @Test
    fun `clock empty script exhausts on every read`() {
        // 边界：空脚本 —— 每次回读都落 Exhausted（size = 0），不造占位时刻
        val clock = ScriptedClock(emptyList())
        assertNull(clock.history().firstOrNull())
        clock.nowMillis()
        val outcome = clock.lastOutcome
        assertEquals(true, outcome is ScriptedClock.ClockReadOutcome.Exhausted)
        assertEquals(0, (outcome as ScriptedClock.ClockReadOutcome.Exhausted).scriptSize)
        assertEquals(1, clock.readCount)
    }

    @Test
    fun `clock rewind moves pointer back to earlier slot`() {
        // 时间倒流用例：指针回拨后重取更早一格，而不是沿末值重复
        val clock = ScriptedClock(listOf(1_000L, 2_000L))
        assertEquals(1_000L, clock.nowMillis())
        assertEquals(2_000L, clock.nowMillis())
        clock.seek(-2)
        assertEquals(1_000L, clock.nowMillis())
        assertEquals(3, clock.readCount)
    }

    @Test
    fun `clock exhaustion seals outcome without repeating last value`() {
        // 边界：越界回读给 sealed Exhausted + 哨兵，不静默重复最后一个脚本值
        val clock = ScriptedClock(listOf(9_000L))
        assertEquals(9_000L, clock.nowMillis())
        val again = clock.nowMillis()
        assertEquals(ScriptedClock.SENTINEL_EXHAUSTED, again)
        val outcome = clock.lastOutcome
        assertEquals(true, outcome is ScriptedClock.ClockReadOutcome.Exhausted)
        assertEquals(1, (outcome as ScriptedClock.ClockReadOutcome.Exhausted).scriptSize)
    }

    // ---- ScriptedRandom ----

    @Test
    fun `random serves scripted longs and records calls`() {
        // 依据：RandomPort.nextLong —— 产出长整型；脚本值优先，调用留痕
        val random = ScriptedRandom(listOf(11L, 22L, 33L))
        assertEquals(11L, random.nextLong())
        assertEquals(22L, random.nextLong())
        assertEquals(33L, random.nextLong())
        assertEquals(3, random.callCount)
        assertEquals(3, random.calls().size)
        assertEquals("nextLong", random.calls()[0].method)
        assertEquals(true, random.lastOutcome is ScriptedRandom.RandomOutcome.Scripted)
    }

    @Test
    fun `random exhausted script falls back to reproducible fixed seed`() {
        // 边界：脚本耗尽后回落固定种子；两个同桩实例回落序列逐位一致
        val first = ScriptedRandom(emptyList())
        val second = ScriptedRandom(emptyList())
        repeat(5) {
            assertEquals(first.nextLong(), second.nextLong())
        }
        assertEquals(true, first.lastOutcome is ScriptedRandom.RandomOutcome.Fallback)
        assertEquals(5, first.callCount)
    }

    @Test
    fun `random non positive bound returns zero and non positive bytes empty`() {
        // 依据：RandomPort.nextInt —— bound<=0 返回 0；nextBytes —— size<=0 返回空数组
        val random = ScriptedRandom(listOf(5L))
        assertEquals(0, random.nextInt(0))
        assertEquals(0, random.nextInt(-4))
        assertEquals(0, random.nextBytes(0).size)
        assertEquals(0, random.nextBytes(-2).size)
        assertEquals(5, random.nextBytes(5).size)
    }

    // ---- InMemoryKeyValueStore ----

    @Test
    fun `kv put get remove and keys round trip`() {
        // 依据：KeyValueStorePort getString / putString / remove / keys 往返
        val store = InMemoryKeyValueStore()
        assertNull(store.getString("chapter-1"))
        store.putString("chapter-1", "第三回")
        assertEquals("第三回", store.getString("chapter-1"))
        assertEquals(setOf("chapter-1"), store.keys())
        store.remove("chapter-1")
        assertNull(store.getString("chapter-1"))
        assertEquals(0, store.keys().size)
    }

    @Test
    fun `kv failed write rolls back to old value and records failure`() {
        // 边界：第 2 次写入按注入失败 —— 旧值保留，留痕记 succeeded = false
        val store = InMemoryKeyValueStore()
        store.putString("note", "旧文")
        store.failWriteAt(2)
        store.putString("note", "新文")
        assertEquals("旧文", store.getString("note"))
        val result = store.lastResult
        assertEquals(true, result is InMemoryKeyValueStore.WriteResult.FailedAt)
        val failed = result as InMemoryKeyValueStore.WriteResult.FailedAt
        assertEquals(true, failed.rolledBack)
        assertEquals(2, failed.ordinal)
        val record = store.trail().last()
        assertFalse(record.succeeded)
        assertEquals("新文", record.newValue)
    }

    @Test
    fun `kv concurrent writes to same key stay intact`() {
        // 边界：并发写同键 —— 表不撕裂，键集合仍只有一个，留痕条数等于写入次数
        val store = InMemoryKeyValueStore()
        val threads = (1..4).map {
            Thread {
                repeat(20) { store.putString("shared", "v") }
            }
        }
        threads.forEach { it.start() }
        threads.forEach { it.join() }
        assertEquals("v", store.getString("shared"))
        assertEquals(1, store.keys().size)
        assertEquals(80, store.trail().count { it.op == StoreOp.PUT })
    }

    @Test
    fun `kv prefix listing returns matches and empty set when none`() {
        // 边界：前缀列举命中子集；无前缀命中返回空集，不假造占位键
        val store = InMemoryKeyValueStore()
        store.putString("note-a", "一")
        store.putString("note-b", "二")
        store.putString("other", "三")
        assertEquals(setOf("note-a", "note-b"), store.keysWithPrefix("note"))
        assertEquals(0, store.keysWithPrefix("zzz").size)
    }

    // ---- InMemoryFilePort ----

    @Test
    fun `file rejects dotdot escape absolute and overlong paths`() {
        // 边界：`..` 逃逸段、绝对路径、超长路径一律裁决拒绝，读写删都不落地
        val files = InMemoryFilePort()
        val rejected = listOf("../secret.txt", "a/../../b.txt", "/etc/passwd")
        rejected.forEach { path ->
            assertFalse(files.writeText(path, "x"))
            assertNull(files.readText(path))
            assertFalse(files.exists(path))
            assertEquals(true, files.lastVerdict is InMemoryFilePort.PathVerdict.Rejected)
        }
        val longPath = "a".repeat(InMemoryFilePort.MAX_PATH_LENGTH + 1) + ".txt"
        assertFalse(files.writeText(longPath, "x"))
        assertEquals(true, files.lastVerdict is InMemoryFilePort.PathVerdict.Rejected)
    }

    @Test
    fun `file read only snapshot refuses writes and delete`() {
        // 边界：只读快照 —— 种子可读，写入与删除返回 false，表内内容不变
        val seed = mapOf("note.txt" to "满庭芳".toByteArray(Charsets.UTF_8))
        val files = InMemoryFilePort(seed = seed, readOnly = true)
        assertEquals("满庭芳", files.readText("note.txt"))
        assertFalse(files.writeText("note.txt", "改"))
        assertFalse(files.delete("note.txt"))
        assertEquals("满庭芳", files.readText("note.txt"))
    }

    @Test
    fun `file injected read failure returns null with outcome`() {
        // 边界：按路径注入读失败 —— 返回 null，结果落 InjectedFailure，不抛异常
        val files = InMemoryFilePort()
        assertEquals(true, files.writeText("lost.bin", "payload"))
        files.failReadOn("lost.bin")
        assertNull(files.readText("lost.bin"))
        assertEquals(true, files.lastRead is InMemoryFilePort.ReadOutcome.InjectedFailure)
    }

    @Test
    fun `file stores and reads back a hundred thousand line document`() {
        // 边界：超大文档（10 万行）往返一致，不截断、不降级
        val lines = List(100_000) { "第 $it 行" }
        val document = lines.joinToString("\n")
        val files = InMemoryFilePort()
        assertEquals(true, files.writeText("big.txt", document))
        val readBack = files.readText("big.txt")
        assertEquals(100_000, readBack?.split("\n")?.size)
        assertEquals(document.length, readBack?.length)
    }

    @Test
    fun `file repeated read returns independent copies`() {
        // 重复读同一文件：两次返回各自副本，改第一次的字节数组不影响第二次
        val files = InMemoryFilePort()
        files.writeBytes("x.bin", ByteArray(3) { 1 })
        val first = files.readBytes("x.bin")
        requireNotNull(first)
        first[0] = 9
        val second = files.readBytes("x.bin")
        assertArrayEquals(ByteArray(3) { 1 }, second)
    }

    @Test
    fun `file missing read null and delete missing false`() {
        // 依据：FilePort —— 读不到返回 null，删不存在返回 false，不抛异常
        val files = InMemoryFilePort()
        assertNull(files.readBytes("ghost.bin"))
        assertNull(files.readText("ghost.bin"))
        assertFalse(files.delete("ghost.bin"))
        assertFalse(files.exists("ghost.bin"))
    }
}
