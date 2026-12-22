package io.legado.app.ui.perf

import io.legado.app.ui.perf.contract.PerfTier
import io.legado.app.ui.perf.contract.PerfTierParams

/**
 * 内存与包体红线的判定与降档映射（纯 JVM 层，读数由调用方注入）。
 *
 * 口径来源（三段各有出处，不许混成一句"别超"）：
 *  1. 阅读缓存 60MB —— 切片-08:59-62「只保留前后各 3 章排版缓存，其余释放，峰值 ≤ 60MB」；
 *  2. 进程峰值 180MB PSS —— 总规格 §4.1「双引擎峰值 ≤180MB 硬红线」（PSS 总值，不含 GL 显存）；
 *  3. 内置资源 25MB —— 总规格 §4.1「内置 APK ≤25MB 硬上限（不含按需下载资源）」。
 * 〔口径冲突留痕〕旧 100MB 进程峰值 / 160MiB 内置资源为 2026-12-16 旧裁定，已由总规格
 * 20261218 定稿取代，本件不再保留旧值。
 *
 * 为什么读数靠注入：本仓沙箱无 Android 设备，`Debug.MemoryInfo` / `Runtime` 只有真机有意义。
 * 把"取数"和"判定"拆开，判定部分就能在纯 JVM 单测里逐档断言；真机侧只做一次注入。
 *
 * 为什么降档只挂已有参数：降档不许成为第二套 UI 逻辑。命中任何一档，只允许改
 * `PerfTierParams.PARTICLE_SCALE_*` 这类已经存在的粒子密度系数，以及预取窗口这类已有配置；
 * 新增布尔散落到各页面，等于把"降档"变成二十处 if，下次谁都不敢删。
 */
object MemoryProbe {

    /** 阅读缓存上限（MB）。 */
    const val READING_CACHE_LIMIT_MB: Int = 60

    /** 进程峰值上限（MB，PSS 口径，总规格 §4.1）。 */
    const val PROCESS_PEAK_LIMIT_MB: Int = 180

    /** APK 内置资源上限（25MB 口径，整数 MB 档；总规格 §4.1）。 */
    const val BUILTIN_ASSETS_LIMIT_MB: Int = 25

    /** 三档。 */
    enum class Kind(val label: String, val limitMb: Int) {
        READING_CACHE("阅读缓存（前后各 3 章）", READING_CACHE_LIMIT_MB),
        PROCESS_PEAK("进程峰值", PROCESS_PEAK_LIMIT_MB),
        BUILTIN_ASSETS("内置资源（APK 内）", BUILTIN_ASSETS_LIMIT_MB),
    }

    /**
     * 一档的命中结果。
     *
     * @param usedMb 实测占用；负数 / 非法值按"读数无效"处理，不参与判定（[valid] = false）
     * @param over 是否超限
     * @param ratio 占用比例（读数无效时为 0）
     */
    data class Reading(
        val kind: Kind,
        val usedMb: Int,
        val valid: Boolean,
        val over: Boolean,
        val ratio: Float,
    )

    /**
     * 判定一档。读数无效（负数）时不抛异常、不判超限，只标 invalid——
     * 把一次坏读数当成超限会误降档，把坏读数当成正常又会让阈值失效，所以单独标出来。
     */
    fun check(kind: Kind, usedMb: Int): Reading {
        if (usedMb < 0) return Reading(kind, usedMb, valid = false, over = false, ratio = 0f)
        val ratio = usedMb.toFloat() / kind.limitMb
        return Reading(kind, usedMb, valid = true, over = usedMb > kind.limitMb, ratio = ratio)
    }

    /**
     * 命中档位对应的粒子密度系数：命中阅读缓存档或进程峰值档 → 降到 MID（0.6）；
     * 两档同时命中 → 降到 LOW（0.0）。这是"只降档不砍功能"的落点：
     * 粒子是装饰，密度降了功能一件没少；分辨率、线宽、字号、颜色都不许动。
     */
    fun particleScaleFor(overHeavy: Int): Float = when {
        overHeavy <= 0 -> PerfTierParams.PARTICLE_SCALE_HIGH
        overHeavy == 1 -> PerfTierParams.PARTICLE_SCALE_MID
        else -> PerfTierParams.PARTICLE_SCALE_LOW
    }

    /**
     * 由内存读数推导运行档位：三档全未超 → HIGH；命中一档 → MID；命中两档及以上 → LOW。
     * 与 `perfTierOf(p90, memMb)` 的帧率档并行，两者取更保守的一个（由渲染层用 `min` 合并）。
     */
    fun tierFor(readings: List<Reading>): PerfTier {
        val overCount = readings.count { it.valid && it.over }
        return when {
            overCount == 0 -> PerfTier.HIGH
            overCount == 1 -> PerfTier.MID
            else -> PerfTier.LOW
        }
    }

    /** 三档一次的完整巡检（供真机导出一行日志）。 */
    fun sweep(readingCacheMb: Int, processPeakMb: Int, builtinAssetsMb: Int): List<Reading> =
        listOf(
            check(Kind.READING_CACHE, readingCacheMb),
            check(Kind.PROCESS_PEAK, processPeakMb),
            check(Kind.BUILTIN_ASSETS, builtinAssetsMb),
        )

    /** 一行文本：`60/60MB 0.98 OK` 这种，便于 logcat 与复测记录逐行粘贴。 */
    fun line(r: Reading): String {
        val state = when {
            !r.valid -> "读数无效"
            r.over -> "超限"
            else -> "OK"
        }
        return "${r.kind.label} ${r.usedMb}/${r.kind.limitMb}MB ${"%.2f".format(r.ratio)} $state"
    }
}
