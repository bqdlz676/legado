package io.legado.app.core.sky

import io.legado.app.core.sky.FieldAllocationContract.AllocationEntry
import io.legado.app.core.sky.FieldAllocationContract.AllocationResult
import io.legado.app.core.sky.FieldAllocationContract.AuditReport
import io.legado.app.core.sky.FieldAllocationContract.RegionEntry
import io.legado.app.core.sky.FieldAllocationContract.ViewScheme
/**
 * 星空天象层 · 二十八宿 ↔ 州域分野双向映射与高亮闭环裁决内核（纯 JVM 纯函数：
 * 不读时钟、不联网、不读文件、不取随机、不内置中文展示句，只出 id 与文案键）。
 *
 * 选中宿 → 分野州列表 + 每州脉冲目标 id + 州名 / 古国文案键；选中州 → 分野宿列表
 * + 高亮目标集合（宿 id 集 + 州 id 集）+ 宿名文案键；两向回环自检是否构成闭环。
 *
 * 职责边界：宿序 / 宿名 / 黄经落宿归 [TwentyEightMansionsContract]（既有件，只读其 code
 * 口径，不修改）；本件不绘制、不碰画布 / 图层、不解析 assets 分野表（切片-26:188）。
 * 文案只出键（`region.<id>.name` / `mansion.<id>.name` / `state.<id>`），中文句交上层 i18n。
 *
 * 规格回源：判据 3（切片-26:155，规格:313）点井宿→雍州脉冲+州名、点雍州→井鬼高亮；
 * schema（切片-26:231，规格:136）asterismId / regionName / stateName(可空) / source / isVariant；
 * 分野表取公版原文逐条标源（切片-26:224，规格:129）。内置表史源为《史记·天官书》卷二十七
 * 正义引《星经》通行十二州口径，异说留 `isVariant` 位。
 *
 * 边界口径：宿 / 州 id 未知、空表、重复映射、一宿对多州、宿全覆盖而州缺一、跨州超限、
 * 清单外宿 id，一律 sealed 降级分支带回缺失清单，绝不抛异常；输出按二十八宿稳定序与
 * 州表登记序，禁哈希遍历序。
 */
interface FieldAllocationContract {

    /** 视图体系：星官（分野主体系）/ 星座（辅助参考层）；映射不随体系改写，仅透传口径。 */
    enum class ViewScheme { XINGGUAN, CONSTELLATION }

    /**
     * 单条分野链接（对齐 schema `field_allocation`，切片-26:231）。
     *
     * @param mansionId 宿 id，与既有宿表 code 同位。
     * @param regionId 州域 id（拼音键，如 `yongzhou`）。
     * @param stateKey 古国 / 方国文案键（如 `state.qin`）；无古国归属时空串。
     * @param source 出处一行：史源条目 + 锚点，或「兜底 + 理由」。
     * @param isVariant 异说口径；主映射 false，「一作」另说 true。
     */
    data class AllocationEntry(
        val mansionId: String,
        val regionId: String,
        val stateKey: String,
        val source: String,
        val isVariant: Boolean,
    )

    /** 州域登记。@param nameKey 州名文案键（上层 i18n 解析，本件不出中文句）。 */
    data class RegionEntry(
        val regionId: String,
        val nameKey: String,
    )

    /** 宿命中某一州的裁决结果。 */
    data class RegionHit(
        val regionId: String,
        val nameKey: String,
        /** 脉冲目标 id：上层脉冲 / 高亮以此为靶，口径 `region:<regionId>`。 */
        val pulseTargetId: String,
        /** 本州挂载的古国文案键（去重保序，空串剔除）。 */
        val stateKeys: List<String>,
        /** 本州反向挂载的全部宿 id（按二十八宿稳定序），供回环与高亮复用。 */
        val linkedMansionIds: List<String>,
    )

    /** 州命中某一宿的裁决结果。 */
    data class MansionHit(
        val mansionId: String,
        val nameKey: String,
        /** 本宿归属州 id 列表（按州表登记序；跨州异说多条全量带回）。 */
        val regionIds: List<String>,
        val stateKey: String,
    )

    /** 高亮目标集合：宿 id 集 + 州 id 集，顺序均稳定。 */
    data class HighlightSet(
        val mansionIds: List<String>,
        val regionIds: List<String>,
    )

    /**
     * 封闭结论：宿命中州 / 州命中宿 / 闭环自检 / 未知宿 / 未知州 / 空表 / 表不合规。
     * 互斥，禁 `null` 兜底；各分支带回理由或缺失清单，不就近猜测、不静默择一。
     */
    sealed interface AllocationResult {

        /**
         * 选中宿：推出分野州列表。
         *
         * @param regions 命中州（按州表登记序；跨州超限时仅留前 [maxCrossRegion] 个）。
         * @param allowCrossRegion 本次是否放行跨州高亮。
         * @param cappedCrossRegion 是否因跨州超限而裁剪（true 时尾部州未带入结论）。
         */
        data class FromMansion(
            val mansionId: String,
            val regions: List<RegionHit>,
            val scheme: ViewScheme,
            val allowCrossRegion: Boolean,
            val cappedCrossRegion: Boolean,
        ) : AllocationResult

        /** 选中州：推出分野宿列表与高亮集合（点雍州→井鬼高亮，切片-26:155）。 */
        data class FromRegion(
            val regionId: String,
            val regionNameKey: String,
            val mansions: List<MansionHit>,
            val highlight: HighlightSet,
            val scheme: ViewScheme,
        ) : AllocationResult

        /** 两向闭环自检：宿 ↔ 州是否互相指回。@param consistent true = 回环成立。 */
        data class ClosedLoop(
            val mansionId: String,
            val regionId: String,
            val consistent: Boolean,
            val reasons: List<String>,
        ) : AllocationResult

        /** 宿 id 未知：不在二十八宿清单、也不在分野表内。 */
        data class UnknownMansion(val mansionId: String, val reason: String) : AllocationResult

        /** 州 id 未知：不在州表、也未被任何分野链接引用。 */
        data class UnknownRegion(val regionId: String, val reason: String) : AllocationResult

        /** 分野表为空：无可归属宿 / 州。 */
        data class EmptyTable(val reason: String) : AllocationResult

        /**
         * 表不合规：自检发现缺宿 / 孤儿州 / 清单外宿 / 重复链接，带回清单后降级，不抛异常。
         */
        data class InvalidTable(
            val missingMansions: List<String>,
            val orphanRegions: List<String>,
            val orphanMansions: List<String>,
            val duplicatedLinks: List<String>,
            val reason: String,
        ) : AllocationResult
    }

    /** 表完整性自检报告。 */
    data class AuditReport(
        val missingMansions: List<String>,
        val orphanRegions: List<String>,
        val orphanMansions: List<String>,
        val duplicatedLinks: List<String>,
        val closed: Boolean,
    )

    /** 规则与常量表单一来源；纯函数，阈值集中此处，供单测逐例核对。 */
    object Contract {

        /** 二十八宿数目（对齐既有宿表 MANSION_COUNT）。 */
        const val MANSION_COUNT: Int = 28

        /**
         * 跨州高亮默认上限（兜底）：一宿归属多州时默认只放行主归属一州；规格未给跨州
         * 阈值（切片-26 未列），取 1 与「每屏一个焦点」P2 口径对齐，理由见报告参数表。
         */
        const val DEFAULT_MAX_CROSS_REGION: Int = 1

        /** 二十八宿权威宿序：只读复用既有宿表 code 口径，本件不重做宿序。 */
        val MANSION_IDS: List<String> =
            TwentyEightMansionsContract.Contract.TABLE.map { it.code }

        /** 内置州表：十二分野州域（《史记·天官书》卷二十七正义引《星经》口径兜底）。 */
        val REGIONS: List<RegionEntry> = listOf(
            RegionEntry("yanzhou", "region.yanzhou.name"),
            RegionEntry("yuzhou", "region.yuzhou.name"),
            RegionEntry("youzhou", "region.youzhou.name"),
            RegionEntry("yangzhou", "region.yangzhou.name"),
            RegionEntry("qingzhou", "region.qingzhou.name"),
            RegionEntry("bingzhou", "region.bingzhou.name"),
            RegionEntry("xuzhou", "region.xuzhou.name"),
            RegionEntry("jizhou", "region.jizhou.name"),
            RegionEntry("yizhou", "region.yizhou.name"),
            RegionEntry("yongzhou", "region.yongzhou.name"),
            RegionEntry("sanhe", "region.sanhe.name"),
            RegionEntry("jingzhou", "region.jingzhou.name"),
        )

        /** 史源锚点前缀：《史记·天官书》卷二十七正义引《星经》通行十二州分野。 */
        private const val SOURCE_SHIJI: String =
            "史记·天官书卷二十七 正义引《星经》（guoxue123:027）；切片-26:224 公版兜底"

        /** 内置分野对照表：一宿对一主州；行序锚定二十八宿稳定序，便于逐行核对。 */
        val TABLE: List<AllocationEntry> = listOf(
            AllocationEntry("jiao", "yanzhou", "state.zheng", "$SOURCE_SHIJI；角亢·郑·兖州", false),
            AllocationEntry("kang", "yanzhou", "state.zheng", "$SOURCE_SHIJI；角亢·郑·兖州", false),
            AllocationEntry("di", "yuzhou", "state.song", "$SOURCE_SHIJI；氐房心·宋·豫州", false),
            AllocationEntry("fang", "yuzhou", "state.song", "$SOURCE_SHIJI；氐房心·宋·豫州", false),
            AllocationEntry("xin", "yuzhou", "state.song", "$SOURCE_SHIJI；氐房心·宋·豫州", false),
            AllocationEntry("wei", "youzhou", "state.yan", "$SOURCE_SHIJI；尾箕·燕·幽州", false),
            AllocationEntry("ji", "youzhou", "state.yan", "$SOURCE_SHIJI；尾箕·燕·幽州", false),
            AllocationEntry("dou", "yangzhou", "state.wuyue", "$SOURCE_SHIJI；斗牛女·吴越·扬州", false),
            AllocationEntry("niu", "yangzhou", "state.wuyue", "$SOURCE_SHIJI；斗牛女·吴越·扬州", false),
            AllocationEntry("nv", "yangzhou", "state.wuyue", "$SOURCE_SHIJI；斗牛女·吴越·扬州", false),
            AllocationEntry("xu", "qingzhou", "state.qi", "$SOURCE_SHIJI；须女虚·齐·青州", false),
            AllocationEntry("wei2", "bingzhou", "state.wei", "$SOURCE_SHIJI；危室壁·卫·并州", false),
            AllocationEntry("shi", "bingzhou", "state.wei", "$SOURCE_SHIJI；危室壁·卫·并州", false),
            AllocationEntry("bi", "bingzhou", "state.wei", "$SOURCE_SHIJI；危室壁·卫·并州", false),
            AllocationEntry("kui", "xuzhou", "state.lu", "$SOURCE_SHIJI；奎娄·鲁·徐州", false),
            AllocationEntry("lou", "xuzhou", "state.lu", "$SOURCE_SHIJI；奎娄·鲁·徐州", false),
            AllocationEntry("wei3", "jizhou", "state.zhao", "$SOURCE_SHIJI；胃昴毕·赵·冀州", false),
            AllocationEntry("mao", "jizhou", "state.zhao", "$SOURCE_SHIJI；胃昴毕·赵·冀州", false),
            AllocationEntry("bi2", "jizhou", "state.zhao", "$SOURCE_SHIJI；胃昴毕·赵·冀州", false),
            AllocationEntry("zi", "yizhou", "state.weijin", "$SOURCE_SHIJI；觜参·魏(晋)·益州", false),
            AllocationEntry("shen", "yizhou", "state.weijin", "$SOURCE_SHIJI；觜参·魏(晋)·益州", false),
            AllocationEntry("jing", "yongzhou", "state.qin",
                "切片-26:155 判据3 井宿·秦·雍州；$SOURCE_SHIJI", false),
            AllocationEntry("gui", "yongzhou", "state.qin",
                "切片-26:155 判据3 鬼宿·秦·雍州；$SOURCE_SHIJI", false),
            AllocationEntry("liu", "sanhe", "state.zhou", "$SOURCE_SHIJI；柳星张·周·三河", false),
            AllocationEntry("xing", "sanhe", "state.zhou", "$SOURCE_SHIJI；柳星张·周·三河", false),
            AllocationEntry("zhang", "sanhe", "state.zhou", "$SOURCE_SHIJI；柳星张·周·三河", false),
            AllocationEntry("yi", "jingzhou", "state.chu", "$SOURCE_SHIJI；翼轸·楚·荆州", false),
            AllocationEntry("zhen", "jingzhou", "state.chu", "$SOURCE_SHIJI；翼轸·楚·荆州", false),
        )

        /**
         * 表完整性自检：28 宿全覆盖 / 州集合闭合 / 孤儿宿 / 重复链接。纯函数，不抛异常。
         */
        fun audit(
            table: List<AllocationEntry> = TABLE,
            regions: List<RegionEntry> = REGIONS,
        ): AuditReport {
            if (table.isEmpty()) {
                return AuditReport(
                    missingMansions = MANSION_IDS,
                    orphanRegions = regions.map { it.regionId },
                    orphanMansions = emptyList(),
                    duplicatedLinks = emptyList(),
                    closed = false,
                )
            }
            val linkedMansions = table.map { it.mansionId }.toSet()
            val linkedRegions = table.map { it.regionId }.toSet()
            val knownRegions = regions.map { it.regionId }.toSet()

            val missingMansions = MANSION_IDS.filter { it !in linkedMansions }
            val orphanRegions = regions.map { it.regionId }.filter { it !in linkedRegions }
            val orphanMansions = table.map { it.mansionId }.distinct().filter { it !in MANSION_IDS }

            val linkCounts = table.groupingBy { "${it.mansionId}->${it.regionId}" }.eachCount()
            val duplicatedLinks = linkCounts.filterValues { it > 1 }.keys.sorted()

            val closed = missingMansions.isEmpty() && orphanRegions.isEmpty() &&
                orphanMansions.isEmpty() && duplicatedLinks.isEmpty() &&
                linkedRegions.all { it in knownRegions }
            return AuditReport(
                missingMansions = missingMansions,
                orphanRegions = orphanRegions,
                orphanMansions = orphanMansions,
                duplicatedLinks = duplicatedLinks,
                closed = closed,
            )
        }

        /**
         * 选中宿 → 分野州列表裁决入口。纯函数确定性，不读时钟 / 网络 / 文件。
         *
         * @param allowCrossRegion 是否放行跨州多州高亮；false 时只取主映射（非异说首条）。
         * @param maxCrossRegion 跨州上限；超出部分裁剪并置 `cappedCrossRegion`。
         */
        fun lookupMansion(
            mansionId: String,
            scheme: FieldAllocationContract.ViewScheme = FieldAllocationContract.ViewScheme.XINGGUAN,
            allowCrossRegion: Boolean = false,
            maxCrossRegion: Int = DEFAULT_MAX_CROSS_REGION,
            table: List<AllocationEntry> = TABLE,
            regions: List<RegionEntry> = REGIONS,
        ): AllocationResult {
            if (table.isEmpty()) return AllocationResult.EmptyTable("分野表为空，无可归属的宿与州域")
            val report = audit(table, regions)
            if (!report.closed) return toInvalidTable(report)
            if (mansionId !in MANSION_IDS && table.none { it.mansionId == mansionId }) {
                return AllocationResult.UnknownMansion(
                    mansionId, "宿 id「$mansionId」不在二十八宿清单与分野表内",
                )
            }

            val entries = table.filter { it.mansionId == mansionId }
            val chosen = when {
                allowCrossRegion -> entries
                else -> entries.filter { !it.isVariant }.ifEmpty { entries.take(1) }
            }
            val regionIds = stableRegionOrder(chosen.map { it.regionId }, regions)

            val capped = maxCrossRegion >= 0 && regionIds.size > maxCrossRegion
            val effectiveRegions = if (capped) regionIds.take(maxCrossRegion) else regionIds

            val regionHits = effectiveRegions.map { regionId ->
                val regionEntries = chosen.filter { it.regionId == regionId }
                val stateKeys = regionEntries.map { it.stateKey }
                    .filter { it.isNotEmpty() }.distinct()
                val linked = stableMansionOrder(
                    table.filter { it.regionId == regionId }.map { it.mansionId },
                )
                RegionHit(
                    regionId = regionId,
                    nameKey = regionNameKey(regionId, regions),
                    pulseTargetId = "region:$regionId",
                    stateKeys = stateKeys,
                    linkedMansionIds = linked,
                )
            }
            return AllocationResult.FromMansion(
                mansionId = mansionId,
                regions = regionHits,
                scheme = scheme,
                allowCrossRegion = allowCrossRegion,
                cappedCrossRegion = capped,
            )
        }

        /** 选中州 → 分野宿列表与高亮集合裁决入口（点雍州→井鬼高亮，切片-26:155）。 */
        fun lookupRegion(
            regionId: String,
            scheme: FieldAllocationContract.ViewScheme = FieldAllocationContract.ViewScheme.XINGGUAN,
            table: List<AllocationEntry> = TABLE,
            regions: List<RegionEntry> = REGIONS,
        ): AllocationResult {
            if (table.isEmpty()) return AllocationResult.EmptyTable("分野表为空，无可归属的宿与州域")
            val report = audit(table, regions)
            if (!report.closed) return toInvalidTable(report)
            val registered = regions.any { it.regionId == regionId }
            if (!registered && table.none { it.regionId == regionId }) {
                return AllocationResult.UnknownRegion(
                    regionId, "州 id「$regionId」不在州表与分野链接内",
                )
            }

            val entries = table.filter { it.regionId == regionId }
            val mansionIds = stableMansionOrder(entries.map { it.mansionId })
            val mansionHits = mansionIds.map { mid ->
                val midEntries = entries.filter { it.mansionId == mid }
                MansionHit(
                    mansionId = mid,
                    nameKey = "mansion.$mid.name",
                    regionIds = stableRegionOrder(midEntries.map { it.regionId }, regions),
                    stateKey = midEntries.firstOrNull { it.stateKey.isNotEmpty() }?.stateKey.orEmpty(),
                )
            }
            val highlight = HighlightSet(
                mansionIds = mansionIds,
                regionIds = listOf(regionId),
            )
            return AllocationResult.FromRegion(
                regionId = regionId,
                regionNameKey = regionNameKey(regionId, regions),
                mansions = mansionHits,
                highlight = highlight,
                scheme = scheme,
            )
        }

        /** 两向闭环自检：宿归此州，且此州挂此宿，回环成立。纯函数，不抛异常。 */
        fun checkClosedLoop(
            mansionId: String,
            regionId: String,
            table: List<AllocationEntry> = TABLE,
        ): AllocationResult.ClosedLoop {
            val mansionRegions = table.filter { it.mansionId == mansionId }.map { it.regionId }.toSet()
            val regionMansions = table.filter { it.regionId == regionId }.map { it.mansionId }.toSet()
            val down = regionId in mansionRegions
            val back = mansionId in regionMansions
            val reasons = buildList {
                if (down) add("宿 $mansionId 归属州 $regionId") else add("宿 $mansionId 不归属州 $regionId")
                if (back) add("州 $regionId 挂载宿 $mansionId") else add("州 $regionId 未挂载宿 $mansionId")
            }
            return AllocationResult.ClosedLoop(
                mansionId = mansionId,
                regionId = regionId,
                consistent = down && back,
                reasons = reasons,
            )
        }

        /** 按二十八宿稳定序排列宿 id；清单外 id 附尾部按入参序，保确定性。 */
        private fun stableMansionOrder(ids: List<String>): List<String> {
            val rank = MANSION_IDS.withIndex().associate { (i, id) -> id to i }
            val known = ids.distinct().filter { it in rank }.sortedBy { rank.getValue(it) }
            val unknown = ids.distinct().filter { it !in rank }
            return known + unknown
        }

        /** 按州表登记序排列州 id；表外 id 附尾部按入参序，保确定性。 */
        private fun stableRegionOrder(ids: List<String>, regions: List<RegionEntry>): List<String> {
            val rank = regions.withIndex().associate { (i, r) -> r.regionId to i }
            val known = ids.distinct().filter { it in rank }.sortedBy { rank.getValue(it) }
            val unknown = ids.distinct().filter { it !in rank }
            return known + unknown
        }

        /** 州名文案键：州表登记取登记键；表外按 `region.<id>.name` 兜底键。 */
        private fun regionNameKey(regionId: String, regions: List<RegionEntry>): String =
            regions.firstOrNull { it.regionId == regionId }?.nameKey ?: "region.$regionId.name"

        /** 不合规报告 → sealed [AllocationResult.InvalidTable] 降级分支。 */
        private fun toInvalidTable(report: AuditReport): AllocationResult.InvalidTable =
            AllocationResult.InvalidTable(
                missingMansions = report.missingMansions,
                orphanRegions = report.orphanRegions,
                orphanMansions = report.orphanMansions,
                duplicatedLinks = report.duplicatedLinks,
                reason = "分野表自检未闭合：缺宿 ${report.missingMansions.size}、" +
                    "孤儿州 ${report.orphanRegions.size}、清单外宿 ${report.orphanMansions.size}、" +
                    "重复链接 ${report.duplicatedLinks.size}",
            )
    }
}

/**
 * 分野双向映射纯函数门面（归功能侧）：规则收口在 [FieldAllocationContract.Contract]，
 * 本对象只做门面转发。写法口径同 sky 既有门面：全限定嵌套类型，不裸写、不 typealias 绕行。
 */
object FieldAllocationAdvisor : FieldAllocationContract {

    /** 选中宿门面：委托 [FieldAllocationContract.Contract.lookupMansion]，纯函数无附加状态。 */
    fun lookupMansion(
        mansionId: String,
        scheme: FieldAllocationContract.ViewScheme = FieldAllocationContract.ViewScheme.XINGGUAN,
        allowCrossRegion: Boolean = false,
        maxCrossRegion: Int = FieldAllocationContract.Contract.DEFAULT_MAX_CROSS_REGION,
        table: List<FieldAllocationContract.AllocationEntry> = FieldAllocationContract.Contract.TABLE,
        regions: List<FieldAllocationContract.RegionEntry> = FieldAllocationContract.Contract.REGIONS,
    ): FieldAllocationContract.AllocationResult = FieldAllocationContract.Contract.lookupMansion(
        mansionId, scheme, allowCrossRegion, maxCrossRegion, table, regions,
    )

    /** 选中州门面：委托 [FieldAllocationContract.Contract.lookupRegion]。 */
    fun lookupRegion(
        regionId: String,
        scheme: FieldAllocationContract.ViewScheme = FieldAllocationContract.ViewScheme.XINGGUAN,
        table: List<FieldAllocationContract.AllocationEntry> = FieldAllocationContract.Contract.TABLE,
        regions: List<FieldAllocationContract.RegionEntry> = FieldAllocationContract.Contract.REGIONS,
    ): FieldAllocationContract.AllocationResult = FieldAllocationContract.Contract.lookupRegion(regionId, scheme, table, regions)

    /** 闭环自检门面：委托 [FieldAllocationContract.Contract.checkClosedLoop]。 */
    fun checkClosedLoop(
        mansionId: String,
        regionId: String,
        table: List<FieldAllocationContract.AllocationEntry> = FieldAllocationContract.Contract.TABLE,
    ): FieldAllocationContract.AllocationResult.ClosedLoop = FieldAllocationContract.Contract.checkClosedLoop(mansionId, regionId, table)

    /** 表完整性自检门面：委托 [FieldAllocationContract.Contract.audit]。 */
    fun audit(
        table: List<FieldAllocationContract.AllocationEntry> = FieldAllocationContract.Contract.TABLE,
        regions: List<FieldAllocationContract.RegionEntry> = FieldAllocationContract.Contract.REGIONS,
    ): FieldAllocationContract.AuditReport = FieldAllocationContract.Contract.audit(table, regions)
}
