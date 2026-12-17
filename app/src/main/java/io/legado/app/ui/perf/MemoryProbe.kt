package io.legado.app.ui.perf

import io.legado.app.ui.perf.contract.PerfTier
import io.legado.app.ui.perf.contract.PerfTierParams

/**
 * 内存三档的判定与降档映射（纯 JVM 层，读数由调用方注入）。
 *
 * 三档口径来源（三段各有出处，不许混成一句"内存别超"）：
 *  1. 阅读缓存 60MB —— 切片-08:59-62「只保留前后各 3 章排版缓存，其余释放，峰值 ≤ 60MB」；
 *  2. 进程峰值 100MB —— 契约索引 D24 行「内存峰值 ≤100MB 三档」（定义权归 26 棒，本线只提供实测侧）；
 *  3. 内置资源 25MB —— 契约索引 D24「包体积内置 ≤25MB 硬上限」（超出须列明细，按需下载不受限）。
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

    /** 进程峰值上限（MB）。 */
    const val PROCESS_PEAK_LIMIT_MB: Int = 100

    /** APK 内置资源上限（MB）。 */
    const val BUILTIN_ASSETS_LIMIT_MB: Int = 25

    /** bench 放行线（MB）：进程峰值 ≤100 判「过」（与 [PROCESS_PEAK_LIMIT_MB] 同口径）。 */
    const val BENCH_PASS_LIMIT_MB: Int = PROCESS_PEAK_LIMIT_MB

    /** bench 待优化线（MB）：100–120 判「待优化」并登记优化项；>120 判「打回」。 */
    const val BENCH_WATCH_LIMIT_MB: Int = 120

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

    /**
     * bench 三档判定结论（切片-21 内存三档：≤100 过 / 100–120 待优化 / >120 打回）。
     * 取代旧版高内存红线；旧口径在代码 / 注释 / 门禁均无残留。
     *
     * @param label 中文结论文案，与 CI 报告行逐字对齐
     */
    enum class BenchVerdict(val label: String) {
        /** ≤100MB：放行。 */
        PASS("过"),

        /** 100–120MB：登记优化项，待优化。 */
        WATCH("待优化"),

        /** >120MB：打回。 */
        REJECT("打回"),

        /** 读数非法（负数 / 缺测）：不进任何一档，不许按超限或正常处理。 */
        INVALID("读数无效"),
    }

    /**
     * 按进程峰值 MB 判 bench 三档：≤[BENCH_PASS_LIMIT_MB] 过；≤[BENCH_WATCH_LIMIT_MB] 待优化；
     * 其余打回；负读数按 [BenchVerdict.INVALID] 兜底。边界取整：100 归过、120 归待优化、121 归打回。
     */
    fun benchVerdict(peakMb: Int): BenchVerdict {
        if (peakMb < 0) return BenchVerdict.INVALID
        return when {
            peakMb <= BENCH_PASS_LIMIT_MB -> BenchVerdict.PASS
            peakMb <= BENCH_WATCH_LIMIT_MB -> BenchVerdict.WATCH
            else -> BenchVerdict.REJECT
        }
    }

    /**
     * 一行 bench 报告：`peakMb=91MB tier=PASS 过`，供 CI bench 报告逐行粘贴。
     * 待优化档附「登记优化项」口径；无效读数不编数值结论。
     */
    fun benchLine(peakMb: Int, verdict: BenchVerdict): String {
        val tail = when (verdict) {
            BenchVerdict.PASS -> verdict.label
            BenchVerdict.WATCH -> "${verdict.label}，登记优化项"
            BenchVerdict.REJECT -> verdict.label
            BenchVerdict.INVALID -> verdict.label
        }
        return "peakMb=${peakMb}MB tier=${verdict.name} $tail"
    }
}
