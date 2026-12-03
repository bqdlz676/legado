package io.legado.app.core.data.health.wire

import io.legado.app.core.data.DataDomain
import io.legado.app.core.data.budget.DeviceBudget
import io.legado.app.core.data.source.ManifestCatalog
import io.legado.app.core.data.source.ManifestEntry

/**
 * 本轮扫描范围编排：把清单条目与设备预算收成一份确定性体检方案。
 *
 * 为什么单列编排：扫描覆盖面不能散在各调用方——首启链路只核主路径域，空闲链路按内存
 * 余量决定全量还是分层抽样；本件只做纯决策（不碰句柄、不读盘、不取时钟），探针与汇总
 * 归 [HealthScanner] / [HealthDigest]。方案两轮同输入逐位一致，不挂随机顺序。
 */

/** 扫描覆盖面三档：全量逐件 / 按域分层抽样 / 只扫首启主路径域。 */
enum class ScanMode {
    /** 清单登记件逐件核对；用于空闲态与验收轮。 */
    FULL,

    /** 每域保底 N 件并强制含最大件；用于内存余量一般的后台体检。 */
    SAMPLE,

    /** 只核首启主路径即刻消费的域；用于启动首轮，不拖住首屏。 */
    BOOT_ONLY,
}

/** 扫描语境：启动首轮 vs 后台空闲；语境先于预算决定档位。 */
enum class ScanContext {
    /** 启动链路触发：主路径优先，不做全库铺开。 */
    BOOT,

    /** 后台空闲 / 手动重检：按设备余量定全量或抽样。 */
    BACKGROUND,
}

/**
 * 一轮体检的入选方案。
 *
 * @param mode 覆盖面档位；与 [selected] 入选口径一一对应。
 * @param domains 本轮要核的域，顺序与 [selected] 键序一致（确定性兜底）。
 * @param selected 各域入选条目；FULL 为全量，SAMPLE 为分层抽样，BOOT_ONLY 为首启域全量。
 * @param reason 档位判定的一句人话依据，供体检页与日志回源。
 */
data class ScanPlan(
    val mode: ScanMode,
    val domains: List<DataDomain>,
    val selected: Map<DataDomain, List<ManifestEntry>>,
    val reason: String,
) {
    /** 本轮入选条目总数；探针按此口径对账。 */
    val totalSelected: Int get() = selected.values.sumOf { it.size }
}

/**
 * 范围决策内核：输入清单目录、设备预算快照与按域摊平的清单条目，出 [ScanPlan]。
 *
 * 档位次序：启动语境直接 [ScanMode.BOOT_ONLY]；后台语境先看预算可信性——预算快照被钳过
 * （[DeviceBudget.sane]=false）说明设备口径不可信，退回抽样而非全量；余量充足才全量。
 * 条目列表由调用方经 `ManifestIndex.entriesByDomain(source)` 摊平传入，本件不重复读清单 JSON。
 */
object HealthScanPlan {

    /**
     * 首启主路径域：启动后第一屏即刻消费的表——正文排版、单字槽字义、人物同名消歧、地名
     * 消歧。星表 / 历法 / 度量 / 星官等派生域不在首启核，留到空闲体检，避免首轮被大表拖住。
     */
    val BOOT_DOMAINS: List<DataDomain> = listOf(
        DataDomain.BOOK,
        DataDomain.DICT,
        DataDomain.PERSON,
        DataDomain.GEO,
    )

    /** 后台语境判定全量的可用字节下限；低于此余量走抽样，不在首轮铺开全库探针。 */
    const val FULL_AVAILABLE_MIN_BYTES: Long = 512L * 1024L * 1024L

    /** 分层抽样每域保底件数；小域不足此数时全量纳入，不硬凑。 */
    const val DEFAULT_MIN_PER_DOMAIN: Int = 3

    /**
     * 定方案。
     *
     * @param catalog 清单目录；仅做登记总量复核，条目明细取 [entries]。
     * @param device 设备内存预算快照；sane=false 时主动收窄覆盖面。
     * @param entries 按域摊平的清单条目（域归一化后的枚举分组）。
     * @param context 扫描语境；BOOT 直接出首启域方案。
     * @param minPerDomain 抽样每域保底件数。
     */
    fun decide(
        catalog: ManifestCatalog,
        device: DeviceBudget,
        entries: Map<DataDomain, List<ManifestEntry>>,
        context: ScanContext = ScanContext.BACKGROUND,
        minPerDomain: Int = DEFAULT_MIN_PER_DOMAIN,
    ): ScanPlan {
        if (context == ScanContext.BOOT) {
            val bootEntries = entries.filterKeys { it in BOOT_DOMAINS }
            return ScanPlan(
                mode = ScanMode.BOOT_ONLY,
                domains = bootEntries.keys.toList(),
                selected = bootEntries.mapValues { (_, list) -> list.sortedBy { it.path } },
                reason = "启动首轮：只核首启主路径域 ${BOOT_DOMAINS.joinToString { it.wire }}",
            )
        }

        if (!device.sane || device.availableBytes < FULL_AVAILABLE_MIN_BYTES) {
            val sampled = entries.mapValues { (_, list) -> sampleDomain(list, minPerDomain) }
            val why = if (!device.sane) {
                "预算快照口径不可信：退回分层抽样，不铺开全库探针"
            } else {
                "可用内存 ${device.availableBytes} 字节低于全量下限，按域分层抽样"
            }
            return ScanPlan(
                mode = ScanMode.SAMPLE,
                domains = sampled.keys.toList(),
                selected = sampled,
                reason = why,
            )
        }

        val full = entries.mapValues { (_, list) -> list.sortedBy { it.path } }
        return ScanPlan(
            mode = ScanMode.FULL,
            domains = full.keys.toList(),
            selected = full,
            reason = "后台空闲且可用内存充足：清单登记 ${catalog.size()} 件全量核对",
        )
    }

    /**
     * 分层抽样：每域先强制纳入最大件，再按路径升序补足保底件数；域内条目不足保底数则全取。
     *
     * 为什么必须含最大件：大表既是首启加载与内存占用的主成本，也是缺件 / 漂移影响面最大的
     * 件；抽样若漏掉最大件，小表全部健康也掩盖不住大表坏掉，体检结论会偏乐观。最大件并列
     * 同字节时按路径升序兜底，保证两轮抽样结果一致。
     */
    fun sampleDomain(entries: List<ManifestEntry>, minPerDomain: Int): List<ManifestEntry> {
        if (entries.size <= minPerDomain) return entries.sortedBy { it.path }
        val largest = entries.maxWith(compareBy({ it.bytes }, { it.path }))
        val rest = entries.filter { it.path != largest.path }.sortedBy { it.path }
        return (listOf(largest) + rest).take(minPerDomain)
    }
}
