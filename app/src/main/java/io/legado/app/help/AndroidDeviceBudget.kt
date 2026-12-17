package io.legado.app.help

import android.app.ActivityManager
import android.content.Context
import io.legado.app.constant.AppLog
import io.legado.app.core.data.budget.DeviceBudget

/**
 * [DeviceBudget] 的真机生产者：启动时刻从系统内存 API 取一次快照，交 core 做内存档位 /
 * 健康扫描裁决。
 *
 * 〔字段口径〕三个入参字段逐一对应系统读数：
 * - `totalMemBytes`：`ActivityManager.MemoryInfo.totalMem`（设备总内存字节）；
 * - `heapLimitBytes`：`Runtime.getRuntime().maxMemory()`（本进程堆上限字节），取不到回落
 *   `ActivityManager.memoryClass`（MB）换算；
 * - `reservedBytes`：数据面之外保留字节是政策余量，无真机 API 可测，按定义非法哨兵
 *   `RESERVED_UNKNOWN` 交付，core 钳到 0 并标 `sane=false`，走保守降级，不拿 0 冒充已测余量。
 *
 * 〔刷新语义〕只取启动时一次快照，不监听运行期内存压力、不随状态刷新；若 core 后续要求
 * 实时预算，需接 `ComponentCallbacks2.onTrimMemory` / 内存压力回调重新产出快照，本件不做。
 *
 * 〔失败口径〕任何读数失败返定义内 0 / -1 非法哨兵并 `AppLog` 留痕，不抛异常穿透、不编造
 * 常量冒充真实设备值。
 */
class AndroidDeviceBudget(context: Context) {

    private val appContext = context.applicationContext

    /** 取启动时刻一次预算快照；不随运行期变化刷新。 */
    fun snapshot(): DeviceBudget {
        val activityManager = runCatching {
            appContext.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        }.getOrNull()

        val memInfo = activityManager?.let { am ->
            ActivityManager.MemoryInfo().also { info ->
                runCatching { am.getMemoryInfo(info) }.getOrNull()
            }
        }

        val totalMemBytes = memInfo?.takeIf { it.totalMem > 0L }?.totalMem ?: 0L
        val heapLimitBytes = readHeapLimit(activityManager)

        if (totalMemBytes <= 0L || heapLimitBytes <= 0L) {
            AppLog.put("设备预算快照：内存读数缺失，快照按不可信口径交付（sane=false）")
        }

        return DeviceBudget(
            totalMemBytes = totalMemBytes,
            heapLimitBytes = heapLimitBytes,
            reservedBytes = RESERVED_UNKNOWN,
        )
    }

    /**
     * 低端档裁决（切片-08 统一入口）：快照整机总内存 + JVM 核数交 [DeviceLowSpec.evaluate]
     * 判定——RAM <4GB 或核数 <4 即低端；内存缺失回落核数口径，两读皆缺保守返 false 不崩。
     * 纯裁决不触碰渲染层；三开关策略由 [DeviceLowSpec.policy] 派生。
     */
    fun isLowSpec(): Boolean {
        val memBytes = snapshot().totalMemBytes.takeIf { it > 0L }
        val cores = runCatching { Runtime.getRuntime().availableProcessors() }.getOrNull()
        return DeviceLowSpec.evaluate(totalMemBytes = memBytes, cores = cores)
    }

    /** 堆上限：优先 JVM 运行时 maxMemory；回落 memoryClass（MB）换算；都取不到返 0。 */
    private fun readHeapLimit(am: ActivityManager?): Long {
        val runtimeHeap = runCatching { Runtime.getRuntime().maxMemory() }.getOrNull()
        if (runtimeHeap != null && runtimeHeap > 0L) return runtimeHeap
        val memoryClass = am?.let { runCatching { it.memoryClass }.getOrNull() } ?: 0
        return if (memoryClass > 0) memoryClass.toLong() * BYTES_PER_MB else 0L
    }

    companion object {
        /** 保留字节未知哨兵：负值触发 core `sane=false`，钳制口径归 `DeviceBudget` 内建。 */
        private const val RESERVED_UNKNOWN: Long = -1L

        /** MB 到字节换算（`memoryClass` 口径为 MB）。 */
        private const val BYTES_PER_MB: Long = 1024L * 1024L
    }
}
