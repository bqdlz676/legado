package io.legado.app.core.host.shedform

/**
 * 仓廒形制汇总 Stats：对一批测算结果做累加、均值与极值提取，纯函数、可重复调用。
 * 为什么单独成层：单仓口径在 Host，跨仓对比在 Stats，避免 Host 持有累积状态。
 * 适用条件：输入为 Host 已判 OK 的 FormMeasure；空列表返回零值汇总，不抛异常。
 */
data class FormStats(
    val sampleCount: Int,
    val totalFloorAreaM2: Double,
    val totalVolumeM3: Double,
    val totalReserveKg: Double,
    val totalReserveTonnes: Double,
    val avgPileHeightM: Double,
    val avgReservePerAreaKgM2: Double,
    val avgConeShare: Double,
    val maxReserveMeasure: FormMeasure?,
    val maxPerAreaMeasure: FormMeasure?
)

class ShedformStats {

    /**
     * 汇总一批测算：面积、容积、储量累加，堆高与单位面积储量取算术平均，
     * 锥体积占比取均值；储量最大与单位面积储量最大者分别单列。
     * 为什么堆高用平均而不是累加：堆高是尺度量纲，跨仓相加没有物理意义；
     * 面积、容积、储量是广延量，可直接累加。
     */
    fun summarize(measures: List<FormMeasure>): FormStats {
        if (measures.isEmpty()) {
            return emptyStats()
        }
        var area = 0.0
        var volume = 0.0
        var reserve = 0.0
        var reserveTonnes = 0.0
        var heightSum = 0.0
        var perAreaSum = 0.0
        var coneShareSum = 0.0
        var maxReserve: FormMeasure? = null
        var maxPerArea: FormMeasure? = null
        for (m in measures) {
            area += m.floorAreaM2
            volume += m.totalVolumeM3
            reserve += m.effectiveReserveKg
            reserveTonnes += m.effectiveReserveTonnes
            heightSum += m.pileHeightM
            perAreaSum += m.reservePerAreaKgM2
            coneShareSum += m.coneVolumeShare
            if (maxReserve == null || m.effectiveReserveKg > maxReserve.effectiveReserveKg) {
                maxReserve = m
            }
            if (maxPerArea == null || m.reservePerAreaKgM2 > maxPerArea.reservePerAreaKgM2) {
                maxPerArea = m
            }
        }
        // 最大值并列时保留先出现的一条：排序口径在 Host 之外不额外引入，保证幂等。
        val n = measures.size
        return FormStats(
            sampleCount = n,
            totalFloorAreaM2 = area,
            totalVolumeM3 = volume,
            totalReserveKg = reserve,
            totalReserveTonnes = reserveTonnes,
            avgPileHeightM = heightSum / n,
            avgReservePerAreaKgM2 = perAreaSum / n,
            avgConeShare = coneShareSum / n,
            maxReserveMeasure = maxReserve,
            maxPerAreaMeasure = maxPerArea
        )
    }

    /** 空态汇总：全零、无最大样本；调用方可据此判断是否有有效数据。 */
    private fun emptyStats(): FormStats {
        return FormStats(
            sampleCount = 0,
            totalFloorAreaM2 = 0.0,
            totalVolumeM3 = 0.0,
            totalReserveKg = 0.0,
            totalReserveTonnes = 0.0,
            avgPileHeightM = 0.0,
            avgReservePerAreaKgM2 = 0.0,
            avgConeShare = 0.0,
            maxReserveMeasure = null,
            maxPerAreaMeasure = null
        )
    }
}
