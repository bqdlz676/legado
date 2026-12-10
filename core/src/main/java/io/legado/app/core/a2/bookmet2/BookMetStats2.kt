package io.legado.app.core.a2.bookmet2

/**
 * 书目规整画像只读快照：书名 / 作者 / 卷序 / 字段入账计数 + 三态分桶计数。
 *
 * 为什么用不可变快照：书目元信息在导入链路持续规整，直接暴露可变字段会让上层读到
 * 半更新状态；取快照时刻冻结一帧，对账基于同一帧数字。
 *
 * @param rounds 入账轮次
 * @param titleCount 书名清洗次数
 * @param authorCount 作者清洗次数
 * @param volumeCount 卷序解析次数
 * @param fieldCount 字段置信标注次数
 * @param assumedCount 推定态条数（卷序缺失按单行本等）
 * @param clampedCount 钳制态条数（预留档位）
 * @param invalidCount 非法态条数（空白字段等）
 */
data class BookMetStats2(
    val rounds: Int,
    val titleCount: Int,
    val authorCount: Int,
    val volumeCount: Int,
    val fieldCount: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
) {
    companion object {
        /** 空基线：计数归零，避免下游对 null 快照拆字段。 */
        val Empty: BookMetStats2 = BookMetStats2(0, 0, 0, 0, 0, 0, 0, 0)
    }
}

/**
 * 可变累加器：规整回执就地上报，取 [snapshot] 冻结一帧。
 * 本层只计数；清洗 / 解析 / 置信标注归 [MetaCleaner2]。
 */
class BookMetStats2Recorder {

    private var rounds = 0
    private var title = 0
    private var author = 0
    private var volume = 0
    private var field = 0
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

    /** 上报一次书名清洗。 */
    fun recordTitle(result: CleanedTitle2) {
        rounds++; title++; bump(result.mark)
    }

    /** 上报一次作者清洗。 */
    fun recordAuthor(result: CleanedAuthor2) {
        rounds++; author++; bump(result.mark)
    }

    /** 上报一次卷序解析。 */
    fun recordVolume(result: VolumeRef2) {
        rounds++; volume++; bump(result.mark)
    }

    /** 上报一次字段置信标注。 */
    fun recordField(result: MetaField2) {
        rounds++; field++; bump(result.mark)
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): BookMetStats2 =
        BookMetStats2(
            rounds = rounds,
            titleCount = title,
            authorCount = author,
            volumeCount = volume,
            fieldCount = field,
            assumedCount = assumed,
            clampedCount = clamped,
            invalidCount = invalid,
        )
}
