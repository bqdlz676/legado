package io.legado.app.core.a2.cite2

/**
 * 引文出处画像只读快照。
 *
 * @param rounds 解析轮次
 * @param refCount 解析出有效出处的条数
 * @param ambiguousCount 含歧义的出处条数
 * @param noChapterCount 缺卷次的出处条数
 * @param noPageCount 缺页码的出处条数
 * @param assumedCount 推定态条数
 * @param clampedCount 钳制态条数
 * @param invalidCount 非法态条数
 */
data class CiteRefStats2(
    val rounds: Int,
    val refCount: Int,
    val ambiguousCount: Int,
    val noChapterCount: Int,
    val noPageCount: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
) {
    companion object {
        /** 空基线：计数归零，避免下游对 null 快照拆字段。 */
        val Empty: CiteRefStats2 = CiteRefStats2(0, 0, 0, 0, 0, 0, 0, 0)
    }
}

/**
 * 可变累加器：解析回执就地上报，取 [snapshot] 冻结一帧。
 * 本层只计数；书名号 / 括注解析与锚点规范化归 [CiteParser2]。
 */
class CiteRefStats2Recorder {

    private var rounds = 0
    private var refs = 0
    private var ambiguous = 0
    private var noChapter = 0
    private var noPage = 0
    private var assumed = 0
    private var clamped = 0
    private var invalid = 0

    /** 上报一次解析回执：有效出处入主体计数，定位项缺失分账，篇级标记分桶。 */
    fun recordParse(result: CiteParseResult2) {
        rounds += 1
        val ref = result.ref
        if (ref != null) {
            refs += 1
            if (ref.ambiguous) ambiguous += 1
            if (ref.noChapter) noChapter += 1
            if (ref.noPage) noPage += 1
        }
        when (result.mark) {
            CiteMark2.PLAIN -> Unit
            CiteMark2.ASSUMED -> assumed += 1
            CiteMark2.CLAMPED -> clamped += 1
            CiteMark2.INVALID -> invalid += 1
        }
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): CiteRefStats2 = CiteRefStats2(
        rounds = rounds,
        refCount = refs,
        ambiguousCount = ambiguous,
        noChapterCount = noChapter,
        noPageCount = noPage,
        assumedCount = assumed,
        clampedCount = clamped,
        invalidCount = invalid,
    )
}
