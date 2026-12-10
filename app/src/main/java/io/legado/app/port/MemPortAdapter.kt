package io.legado.app.port

import io.legado.app.core.port.MemPort
import io.legado.app.core.port.MemSamplePolicy

/**
 * [MemPort] 的唯一生产实现（占位骨架，待 R3 接线）。
 *
 * 现状回源（grep 命中行，供接线对照，本类当前不直连 Runtime 内存读数）：
 *  - 崩溃上报既有堆上限登记：
 *    `app/src/main/java/io/legado/app/help/CrashHandler.kt:119`
 *    `map["heapSize"] = Runtime.getRuntime().maxMemory().toString()`
 *  - 日志既有堆上限登记：
 *    `app/src/main/java/io/legado/app/utils/LogUtils.kt:127`
 *    `append("heapSize=").append(Runtime.getRuntime().maxMemory()).append("\n")`
 *  - 既有空闲内存评估（星图层合并守卫）：
 *    `app/src/main/java/io/legado/app/ui/map/globe/astro/data/StarCatalog.kt:124`
 *    `Runtime.getRuntime().freeMemory() >= rows * PYRAMID_ROW_BYTES`
 *  - 既有堆容量换算（GB 口径，只读）：
 *    `app/src/main/java/io/legado/app/ui/book/read/ink/InkSpec.kt:101`
 *    `val heapGb = Runtime.getRuntime().maxMemory() / 1024.0 / 1024.0 / 1024.0`
 *
 * TODO(R3 接线)：把 [peak] 桥到既有只读堆占用读数；按 [MemSamplePolicy.SAMPLE_INTERVAL_MS]
 * （≥1s）节流采样，不在高频路径挂回调；读数失败显式返回 `0L`，不触发回收、不申请权限、
 * 不影响运行时。在核实可调用的既有 API 之前，本类不臆造内存方法名；当前实现用内存桩
 * 收束，失败不外抛。
 * core 侧消费方只依赖 [MemPort] 接口，grep 不到本实现类名（R4）。
 */
class MemPortAdapter(
    private val delegate: MemPort,
) : MemPort by delegate {

    /** 最近一次透出的峰值（接线对照用；测试 / 编排不依赖本访问器）。 */
    private var lastPeak: Long = 0L

    override fun peak(): Long {
        // 契约：只读查询；返回字节数，非 KB / MB、非百分比。
        val value = delegate.peak().coerceAtLeast(0L)
        lastPeak = value
        return value
    }

    /** 对照用：最近一次登记峰值字节数。 */
    internal fun lastPeakBytes(): Long = lastPeak
}
