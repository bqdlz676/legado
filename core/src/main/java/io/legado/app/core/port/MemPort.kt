package io.legado.app.core.port

/**
 * FU-502 内存峰值度量端口（core 纯 JVM 接缝；接口只给签名与契约，零实现）。
 *
 * 为什么需要它：CI / 验收侧需要只读观测运行期堆内存峰值；若功能件直连平台内存读数 API，
 * 纯 JVM 单测就要起运行环境才能断言口径。本端口把「读取当前内存峰值（字节）」抽象出去：
 * 生产实现桥到既有只读读数路径，测试实现落内存桩；调用方只认 [MemPort]。
 *
 * 只读口径（硬契约）：本端口面向 CI 侧只读观测，**不许影响运行时**——
 *  - 接口面只有查询方法，不暴露任何写入 / 回收 / 触发 GC 的入口；
 *  - 采样按 [MemSamplePolicy.SAMPLE_INTERVAL_MS] 节流（间隔 ≥1s，常量写死并由测试断言），
 *    不在高频路径上挂回调；
 *  - 读数失败显式返回 `0L`，不外抛、不向 UI 抛异常。
 *
 * 单位：[peak] 返回字节数（`Long`），不是 KB / MB，不是百分比。
 *
 * 零平台包依赖（不引用 android / androidx / ui 包）。
 */
interface MemPort {

    /**
     * 读取当前堆内存峰值占用（字节，只读）。
     *
     * @return 峰值字节数；读数失败 / 未采样到返回 `0L`。
     */
    fun peak(): Long
}

/** 采样口径常量（CI 只读；写死，不由运行时配置覆盖）。 */
object MemSamplePolicy {

    /** 最小采样间隔（毫秒）；契约要求 ≥1s，测试断言本值不小于 1_000L。 */
    const val SAMPLE_INTERVAL_MS: Long = 1_000L
}

/**
 * 内存峰值快照（不可变 DTO，不携平台内存句柄）。
 *
 * @param peakBytes 峰值字节数；`0L` 表示未采样到或读数失败。
 * @param sampledAtMs 采样时刻单调毫秒时间戳；`0L` 表示未挂时钟。
 */
data class MemSnapshot(
    val peakBytes: Long,
    val sampledAtMs: Long = 0L,
)

/**
 * 内存假件：登记峰值读数，不接触 Runtime / 平台内存 API。
 *
 * @param initialPeak 初始峰值字节数；默认 `0L`。
 */
class FakeMemPort(
    private var initialPeak: Long = 0L,
) : MemPort {

    override fun peak(): Long = initialPeak

    /** 对照用：登记一次新的峰值（测试桩辅助，生产实现不暴露此类入口）。 */
    fun record(peakBytes: Long) {
        initialPeak = peakBytes.coerceAtLeast(0L)
    }
}
