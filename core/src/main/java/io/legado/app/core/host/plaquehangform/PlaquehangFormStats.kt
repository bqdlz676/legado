package io.legado.app.core.host.plaquehangform

/**
 * 匾面形制统计主机：对一批形制注记做汇总，输出松紧与金箔备料的参考区间。
 * 统计口径只读本模块 Model，不反向修改计算结果；空批次给出零值快照，禁止抛异常。
 */
class PlaquehangFormStats {

    /** 一批形制注记的汇总快照，所有均值在空批次时回零，避免下游拿到 NaN。 */
    data class Snapshot(
        val total: Int,
        val validCount: Int,
        val invalidCount: Int,
        val oversizeCount: Int,
        val avgGap: Double,
        val avgBox: Double,
        val avgGoldArea: Double,
        val maxGoldArea: Double,
        val minGoldArea: Double,
        val avgUtilization: Double
    )

    /**
     * 汇总一批形制注记。
     * 均值只在合法条目上计算：非法条目几何字段回零，混入均值会把备料参考拉低。
     */
    fun summarize(rows: List<PlaquehangFormModel>): Snapshot {
        // 空批次直接给零值快照，保证调用方无需再判空。
        if (rows.isEmpty()) {
            return Snapshot(0, 0, 0, 0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0)
        }
        // 合法条目单独析出，后续均值与极值都以合法条目为样本。
        val valid = rows.filter { it.isValid }
        // 超上限条目单独计数，便于排产时识别需要改尺的匾。
        val oversize = rows.count { it.errorCode == PlaquehangFormSpec.CODE_OVERSIZE }
        // 合法条目为零时各几何均值回零，极值也回零，不做除零。
        if (valid.isEmpty()) {
            return Snapshot(rows.size, 0, rows.size, oversize, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0)
        }
        // 平均字间距：反映这批匾布字的透气程度。
        val avgGap = valid.map { it.charGap }.average()
        // 平均单字框：反映这批匾可承载的字形大小。
        val avgBox = valid.map { it.charBox }.average()
        // 平均金箔面积：备料参考的中枢值。
        val avgGold = valid.map { it.goldArea }.average()
        // 金箔面积极值：上限用于备料峰值，下限用于核减损耗预算。
        val maxGold = valid.maxOf { it.goldArea }
        val minGold = valid.minOf { it.goldArea }
        // 平均利用率：判断这批匾布字偏松还是偏紧，过高则字框拥挤。
        val avgUtil = valid.map { it.utilization }.average()
        return Snapshot(
            total = rows.size,
            validCount = valid.size,
            invalidCount = rows.size - valid.size,
            oversizeCount = oversize,
            avgGap = avgGap,
            avgBox = avgBox,
            avgGoldArea = avgGold,
            maxGoldArea = maxGold,
            minGoldArea = minGold,
            avgUtilization = avgUtil
        )
    }

    /** 筛出指定错误码的非法条目；错误码传 0 时筛合法条目。 */
    fun filterByCode(rows: List<PlaquehangFormModel>, code: Int): List<PlaquehangFormModel> {
        return rows.filter { it.errorCode == code }
    }

    /** 统计合法条目中利用率高于阈值的匾：此类匾布字偏满，排样时需预留缩字余地。 */
    fun countTight(rows: List<PlaquehangFormModel>, threshold: Double): Int {
        return rows.count { it.isValid && it.utilization >= threshold }
    }

    /** 松紧分级计数：三档各自多少条，供排样按档调度缩字或放宽。 */
    fun tightnessCounts(rows: List<PlaquehangFormModel>): Map<Tightness, Int> {
        // 仅统计合法条目；非法条目不参与松紧判定。
        return rows.filter { it.isValid }
            .groupingBy { PlaquehangFormHost().tightness(it) }
            .eachCount()
    }

    /** 金箔备料预算：在快照平均面积上再乘额外备料系数，覆盖补箔与返工。 */
    fun goldLeafBudget(snapshot: Snapshot, extraFactor: Double): Double {
        // 额外系数钳到一以上，防止误传小于一的值核减备料。
        val factor = extraFactor.coerceAtLeast(1.0)
        return snapshot.avgGoldArea * factor
    }

    /** 合法条目的平均边距：左右耳与天地头的均值，反映这批匾的留白习惯。 */
    fun averageMargin(rows: List<PlaquehangFormModel>): Double {
        val valid = rows.filter { it.isValid }
        if (valid.isEmpty()) return 0.0
        // 单边距与上下距取平均后再合并，避免竖向留白被长向稀释。
        val sideAvg = valid.map { it.sideMargin }.average()
        val topAvg = valid.map { it.topMargin }.average()
        return (sideAvg + topAvg) / 2.0
    }

    /** 偏紧条目数：利用率达到阈值即计入，阈值由排样口径给定。 */
    fun tightCount(rows: List<PlaquehangFormModel>, threshold: Double): Int {
        return rows.count { it.isValid && it.utilization >= threshold }
    }

    /** 合法条目数：与快照 validCount 同源，供筛选侧单独取用。 */
    fun validCount(rows: List<PlaquehangFormModel>): Int {
        return rows.count { it.isValid }
    }

    /** 超上限条目清单：需退回改尺的匾单独拉出交排产。 */
    fun oversizeList(rows: List<PlaquehangFormModel>): List<PlaquehangFormModel> {
        return rows.filter { it.errorCode == PlaquehangFormSpec.CODE_OVERSIZE }
    }

    /** 字框极差：合法条目最大框边与最小框边之差，反映这批匾字形大小落差。 */
    fun boxSpread(rows: List<PlaquehangFormModel>): Double {
        val valid = rows.filter { it.isValid }
        if (valid.isEmpty()) return 0.0
        return valid.maxOf { it.charBox } - valid.minOf { it.charBox }
    }

    /**
     * 校验两批快照是否一致：用于幂等核对，重复汇总同一批数据应得到相等快照。
     */
    fun sameSnapshot(a: Snapshot, b: Snapshot): Boolean {
        return a.total == b.total &&
            a.validCount == b.validCount &&
            a.invalidCount == b.invalidCount &&
            a.oversizeCount == b.oversizeCount &&
            a.avgGap == b.avgGap &&
            a.avgBox == b.avgBox &&
            a.avgGoldArea == b.avgGoldArea &&
            a.maxGoldArea == b.maxGoldArea &&
            a.minGoldArea == b.minGoldArea &&
            a.avgUtilization == b.avgUtilization
    }
}
