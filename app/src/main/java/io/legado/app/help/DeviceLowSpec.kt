package io.legado.app.help

/**
 * 低端机统一判定入口（切片-08 性能红线：`deviceMemory<4GB` 或 `cores<4` → 粒子减半、阴影关、fog 缩）。
 *
 * 为什么单独成缝：阅读侧既有 `InkSpec` 启发式只取 JVM 堆上限与核数，整机 RAM 判定散落在
 * 各消费方；本件把「核数 / 总内存双条件 + 读数缺失兜底」收口成纯 JVM 单一入口，
 * 总内存与核数由平台侧注入，内核不直读系统 API，保证离线单测能钉住四档边界。
 *
 * 判定口径（与切片-08 逐字对齐）：
 *  - 总内存 < 4GB → 低端；
 *  - CPU 核数 < 4 → 低端；
 *  - 内存读数缺失（null / ≤0）→ 只按核数判；
 *  - 核数也取不到（null / ≤0）→ 保守返 false，不崩、不拿缺失值冒充低端降级。
 */
object DeviceLowSpec {

    /** 整机总内存阈值 4GB（字节）；低于此值判低端。 */
    const val TOTAL_MEM_THRESHOLD_BYTES: Long = 4L * 1024L * 1024L * 1024L

    /** CPU 核数阈值：少于 4 核判低端。 */
    const val CORES_THRESHOLD: Int = 4

    /**
     * 统一判定本体（纯函数，注入总内存字节与核数）。
     *
     * @param totalMemBytes 整机总内存字节；null / ≤0 视为读数缺失，回落核数口径
     * @param cores `Runtime.getRuntime().availableProcessors()`；null / ≤0 视为取不到
     * @return 低端档 true；两读数都缺失时保守 false
     */
    fun evaluate(totalMemBytes: Long?, cores: Int?): Boolean {
        val memoryLow = totalMemBytes?.let { it > 0L && it < TOTAL_MEM_THRESHOLD_BYTES }
        val coresLow = cores?.let { it > 0 && it < CORES_THRESHOLD }
        // 任一有效读数命中低端即降级；读数缺失不参与裁决，两读皆缺返 false。
        return memoryLow == true || coresLow == true
    }

    /**
     * 运行时入口：JVM 侧可读核数；整机 RAM 需 ActivityManager 快照，此处留 null 走核数口径。
     * 平台侧拿到 `AndroidDeviceBudget.snapshot().totalMemBytes` 后应改调 [evaluate] 注入内存值。
     */
    fun detectRuntime(): Boolean {
        val cores = runCatching { Runtime.getRuntime().availableProcessors() }.getOrNull()
        return evaluate(totalMemBytes = null, cores = cores)
    }

    /** 由低端档布尔派生三开关单一来源（粒子减半 / 阴影关 / fog 缩）。 */
    fun policy(lowSpec: Boolean): LowSpecPolicy =
        if (lowSpec) LowSpecPolicy.LOW else LowSpecPolicy.FULL
}

/**
 * 低端机降级三开关（切片-08：粒子减半、阴影关、fog 缩）。
 *
 * 为什么用数据类收口：三个降级动作原先各消费方自行解释 lowSpec 布尔，开关口径容易漂移；
 * 本件作为降级策略单一来源，渲染 / 动画层按开关取档，不再各自复制「低端时关什么」。
 */
data class LowSpecPolicy(
    /** 粒子数减半（氛围墨点 / 星点档位取低配）。 */
    val particleHalved: Boolean,
    /** 阴影关闭（跳过投影 / 背阴叠层绘制）。 */
    val shadowsDisabled: Boolean,
    /** fog / 雾气缩档（雾密度 / 透印 alpha 取下限）。 */
    val fogReduced: Boolean,
) {
    companion object {
        /** 常规档：三开关均不降级。 */
        val FULL: LowSpecPolicy = LowSpecPolicy(
            particleHalved = false,
            shadowsDisabled = false,
            fogReduced = false,
        )

        /** 低端档：粒子减半、阴影关、fog 缩。 */
        val LOW: LowSpecPolicy = LowSpecPolicy(
            particleHalved = true,
            shadowsDisabled = true,
            fogReduced = true,
        )
    }
}
