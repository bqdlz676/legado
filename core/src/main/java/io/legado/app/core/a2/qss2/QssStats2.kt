package io.legado.app.core.a2.qss2

/**
 * 引文画像只读快照。
 *
 * 为什么按三态分列计数：上层要看一批文本里有多少原件规范、多少靠跨行续接推定、
 * 多少错层钳制、多少不可信；混在一个「总数」里无法分桶对账，推定串会被当成原件放过。
 *
 * @property documents 扫描文档数
 * @property quotes 引文记录总数
 * @property notes 引注记录总数
 * @property plainCount 规范通过条数
 * @property assumedCount 续接推定条数
 * @property clampedCount 错层钳制条数
 * @property invalidCount 非法条数
 * @property issueCount 失败留痕条数
 */
data class QssStats2(
    val documents: Int,
    val quotes: Int,
    val notes: Int,
    val plainCount: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
    val issueCount: Int,
) {

    companion object {
        /** 空基线：各项归零，避免下游对 null 快照拆字段。 */
        val Empty: QssStats2 = QssStats2(0, 0, 0, 0, 0, 0, 0, 0)

        /** 由各计数直接组帧。 */
        fun snapshot(
            documents: Int,
            quotes: Int,
            notes: Int,
            plainCount: Int,
            assumedCount: Int,
            clampedCount: Int,
            invalidCount: Int,
            issueCount: Int,
        ): QssStats2 = QssStats2(
            documents = documents,
            quotes = quotes,
            notes = notes,
            plainCount = plainCount,
            assumedCount = assumedCount,
            clampedCount = clampedCount,
            invalidCount = invalidCount,
            issueCount = issueCount,
        )
    }
}

/**
 * 可变累加器：扫描回执就地递增，取 [snapshot] 冻结一帧上报。
 * 本件为纯内存计数，无 IO、无线程、无可变全局。
 */
class QssStats2Recorder {

    private var documents = 0
    private var quotes = 0
    private var notes = 0
    private var plainCount = 0
    private var assumedCount = 0
    private var clampedCount = 0
    private var invalidCount = 0
    private var issueCount = 0

    /** 上报一整段扫描画像。 */
    fun recordDoc(doc: QssDoc2) {
        documents++
        quotes += doc.quotes.size
        notes += doc.notes.size
        issueCount += doc.issues.size
        doc.quotes.forEach { bucket(it.mark) }
        doc.notes.forEach { bucket(it.mark) }
    }

    private fun bucket(mark: QssMark2) {
        when (mark) {
            QssMark2.PLAIN -> plainCount++
            QssMark2.ASSUMED -> assumedCount++
            QssMark2.CLAMPED -> clampedCount++
            QssMark2.INVALID -> invalidCount++
        }
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): QssStats2 = QssStats2.snapshot(
        documents = documents,
        quotes = quotes,
        notes = notes,
        plainCount = plainCount,
        assumedCount = assumedCount,
        clampedCount = clampedCount,
        invalidCount = invalidCount,
        issueCount = issueCount,
    )
}
