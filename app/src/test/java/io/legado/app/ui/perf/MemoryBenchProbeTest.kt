package io.legado.app.ui.perf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读 ↔ 地图切换路径内存 bench 采集器（纯 JVM，无真机）。
 *
 * 证据等级（不许把沙箱读数当真机 PSS）：
 *  - 本仓沙箱无 Android 设备，`Runtime` 堆读数是宿主 JVM 已用堆，不等于真机进程 PSS；
 *    本件只证明「两态采样 → 切换峰值取 max → 三档判定 → 报告行」链路通、格式固定、
 *    边界正确；真机 PSS 由真机探针（`ActivityManager.MemoryInfo` / `Debug.MemoryInfo`）
 *    回灌，不在本件口径内。
 *  - 判定阈值与档位收口在 [MemoryProbe]，采集器只做读数注入与峰值取 max，
 *    不在测试侧另写一套 100 / 120 阈值。
 *
 * 覆盖路径（切片-21-6）：阅读态（前后各 3 章排版缓存）→ 地图态（3D 地形 / 星场驻留）
 * → 切回阅读态；往返一次的峰值被采样进报告行。
 */
class MemoryBenchProbeTest {

    /** 切换路径上的两态：阅读页 / 地图沙盘。 */
    enum class ScreenState { READING, MAP }

    /**
     * 切换路径采样器：记录各态已用字节，峰值取全序列 max；报告行交 [MemoryProbe] 出。
     * 入参读数由测试注入；真机侧把 PSS 读数按 MB 换算后走同一入口。
     */
    private class MemorySwitchPathProbe {
        private val samples = mutableListOf<Pair<ScreenState, Long>>()

        fun record(state: ScreenState, usedBytes: Long) {
            samples += state to usedBytes.coerceAtLeast(0L)
        }

        val sampleCount: Int get() = samples.size

        fun peakBytes(): Long = samples.maxOfOrNull { it.second } ?: 0L

        /** 峰值 MB（按 1024 口径，向下取整；与判定阈值单位一致）。 */
        fun peakMb(): Int = (peakBytes() / (1024L * 1024L)).toInt()

        fun reportLine(): String {
            val peak = peakMb()
            return MemoryProbe.benchLine(peak, MemoryProbe.benchVerdict(peak))
        }
    }

    @Test
    fun `阅读切地图再切回阅读路径采样峰值并输出报告行`() {
        // 红点：切换往返中峰值没被采到（只记了末态），或报告行缺 peakMb / tier 判定。
        val probe = MemorySwitchPathProbe()
        probe.record(ScreenState.READING, 64L * 1024 * 1024)   // 阅读态：排版缓存
        probe.record(ScreenState.MAP, 91L * 1024 * 1024)       // 地图态：地形 / 星场驻留
        probe.record(ScreenState.READING, 70L * 1024 * 1024)   // 切回阅读态
        assertEquals(3, probe.sampleCount)
        assertEquals(91, probe.peakMb())

        val line = probe.reportLine()
        assertTrue(line.startsWith("peakMb=91MB"))
        assertTrue(line.contains("tier=PASS"))
        assertTrue(line.contains("过"))
        println("[BENCH-MEM] 阅读↔地图切换路径（注入读数，非真机 PSS）：$line")
    }

    @Test
    fun `三档边界 100 与 120 判定`() {
        // 红点：边界取值错位（100 归待优化 / 120 归打回），或负读数误进某一档。
        // ≤100 过：0 与 100 边界两侧。
        assertEquals(MemoryProbe.BenchVerdict.PASS, MemoryProbe.benchVerdict(0))
        assertEquals(MemoryProbe.BenchVerdict.PASS, MemoryProbe.benchVerdict(100))
        // 100–120 待优化：101 与 120 边界。
        assertEquals(MemoryProbe.BenchVerdict.WATCH, MemoryProbe.benchVerdict(101))
        assertEquals(MemoryProbe.BenchVerdict.WATCH, MemoryProbe.benchVerdict(120))
        // >120 打回：121 与 200。
        assertEquals(MemoryProbe.BenchVerdict.REJECT, MemoryProbe.benchVerdict(121))
        assertEquals(MemoryProbe.BenchVerdict.REJECT, MemoryProbe.benchVerdict(200))
        // 负读数无效，不进任何一档。
        assertEquals(MemoryProbe.BenchVerdict.INVALID, MemoryProbe.benchVerdict(-1))
    }

    @Test
    fun `bench 报告行三档文案固定`() {
        // 红点：报告行文案与 CI 口径脱钩（待优化缺「登记优化项」、无效读数编结论）。
        assertTrue(MemoryProbe.benchLine(91, MemoryProbe.BenchVerdict.PASS).endsWith("过"))
        val watch = MemoryProbe.benchLine(110, MemoryProbe.BenchVerdict.WATCH)
        assertTrue(watch.contains("tier=WATCH"))
        assertTrue(watch.contains("待优化"))
        assertTrue(watch.contains("登记优化项"))
        val reject = MemoryProbe.benchLine(130, MemoryProbe.BenchVerdict.REJECT)
        assertTrue(reject.contains("tier=REJECT"))
        assertTrue(reject.contains("打回"))
        val invalid = MemoryProbe.benchLine(-5, MemoryProbe.BenchVerdict.INVALID)
        assertTrue(invalid.contains("读数无效"))
    }

    @Test
    fun `宿主 JVM 堆读数可采样且峰值非负`() {
        // 红点：采样器在真实 Runtime 读数上抛异常，或峰值为负。
        val runtime = Runtime.getRuntime()
        val usedBytes = runtime.totalMemory() - runtime.freeMemory()
        val probe = MemorySwitchPathProbe()
        probe.record(ScreenState.READING, usedBytes)
        probe.record(ScreenState.MAP, usedBytes + 1L * 1024 * 1024)
        assertTrue(probe.peakBytes() >= 0L)

        val line = probe.reportLine()
        assertTrue(line.startsWith("peakMb="))
        println("[BENCH-MEM] 沙箱 JVM 堆读数（证据等级：工程推定，非真机 PSS）：$line")
    }
}
