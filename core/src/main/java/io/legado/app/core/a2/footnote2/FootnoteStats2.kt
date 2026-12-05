package io.legado.app.core.a2.footnote2

/**
 * 脚注画像只读快照。
 *
 * 为什么按三态分列计数：上层要看一批文本里有多少标记规范、多少推定写法、多少
 * 不可信；混在一个「总数」里无法分桶对账，推定串会被当成原件放过。配对侧另记
 * 成功配对与双向失配两笔。
 *
 * @property documents 扫描文档数
 * @property refCount 正文标记数
 * @property entryCount 注区条目数
 * @property pairCount 成功配对数
 * @property mismatchCount 失配留痕数
 * @property plainCount 规范通过条数
 * @property assumedCount 推定条数
 * @property clampedCount 钳制条数
 * @property invalidCount 非法条数
 * @property areaDetectedCount 检出注区的文档数
 */
data class FootnoteStats2(
    val documents: Int,
    val refCount: Int,
    val entryCount: Int,
    val pairCount: Int,
    val mismatchCount: Int,
    val plainCount: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
    val areaDetectedCount: Int,
) {

    companion object {
        /** 空基线：各项归零，避免下游对 null 快照拆字段。 */
        val Empty: FootnoteStats2 = FootnoteStats2(0, 0, 0, 0, 0, 0, 0, 0, 0, 0)

        /** 由各计数直接组帧。 */
        fun snapshot(
            documents: Int,
            refCount: Int,
            entryCount: Int,
            pairCount: Int,
            mismatchCount: Int,
            plainCount: Int,
            assumedCount: Int,
            clampedCount: Int,
            invalidCount: Int,
            areaDetectedCount: Int,
        ): FootnoteStats2 = FootnoteStats2(
            documents = documents,
            refCount = refCount,
            entryCount = entryCount,
            pairCount = pairCount,
            mismatchCount = mismatchCount,
            plainCount = plainCount,
            assumedCount = assumedCount,
            clampedCount = clampedCount,
            invalidCount = invalidCount,
            areaDetectedCount = areaDetectedCount,
        )
    }
}

/**
 * 可变累加器：扫描回执就地递增，取 [snapshot] 冻结一帧上报。
 * 本件为纯内存计数，无 IO、无线程、无可变全局。
 */
class FootnoteStats2Recorder {

    private var documents = 0
    private var refCount = 0
    private var entryCount = 0
    private var pairCount = 0
    private var mismatchCount = 0
    private var plainCount = 0
    private var assumedCount = 0
    private var clampedCount = 0
    private var invalidCount = 0
    private var areaDetectedCount = 0

    /** 上报一整段脚注画像。 */
    fun recordDoc(doc: FootDoc2) {
        documents++
        refCount += doc.refs.size
        entryCount += doc.entries.size
        pairCount += doc.pairs.size
        mismatchCount += doc.mismatches.size
        if (doc.areaStart >= 0) areaDetectedCount++
        doc.refs.forEach { bucket(it.mark) }
        doc.entries.forEach { bucket(it.mark) }
    }

    private fun bucket(mark: NoteMark2) {
        when (mark) {
            NoteMark2.PLAIN -> plainCount++
            NoteMark2.ASSUMED -> assumedCount++
            NoteMark2.CLAMPED -> clampedCount++
            NoteMark2.INVALID -> invalidCount++
        }
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): FootnoteStats2 = FootnoteStats2.snapshot(
        documents = documents,
        refCount = refCount,
        entryCount = entryCount,
        pairCount = pairCount,
        mismatchCount = mismatchCount,
        plainCount = plainCount,
        assumedCount = assumedCount,
        clampedCount = clampedCount,
        invalidCount = invalidCount,
        areaDetectedCount = areaDetectedCount,
    )
}
