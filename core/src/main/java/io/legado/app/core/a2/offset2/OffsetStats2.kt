package io.legado.app.core.a2.offset2

/**
 * 章节偏移定位画像只读快照：各定位 / 换算计数 + 三态分桶计数。
 *
 * 为什么用不可变快照：定位点在翻页链路持续产出，直接暴露可变字段会让上层读到
 * 半更新状态；取快照时刻冻结一帧，对账基于同一帧数字。
 *
 * @param rounds 定位轮次
 * @param locateCount 全书偏移定位次数
 * @param chapterCount 章节反查次数
 * @param convertCount 百分比换算次数
 * @param assumedCount 推定态条数
 * @param clampedCount 钳制态条数
 * @param invalidCount 非法态条数
 */
data class OffsetStats2(
    val rounds: Int,
    val locateCount: Int,
    val chapterCount: Int,
    val convertCount: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
) {
    companion object {
        /** 空基线：计数归零，避免下游对 null 快照拆字段。 */
        val Empty: OffsetStats2 = OffsetStats2(0, 0, 0, 0, 0, 0, 0)
    }
}

/**
 * 可变累加器：定位回执就地上报，取 [snapshot] 冻结一帧。
 * 本层只计数；三向换算归 [OffsetLocator]。
 */
class OffsetStats2Recorder {

    private var rounds = 0
    private var locate = 0
    private var chapter = 0
    private var convert = 0
    private var assumed = 0
    private var clamped = 0
    private var invalid = 0

    private fun bump(mark: Mark2) {
        when (mark) {
            Mark2.ASSUMED -> assumed++
            Mark2.CLAMPED -> clamped++
            Mark2.INVALID -> invalid++
            Mark2.PLAIN -> Unit
        }
    }

    /** 上报一次全书偏移定位。 */
    fun recordLocate(result: LocateResult) {
        rounds++; locate++; bump(result.mark)
    }

    /** 上报一次章节反查。 */
    fun recordChapter(result: LocateResult) {
        rounds++; chapter++; bump(result.mark)
    }

    /** 上报一次百分比换算。 */
    fun recordConvert(result: OffsetConvertResult) {
        rounds++; convert++; bump(result.mark)
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): OffsetStats2 =
        OffsetStats2(
            rounds = rounds,
            locateCount = locate,
            chapterCount = chapter,
            convertCount = convert,
            assumedCount = assumed,
            clampedCount = clamped,
            invalidCount = invalid,
        )
}
