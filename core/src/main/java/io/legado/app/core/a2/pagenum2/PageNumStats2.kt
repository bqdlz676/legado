package io.legado.app.core.a2.pagenum2

/**
 * 页码画像只读快照。
 *
 * 为什么按三态分列计数：上层要看一批书页里有多少原件规范、多少靠空白 / 大小写 /
 * 全角推定、多少越界钳制、多少不可信；混在一个「总数」里无法分桶对账，推定串
 * 会被当成原件放过。序列侧另记跳号、回落、重复三笔留痕。
 *
 * @property documents 扫描文档数
 * @property lines 扫描行数
 * @property recognized 识别成功帧数（含钳制）
 * @property plainCount 规范通过条数
 * @property assumedCount 推定条数
 * @property clampedCount 越界钳制条数
 * @property invalidCount 非法条数
 * @property skipCount 跳号留痕数
 * @property dropCount 回落留痕数
 * @property repeatCount 同值重复帧数
 * @property pageLineCount 剥离出的页码行数
 */
data class PageNumStats2(
    val documents: Int,
    val lines: Int,
    val recognized: Int,
    val plainCount: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
    val skipCount: Int,
    val dropCount: Int,
    val repeatCount: Int,
    val pageLineCount: Int,
) {

    companion object {
        /** 空基线：各项归零，避免下游对 null 快照拆字段。 */
        val Empty: PageNumStats2 = PageNumStats2(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0)

        /** 由各计数直接组帧。 */
        fun snapshot(
            documents: Int,
            lines: Int,
            recognized: Int,
            plainCount: Int,
            assumedCount: Int,
            clampedCount: Int,
            invalidCount: Int,
            skipCount: Int,
            dropCount: Int,
            repeatCount: Int,
            pageLineCount: Int,
        ): PageNumStats2 = PageNumStats2(
            documents = documents,
            lines = lines,
            recognized = recognized,
            plainCount = plainCount,
            assumedCount = assumedCount,
            clampedCount = clampedCount,
            invalidCount = invalidCount,
            skipCount = skipCount,
            dropCount = dropCount,
            repeatCount = repeatCount,
            pageLineCount = pageLineCount,
        )
    }
}

/**
 * 可变累加器：识别回执就地递增，取 [snapshot] 冻结一帧上报。
 * 本件为纯内存计数，无 IO、无线程、无可变全局。
 */
class PageNumStats2Recorder {

    private var documents = 0
    private var lines = 0
    private var recognized = 0
    private var plainCount = 0
    private var assumedCount = 0
    private var clampedCount = 0
    private var invalidCount = 0
    private var skipCount = 0
    private var dropCount = 0
    private var repeatCount = 0
    private var pageLineCount = 0

    /** 上报一整段剥离画像。 */
    fun recordBlock(block: PageBlock2) {
        documents++
        lines += block.body.size + block.pageLines.size
        recognized += block.entries.size
        pageLineCount += block.pageLines.size
        skipCount += block.skips.size
        dropCount += block.drops.size
        repeatCount += block.repeatCount
        block.entries.forEach { bucket(it.out.mark) }
    }

    private fun bucket(mark: PageNumMark2) {
        when (mark) {
            PageNumMark2.PLAIN -> plainCount++
            PageNumMark2.ASSUMED -> assumedCount++
            PageNumMark2.CLAMPED -> clampedCount++
            PageNumMark2.INVALID -> invalidCount++
        }
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): PageNumStats2 = PageNumStats2.snapshot(
        documents = documents,
        lines = lines,
        recognized = recognized,
        plainCount = plainCount,
        assumedCount = assumedCount,
        clampedCount = clampedCount,
        invalidCount = invalidCount,
        skipCount = skipCount,
        dropCount = dropCount,
        repeatCount = repeatCount,
        pageLineCount = pageLineCount,
    )
}
