package io.legado.app.core.provider.measure

import io.legado.app.core.data.DataDomain
import io.legado.app.core.data.parse.CurrencyEntry
import io.legado.app.core.data.parse.MeasureCurrencyTables
import io.legado.app.core.data.source.AssetResolver

/**
 * 历代钱币查询接缝（纯 JVM、确定性、零平台依赖）。
 *
 * 归属边界：条目检索与朝代过滤复用既有 [MeasureCurrencyTables]；文 / 贯、两 / 铢进位
 * 走传统常量，不随币值浮动。钱名缺失返回 null，不臆造当值；朝代无命中返空集合。
 */
interface CurrencyProvider {
    /** 按钱名查条目；未知钱名返回 null（留空态）。 */
    fun coinOf(name: String): CurrencyEntry?

    /** 按朝代检索钱币（包含匹配，按钱名升序）；无记录返回空集合。 */
    fun coinsInDynasty(dynasty: String): List<CurrencyEntry>

    /** 已装载钱币条目数；缺件为 0。 */
    fun loadedCount(): Int

    /** 贯 → 文（一贯 = 一千文，历代铜钱币制口径）。 */
    fun toWenFromGuan(guan: Double): Double

    /** 文 → 贯。 */
    fun toGuanFromWen(wen: Double): Double

    /** 两 → 铢（一两 = 二十四铢，秦汉衡制口径）。 */
    fun toZhuFromLiang(liang: Double): Double

    /** 铢 → 两。 */
    fun toLiangFromZhu(zhu: Double): Double
}

/**
 * 默认装配实现：内部持有一张解析表；进位常量委托解析层 companion，避免两处各写一份。
 */
class DefaultCurrencyProvider(
    private val tables: MeasureCurrencyTables,
) : CurrencyProvider {

    override fun coinOf(name: String): CurrencyEntry? = tables.coinOf(name)

    override fun coinsInDynasty(dynasty: String): List<CurrencyEntry> =
        tables.coinsInDynasty(dynasty)

    override fun loadedCount(): Int = tables.loaded["currency"] ?: 0

    override fun toWenFromGuan(guan: Double): Double =
        MeasureCurrencyTables.toWenFromGuan(guan)

    override fun toGuanFromWen(wen: Double): Double =
        MeasureCurrencyTables.toGuanFromWen(wen)

    override fun toZhuFromLiang(liang: Double): Double =
        MeasureCurrencyTables.toZhuFromLiang(liang)

    override fun toLiangFromZhu(zhu: Double): Double =
        MeasureCurrencyTables.toLiangFromZhu(zhu)

    companion object {
        /** 文本装配口径：null 文本按空表处理；坏行进解析层坏行统计。 */
        fun fromText(currencyText: String?): CurrencyProvider =
            DefaultCurrencyProvider(MeasureCurrencyTables.fromText(null, currencyText))

        /** 空实现：检索恒返 null / 空集合，进位常量仍按传统口径可用。 */
        fun empty(): CurrencyProvider =
            DefaultCurrencyProvider(MeasureCurrencyTables.fromText(null, null))

        /**
         * 资产源装配：经 [AssetResolver] 取钱币表；Missing 回落空实现占位，
         * Unlisted / Drifted 降级可读，解析口径与既有 [fromText] 同一套。
         */
        fun fromResolver(resolver: AssetResolver): CurrencyProvider {
            val asset = resolver.resolve(DataDomain.CURRENCY, "entity/currency.tsv")
            val text = asset?.handle?.text
            return DefaultCurrencyProvider(MeasureCurrencyTables.fromText(null, text))
        }
    }
}
