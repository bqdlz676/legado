package io.legado.app.core.data.parse

import io.legado.app.core.data.AssetReader
import io.legado.app.core.data.DataAssetRegistry
import io.legado.app.core.data.DataDomain
import io.legado.app.core.data.source.AssetResolver

/**
 * 度量衡与历代货币查询内核（纯 JVM、确定性、零平台依赖；不读盘、不联网、不取时钟随机）。
 *
 * 职责边界：
 *  - 度量衡只做「同名单位 → 基准单位值」线性换算；跨基准量纲（长度 ↔ 面积 / 重量）
 *  不硬折算，返回 null；不按古制步数反推缺失单位。
 *  - 货币条目只做检索（钱名 / 朝代）；文 / 贯、两 / 铢进位走传统常量，不随币值浮动。
 *
 * 口径回源：
 *  - `entity/measure.tsv`：name / kind / dynasty / value_in_base / base_unit / note / confidence，实测 270 行；
 *  - `entity/currency.tsv`：name / dynasty / start_year / end_year / material / unit / ratio_note / confidence，实测 170 行。
 *
 * 边界：数值 / 坐标式脏行进坏行统计；年份缺考填 `-` 落 null；未知单位 / 未知钱名返 null；
 * 输出排序走显式比较器，禁哈希遍历序参与结果。
 */

/** 度量衡条目：一个古制单位折合多少基准单位（base_unit）。 */
data class MeasureEntry(
    val name: String,
    val kind: String,
    val dynasty: String,
    val valueInBase: Double,
    val baseUnit: String,
    val note: String?,
    val confidence: String?,
)

/** 钱币条目：朝代通行区间 / 材质 / 单位；ratio_note 记钱重 / 当值 / 换算背景。 */
data class CurrencyEntry(
    val name: String,
    val dynasty: String,
    val startYear: Int?,
    val endYear: Int?,
    val material: String,
    val unit: String,
    val ratioNote: String?,
    val confidence: String?,
)

/**
 * 度量衡 + 货币查询表：条目经构造注入；生产经 [fromRegistry] 接注册表句柄，
 * 测试经 [fromText] 注入内联样本，两条路径共用同一套解析与查询口径。
 */
class MeasureCurrencyTables(
    private val measures: List<MeasureEntry>,
    private val coins: List<CurrencyEntry>,
) {
    /** 单位名 → 度量衡条目；重名后写覆盖（源表同名异制属脏数据，索引取末条）。 */
    private val measureByName: Map<String, MeasureEntry> = measures.associateBy { it.name }

    /** 钱名 → 钱币条目；重名后写覆盖。 */
    private val coinByName: Map<String, CurrencyEntry> = coins.associateBy { it.name }

    /** 已装载条目数（表名 → 行数）；供接线层 / 测试对账契约 minRows。 */
    val loaded: Map<String, Int> = mapOf("measure" to measures.size, "currency" to coins.size)

    /** 坏行数（数值非法 / 必填空值）；构造时快照。 */
    val skipped: Map<String, Int> = skippedCounts.toMap()

    /** 查度量衡条目：未知单位返回 null。 */
    fun measureOf(name: String): MeasureEntry? = measureByName[name]

    /** 查钱币条目：未知钱名返回 null。 */
    fun coinOf(name: String): CurrencyEntry? = coinByName[name]

    /** 按朝代检索钱币：朝代名包含匹配；按钱名升序、单位次序兜底；无记录返空表。 */
    fun coinsInDynasty(dynasty: String): List<CurrencyEntry> = coins
        .filter { it.dynasty.contains(dynasty) }
        .sortedWith(compareBy({ it.name }, { it.unit }))

    /**
     * 线性换算：[value] 个 [from] 单位折成 [to] 单位。
     * 换算链：from → 基准单位（× valueInBase）→ to（÷ valueInBase）。
     * 边界：未知单位 / 基准量纲不符（baseUnit 不同）/ 非正基准值 → 返回 null，不硬折算。
     */
    fun convert(value: Double, from: String, to: String): Double? {
        val a = measureByName[from] ?: return null
        val b = measureByName[to] ?: return null
        if (a.baseUnit != b.baseUnit) return null
        if (a.valueInBase <= 0 || b.valueInBase <= 0) return null
        return value * a.valueInBase / b.valueInBase
    }

    companion object {
        /** 一贯 = 一千文（历代铜钱币制口径；银 / 纸币另计，不在本常量内）。 */
        const val WEN_PER_GUAN: Double = 1000.0

        /** 一两 = 二十四铢（秦汉衡制口径；铢为重量小单位）。 */
        const val ZHU_PER_LIANG: Double = 24.0

        /** 贯 → 文。 */
        fun toWenFromGuan(guan: Double): Double = guan * WEN_PER_GUAN

        /** 文 → 贯。 */
        fun toGuanFromWen(wen: Double): Double = wen / WEN_PER_GUAN

        /** 两 → 铢。 */
        fun toZhuFromLiang(liang: Double): Double = liang * ZHU_PER_LIANG

        /** 铢 → 两。 */
        fun toLiangFromZhu(zhu: Double): Double = zhu / ZHU_PER_LIANG

        /** 坏行计数暂存：解析期逐表累加，构造期快照带出。 */
        private val skippedCounts: MutableMap<String, Int> = mutableMapOf()

        /** 注册表工厂：两件契约均登记才开出表；任一未登记返回 null。 */
        fun fromRegistry(): MeasureCurrencyTables? {
            val measure = DataAssetRegistry.open(DataDomain.MEASURE, "entity/measure.tsv") ?: return null
            val currency = DataAssetRegistry.open(DataDomain.CURRENCY, "entity/currency.tsv") ?: return null
            return fromReaders(measure, currency)
        }

        /**
         * 资产源工厂：经 [AssetResolver] 按域定位 + 清单核对；任一资产 Missing（无句柄）
         * 返回 null，Unlisted / Drifted 降级可读，文本仍走既有 [fromText] 解析口径。
         */
        fun fromResolver(resolver: AssetResolver): MeasureCurrencyTables? {
            val measure = resolver.resolve(DataDomain.MEASURE, "entity/measure.tsv") ?: return null
            val currency = resolver.resolve(DataDomain.CURRENCY, "entity/currency.tsv") ?: return null
            if (measure.handle == null || currency.handle == null) return null
            return fromText(measure.handle?.text, currency.handle?.text)
        }

        /** 句柄装配口径：文本由供给方注入；测试 / 生产互换实现不改解析件。 */
        fun fromReaders(measure: AssetReader, currency: AssetReader): MeasureCurrencyTables =
            fromText(measure.text, currency.text)

        /** 文本装配口径：null 文本按空表处理；解析失败行进坏行统计。 */
        fun fromText(measureText: String?, currencyText: String?): MeasureCurrencyTables {
            skippedCounts.clear()
            val measures = parseMeasures(measureText)
            val coins = parseCoins(currencyText)
            return MeasureCurrencyTables(measures, coins)
        }

        /** 度量衡表：name / kind / dynasty / value_in_base / base_unit 必填；基准值须为正。 */
        private fun parseMeasures(text: String?): List<MeasureEntry> {
            if (text == null) return emptyList()
            val table = TsvTableParser.parse(text)
            var skipped = 0
            val out = table.rows.mapNotNull { row ->
                val name = row["name"]
                val kind = row["kind"]
                val dynasty = row["dynasty"]
                val value = row["value_in_base"].toDoubleOrNullSafe()
                val baseUnit = row["base_unit"]
                if (name == null || kind == null || dynasty == null || value == null || baseUnit == null) {
                    skipped++; return@mapNotNull null
                }
                if (value <= 0) { skipped++; return@mapNotNull null }
                MeasureEntry(name, kind, dynasty, value, baseUnit, row["note"], row["confidence"])
            }
            skippedCounts["measure"] = skipped + table.malformed.size
            return out
        }

        /** 钱币表：name / dynasty / material / unit 必填；年份缺考 `-` 落 null。 */
        private fun parseCoins(text: String?): List<CurrencyEntry> {
            if (text == null) return emptyList()
            val table = TsvTableParser.parse(text)
            var skipped = 0
            val out = table.rows.mapNotNull { row ->
                val name = row["name"]
                val dynasty = row["dynasty"]
                val material = row["material"]
                val unit = row["unit"]
                if (name == null || dynasty == null || material == null || unit == null) {
                    skipped++; return@mapNotNull null
                }
                CurrencyEntry(
                    name = name,
                    dynasty = dynasty,
                    startYear = row["start_year"].toYearOrNull(),
                    endYear = row["end_year"].toYearOrNull(),
                    material = material,
                    unit = unit,
                    ratioNote = row["ratio_note"],
                    confidence = row["confidence"],
                )
            }
            skippedCounts["currency"] = skipped + table.malformed.size
            return out
        }

        private fun String?.toDoubleOrNullSafe(): Double? = this?.trim()?.toDoubleOrNull()

        /** 年份口径：缺考填 `-`（或空）落 null；公元前按负整数。 */
        private fun String?.toYearOrNull(): Int? {
            val raw = this?.trim() ?: return null
            if (raw.isEmpty() || raw == "-") return null
            return raw.toIntOrNull()
        }
    }
}
