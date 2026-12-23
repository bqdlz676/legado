package io.legado.app.core.data.volume

/**
 * D24 架构层 · 内置包体积门禁（总规格 §4.1「内置 APK ≤25MB 硬上限（不含按需下载资源）」）。
 *
 * 口径回源：F-05 包体积——APK 内置部分（dex + so + assets + res 内置部分）≤25MB 硬上限；
 * 超出必须列明细：哪个资源超标、砍哪个；按需下载资源（高程图 / 卫星纹理 / 名物库首批数据 /
 * 字体子集等）走下载通道，不计入 25MB 内置上限，离线首启不依赖未下载资源。
 * 〔口径冲突留痕〕2026-12-16 旧裁定曾放宽到 160MiB，总规格融合定稿 20261218 §4.1 仍为 25MB，
 * 本件以总规格为准；160MiB 旧口径作废。
 *
 * 职责边界：纯函数、零平台依赖，不读盘、不联网；输入资源清单字节数，输出拆解与判定结论。
 * 豁免项必须可逐条指认为按需下载（[AssetEntry.onDemand] = true），不允许把大资源塞进内置
 * 目录规避上限。
 */

/** 内置资源大类；[wire] 为 CI 体积拆解报告里的稳定分组文案。 */
enum class AssetCategory(val wire: String) {
    /** dex / 字节码段。 */
    DEX("dex"),

    /** 原生 so 库。 */
    NATIVE_LIB("so"),

    /** assets 内置资源。 */
    ASSETS("assets"),

    /** res 内置资源。 */
    RES("res"),

    /** 其它未归类内置段。 */
    OTHER("other"),
}

/**
 * 单个资源条目。
 *
 * @param path 资源路径；明细清单按它定位超标项
 * @param category 内置大类
 * @param bytes 占用字节；负值钳 0
 * @param onDemand true = 按需下载大资源，不计入 25MB 内置上限；false = 内置
 * @param disposition 削减去向 / 处置说明；内置超标条目必填，未填由报告标「待登记」
 */
data class AssetEntry(
    val path: String,
    val category: AssetCategory,
    val bytes: Long,
    val onDemand: Boolean = false,
    val disposition: String = "",
)

/** 体积结论：放行 / 超内置上限。 */
enum class VolumeVerdict {
    /** 内置总量在上限内。 */
    PASS,

    /** 内置总量超限；明细清单为出包必备产物，未出齐不得出包。 */
    OVER_LIMIT,
}

/**
 * 一次体积拆解的完整结论。
 *
 * @param builtInEntries 内置条目（非豁免），按字节降序、路径升序排列
 * @param exemptEntries 按需下载豁免条目；单独成清单可枚举
 * @param builtInBytes 内置合计字节
 * @param exemptBytes 豁免合计字节（不计入上限）
 * @param limitBytes 内置上限字节
 * @param overBytes 超出上限的字节；未超限为 0
 * @param overEntries 超标明细：超限时为内置条目按字节降序清单，供逐条登记路径 / 大小 / 去向；
 *   放行时为空
 * @param verdict 判定结论
 */
data class VolumeReport(
    val builtInEntries: List<AssetEntry>,
    val exemptEntries: List<AssetEntry>,
    val builtInBytes: Long,
    val exemptBytes: Long,
    val limitBytes: Long,
    val overBytes: Long,
    val overEntries: List<AssetEntry>,
    val verdict: VolumeVerdict,
) {
    /** 内置是否超限。 */
    val overLimit: Boolean get() = verdict == VolumeVerdict.OVER_LIMIT
}

/**
 * 体积拆解与 ≤25MB 判定内核（纯函数）。
 *
 * 排序兜底：字节降序；同字节按路径升序，保证同输入两次拆解逐序一致。入参集合另建容器，
 * 不改写调用方原清单。
 */
object PackageBudget {

    /** 内置硬上限 25MB（按 1024 口径；总规格 §4.1，2026-12-18 定稿）；按需下载资源不受此限。 */
    const val LIMIT_BYTES: Long = 25L * 1024L * 1024L

    /**
     * 拆解资源清单并判定内置是否超限。
     *
     * @param entries 资源清单；空清单返回内置 0、放行的空拆解
     * @param limitBytes 内置上限；默认 [LIMIT_BYTES]
     */
    fun evaluate(entries: List<AssetEntry>, limitBytes: Long = LIMIT_BYTES): VolumeReport {
        val normalized = entries.map { it.copy(bytes = it.bytes.coerceAtLeast(0L)) }

        val builtIn = normalized.filterNot { it.onDemand }
            .sortedWith(compareByDescending<AssetEntry> { it.bytes }.thenBy { it.path })
        val exempt = normalized.filter { it.onDemand }
            .sortedWith(compareByDescending<AssetEntry> { it.bytes }.thenBy { it.path })

        val builtInBytes = builtIn.sumOf { it.bytes }
        val exemptBytes = exempt.sumOf { it.bytes }
        val overBytes = (builtInBytes - limitBytes).coerceAtLeast(0L)
        val verdict = if (overBytes > 0L) VolumeVerdict.OVER_LIMIT else VolumeVerdict.PASS

        return VolumeReport(
            builtInEntries = builtIn,
            exemptEntries = exempt,
            builtInBytes = builtInBytes,
            exemptBytes = exemptBytes,
            limitBytes = limitBytes,
            overBytes = overBytes,
            overEntries = if (verdict == VolumeVerdict.OVER_LIMIT) builtIn else emptyList(),
            verdict = verdict,
        )
    }

    /**
     * 一行摘要：内置 / 豁免合计、上限、超出字节与判定；供 CI 体积报告总览。
     * 超标条目逐条去向不在此汇总，明细读 [VolumeReport.overEntries]。
     */
    fun summarize(report: VolumeReport): String {
        val head = "内置 ${report.builtInBytes} 字节 / 豁免 ${report.exemptBytes} 字节"
        val tail = if (report.overLimit) {
            "超上限 ${report.overBytes} 字节，明细 ${report.overEntries.size} 条待登记削减去向"
        } else {
            "在上限 ${report.limitBytes} 字节内，放行"
        }
        return "$head；$tail"
    }
}
