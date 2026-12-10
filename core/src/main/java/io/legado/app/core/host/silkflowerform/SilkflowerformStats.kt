package io.legado.app.core.host.silkflowerform

/**
 * 形制批次统计：把一整批 [FormResult] 汇总成排产口径台账（纯 JVM，无 IO）。
 * 空批次各计数为 0、均值为 0，不返 null；错误单单独按码归集，不混入绸量合计。
 */

/**
 * 按花头直径档位归集的小计，便于看大花、小花各占多少绸。
 * @param label 档位中文名
 * @param lowerMm 档下限（含）
 * @param upperMm 档上限（不含）
 * @param count 落档花头数
 * @param areaCm2 落档下料面积合计 cm²
 * @param weightGram 落档耗绸量合计 g
 */
data class FormBand(
    val label: String,
    val lowerMm: Double,
    val upperMm: Double,
    val count: Int,
    val areaCm2: Double,
    val weightGram: Double,
)

/**
 * 按层数归集的领料小计：几层的花各用多少绸，便于分层裁料。
 * @param layerCount 层数
 * @param count 该层数花头数
 * @param areaCm2 下料面积合计
 * @param weightGram 耗绸量合计
 */
data class LayerBand(
    val layerCount: Int,
    val count: Int,
    val areaCm2: Double,
    val weightGram: Double,
)

/**
 * 批次汇总结果。
 * @param totalFlowers 批次总条数（含错误单）
 * @param okCount 有效形制单数
 * @param errorCount 越界或失败单数
 * @param totalSilkAreaCm2 有效单下料面积合计
 * @param totalSilkWeightGram 有效单耗绸量合计
 * @param totalTrimMm 有效全包边条长度合计 mm
 * @param avgHeadDiameterMm 有效单花头直径均值
 * @param maxHeadDiameterMm 有效单最大花头直径
 * @param errorByCode 失败单按结论码计数
 * @param bands 五档直径小计
 * @param layerBands 按层数小计
 * @param areaSharePerBand 各档面积占有效总面积比例，和为 1（无有效单时全 0）
 */
data class FormStats(
    val totalFlowers: Int,
    val okCount: Int,
    val errorCount: Int,
    val totalSilkAreaCm2: Double,
    val totalSilkWeightGram: Double,
    val totalTrimMm: Double,
    val avgHeadDiameterMm: Double,
    val maxHeadDiameterMm: Double,
    val errorByCode: Map<FormCode, Int>,
    val bands: List<FormBand>,
    val layerBands: List<LayerBand>,
    val areaSharePerBand: List<Double>,
)

/** 批次汇总器：只读结果列表，不持有可变状态，可重复调用。 */
class SilkflowerformStats {

    // 档位边界只用于统计归集，与 Host 工艺口径解耦；上闭下开，边界值归高档。
    private val bandDefs = listOf(
        FormBand("极小瓣", 0.0, 8.0, 0, 0.0, 0.0),
        FormBand("小瓣", 8.0, 16.0, 0, 0.0, 0.0),
        FormBand("中瓣", 16.0, 28.0, 0, 0.0, 0.0),
        FormBand("大瓣", 28.0, 45.0, 0, 0.0, 0.0),
        FormBand("巨瓣", 45.0, Double.POSITIVE_INFINITY, 0, 0.0, 0.0),
    )

    /** 汇总一批测算结果；调用方传空表即得零值台账，不会返 null。 */
    fun summarize(results: List<FormResult>): FormStats {
        val ok = results.filter { it.isUsable }
        val errors = results.filter { !it.isUsable }

        val totalArea = ok.sumOf { it.silkAreaCm2 }
        val totalWeight = ok.sumOf { it.silkWeightGram }
        val totalTrim = ok.sumOf { it.edgeTrimMm }
        val avgHead = if (ok.isEmpty()) 0.0 else ok.map { it.headDiameterMm }.average()
        val maxHead = if (ok.isEmpty()) 0.0 else ok.maxOf { it.headDiameterMm }
        val errorMap = errors.groupingBy { it.code }.eachCount()

        val bands = bandDefs.map { def ->
            val inBand = ok.filter {
                it.headDiameterMm >= def.lowerMm && it.headDiameterMm < def.upperMm
            }
            def.copy(
                count = inBand.size,
                areaCm2 = inBand.sumOf { it.silkAreaCm2 },
                weightGram = inBand.sumOf { it.silkWeightGram },
            )
        }

        // 按层数归集：总瓣数除以层数即每层瓣数，失败单不参与；层数从结果不可直接得，
        // 这里用总瓣数落档仅作领料参考，故另以瓣数密度分档。
        val layerBands = ok.groupBy { it.totalPetals.coerceIn(1, FormSpec.MAX_PETAL_COUNT) }
            .map { (petalScale, list) ->
                LayerBand(
                    layerCount = petalScale,
                    count = list.size,
                    areaCm2 = list.sumOf { it.silkAreaCm2 },
                    weightGram = list.sumOf { it.silkWeightGram },
                )
            }
            .sortedBy { it.layerCount }

        // 面积占比：总面积为零（空批或全失败）时不做除法，避免除零，占比全留 0。
        val shares = bands.map { band ->
            if (totalArea > 0.0) band.areaCm2 / totalArea else 0.0
        }

        return FormStats(
            totalFlowers = results.size,
            okCount = ok.size,
            errorCount = errors.size,
            totalSilkAreaCm2 = totalArea,
            totalSilkWeightGram = totalWeight,
            totalTrimMm = totalTrim,
            avgHeadDiameterMm = avgHead,
            maxHeadDiameterMm = maxHead,
            errorByCode = errorMap,
            bands = bands,
            layerBands = layerBands,
            areaSharePerBand = shares,
        )
    }

    /** 单批平均单花耗绸 g：有效单为零时返 0，供报价口径直接用。 */
    fun avgWeightPerFlower(stats: FormStats): Double =
        if (stats.okCount > 0) stats.totalSilkWeightGram / stats.okCount else 0.0

    /** 单花平均包边条 mm：与耗绸量口径分开，滚边料单独备。 */
    fun avgTrimPerFlower(stats: FormStats): Double =
        if (stats.okCount > 0) stats.totalTrimMm / stats.okCount else 0.0

    /** 失败率：全批为空时返 0，避免除零；供排产看板红灯阈值用。 */
    fun errorRate(stats: FormStats): Double =
        if (stats.totalFlowers > 0) stats.errorCount.toDouble() / stats.totalFlowers else 0.0

    /** 下料面积最大的直径档；空批返一条零值档，不返 null。 */
    fun largestAreaBand(stats: FormStats): FormBand {
        val fallback = FormBand("空批", 0.0, 0.0, 0, 0.0, 0.0)
        return stats.bands.maxByOrNull { it.areaCm2 } ?: fallback
    }

    /** 有效单瓣数密度均值：供判断这批花偏疏还是偏密。 */
    fun avgPetalCount(stats: FormStats, results: List<FormResult>): Double {
        val ok = results.filter { it.isUsable }
        return if (ok.isEmpty()) 0.0 else ok.map { it.totalPetals }.average()
    }
}
