package io.legado.app.core.a2.raster2

/**
 * 栅格内核画像只读快照：出栅轮次、像素总量、去重轮次与重复剔除量、三态分桶。
 *
 * 为什么用不可变快照：计数在栅格链路持续累加，直接暴露可变字段会让上层读到
 * 半更新状态；取快照时刻冻结一帧，对账基于同一帧数字。
 *
 * @param resultRounds 栅格化回执总轮次
 * @param pixelTotal 回执累计像素数（裁剪后口径）
 * @param distinctRounds 去重整理调用次数
 * @param duplicateRemoved 去重剔除的重复像素条数
 * @param assumedCount 全量落框的回执次数
 * @param clampedCount 裁剪剔除发生的回执次数
 * @param invalidCount 退化形状的回执次数
 */
data class Raster2Stats2(
    val resultRounds: Long,
    val pixelTotal: Long,
    val distinctRounds: Long,
    val duplicateRemoved: Long,
    val assumedCount: Long,
    val clampedCount: Long,
    val invalidCount: Long,
) {
    companion object {
        /** 空基线：计数归零，避免下游对 null 快照拆字段。 */
        val Empty: Raster2Stats2 = Raster2Stats2(0, 0, 0, 0, 0, 0, 0)
    }
}

/**
 * 可变累加器：栅格回执与去重结果就地上报，取 [snapshot] 冻结一帧。
 * 本层只计数；线段 / 形状栅格化归 [Raster2]，去重排序归 [Raster2Dedupe2]。
 */
class Raster2Stats2Recorder {

    private var resultRounds = 0L
    private var pixelTotal = 0L
    private var distinctRounds = 0L
    private var duplicateRemoved = 0L
    private var assumed = 0L
    private var clamped = 0L
    private var invalid = 0L

    /** 上报一次栅格回执：累计像素并按三态分别入账。 */
    fun recordResult(result: Raster2Result2) {
        resultRounds++
        pixelTotal += result.pixels.size
        when (result.probe) {
            Raster2Probe2.ASSUMED -> assumed++
            Raster2Probe2.CLAMPED -> clamped++
            Raster2Probe2.INVALID -> invalid++
        }
    }

    /** 上报一次去重整理：前后条数差即被剔除的重复条数。 */
    fun recordDedupe(before: Int, after: Int) {
        distinctRounds++
        duplicateRemoved += (before - after).coerceAtLeast(0)
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): Raster2Stats2 =
        Raster2Stats2(
            resultRounds = resultRounds,
            pixelTotal = pixelTotal,
            distinctRounds = distinctRounds,
            duplicateRemoved = duplicateRemoved,
            assumedCount = assumed,
            clampedCount = clamped,
            invalidCount = invalid,
        )
}
