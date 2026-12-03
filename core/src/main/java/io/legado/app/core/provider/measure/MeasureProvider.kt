package io.legado.app.core.provider.measure

import io.legado.app.core.data.parse.MeasureCurrencyTables
import io.legado.app.core.data.parse.MeasureEntry

/**
 * 度量衡查询接缝（纯 JVM、确定性、零平台依赖）。
 *
 * 归属边界：解析与线性换算口径复用既有 [MeasureCurrencyTables]，本层只做 Provider
 * 装配缝，不另立第二套单位表 / 第二套换算常量（防双轨，S1）。单位缺失返回 null，
 * 不按古制步数反推、不猜折算（契约口径与 data/parse 层一致）。
 */
interface MeasureProvider {
    /** 按单位名查条目；未知单位返回 null（留空态）。 */
    fun measureOf(name: String): MeasureEntry?

    /**
     * 线性换算：[value] 个 [from] 单位折成 [to] 单位。
     * 未知单位 / 跨基准量纲 / 非正基准值返回 null，不硬折算。
     */
    fun convert(value: Double, from: String, to: String): Double?

    /** 已装载度量衡条目数；缺件为 0。 */
    fun loadedCount(): Int
}

/**
 * 默认装配实现：内部持有一张解析表；查询口径全部委托给解析表，保证两层不漂移。
 */
class DefaultMeasureProvider(
    private val tables: MeasureCurrencyTables,
) : MeasureProvider {

    override fun measureOf(name: String): MeasureEntry? = tables.measureOf(name)

    override fun convert(value: Double, from: String, to: String): Double? =
        tables.convert(value, from, to)

    override fun loadedCount(): Int = tables.loaded["measure"] ?: 0

    companion object {
        /** 文本装配口径：null 文本按空表处理；坏行进解析层坏行统计。 */
        fun fromText(measureText: String?): MeasureProvider =
            DefaultMeasureProvider(MeasureCurrencyTables.fromText(measureText, null))

        /** 空实现：查询恒返 null，供装配缺失占位。 */
        fun empty(): MeasureProvider =
            DefaultMeasureProvider(MeasureCurrencyTables.fromText(null, null))
    }
}
