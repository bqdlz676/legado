package io.legado.app.core.host.gluebed

/**
 * 书脊胶装上胶量宿主（纯 JVM，无 IO、无系统时钟、无协程、无正则、无随机）。
 *
 * 判定口径（按顺序命中即返回）：
 * - 书脊高或上胶厚为负数：进 Failed 态，给参数核对建议。
 * - 页数为非正数：进 Empty 态，给录入页数建议。
 * - 厚度低于页数一半（奇数向上取整）：进 Degraded 态，给补胶建议。
 * - 以上均未命中：进 Ready 态，给出可压合的正常文案。
 *
 * 胶量按书脊高 × 上胶厚 × 假定书深（100 毫米）估算，毫米立方折成立方厘，
 * 乘法先升 Long 再除，避免 Int 溢出；页数已先判零再做除法。
 */
class GluebedHost {

    private val recorder = GluebedStatsRecorder()

    private var initialized = false
    private var current: BedStage = BedStage.Empty
    private var last: BedOut = idleState()

    /** 投递一个上胶探测事件，返回上胶量结果。
     * 为什么单设事件入口：壳层只发封闭事件不直改内部状态，保证探测与复位共用同一套统计口径。 */
    fun accept(event: BedEvent): BedOut = when (event) {
        is BedEvent.Probe -> probe(
            spineHeight = event.spineHeight,
            glueThickness = event.glueThickness,
            pageCount = event.pageCount,
        )

        BedEvent.Reset -> onReset()
    }

    /** 上报书脊高、上胶厚与页数，返回胶量与浸胶判定。 */
    fun probe(spineHeight: Int, glueThickness: Int, pageCount: Int): BedOut {
        recorder.recordEvent()
        if (spineHeight < 0 || glueThickness < 0) {
            recorder.recordFailed()
            recorder.recordIllegalNegative()
            current = BedStage.Failed
            initialized = true
            last = bedOut(spineHeight, glueThickness, pageCount, 0L, false, 0, KEY_ILLEGAL, MSG_ILLEGAL, SUG_ILLEGAL, REASON_ILLEGAL)
            return last
        }
        if (pageCount <= 0) {
            recorder.recordEmpty()
            recorder.recordPagesZero()
            current = BedStage.Empty
            initialized = true
            last = bedOut(spineHeight, glueThickness, pageCount, 0L, false, 0, KEY_PAGES, MSG_PAGES, SUG_PAGES, REASON_PAGES)
            return last
        }
        val halfNeeded = (pageCount + 1) / 2
        val enough = glueThickness >= halfNeeded
        val amount = spineHeight.toLong() * glueThickness.toLong() * DEPTH_MM / MM3_PER_CM3
        val suggested = if (glueThickness < halfNeeded) halfNeeded else glueThickness
        if (!enough) {
            recorder.recordDegraded()
            recorder.recordSoakedThin()
            current = BedStage.Degraded
            initialized = true
            last = bedOut(spineHeight, glueThickness, pageCount, amount, false, suggested, KEY_THIN, MSG_THIN, SUG_THIN, REASON_THIN)
            return last
        }
        recorder.recordReady()
        recorder.recordSoakedOk()
        current = BedStage.Ready
        initialized = true
        last = bedOut(spineHeight, glueThickness, pageCount, amount, true, suggested, KEY_READY, MSG_READY, SUG_READY, REASON_OK)
        return last
    }

    /** 当前上胶量只读结果。 */
    fun state(): BedOut = last

    /** 当前宿主显式状态。 */
    fun stage(): BedStage = if (!initialized) BedStage.Empty else current

    /** 当前累计统计只读快照。 */
    fun stats(): GluebedStats = recorder.snapshot()

    private fun onReset(): BedOut {
        initialized = false
        current = BedStage.Empty
        last = idleState()
        return last
    }

    private fun idleState(): BedOut =
        BedOut(0, 0, 0, 0L, false, 0, "", "", "", REASON_OK)

    private fun bedOut(
        spineHeight: Int,
        glueThickness: Int,
        pageCount: Int,
        amount: Long,
        enough: Boolean,
        suggested: Int,
        key: String,
        message: String,
        suggestion: String,
        reason: String,
    ): BedOut = BedOut(spineHeight, glueThickness, pageCount, amount, enough, suggested, key, message, suggestion, reason)

    private companion object {
        const val DEPTH_MM = 100
        const val MM3_PER_CM3 = 1000L

        const val KEY_ILLEGAL = "glue.bed.illegal"
        const val KEY_PAGES = "glue.bed.pages"
        const val KEY_THIN = "glue.bed.thin"
        const val KEY_READY = "glue.bed.ready"

        const val MSG_ILLEGAL = "书脊高或上胶厚为负数，参数非法。"
        const val MSG_PAGES = "页数为 0，无法估算上胶量。"
        const val MSG_THIN = "上胶厚度不足，书芯浸胶不够。"
        const val MSG_READY = "上胶厚度达到浸胶下限。"

        const val SUG_ILLEGAL = "核对书脊高与上胶厚，确保均为非负整数。"
        const val SUG_PAGES = "录入章节页数后再估算上胶量。"
        const val SUG_THIN = "按页数的一半以上补涂上胶层。"
        const val SUG_READY = "保持当前上胶厚度即可压合。"

        const val REASON_ILLEGAL = "illegal"
        const val REASON_PAGES = "pages"
        const val REASON_THIN = "thin"
        const val REASON_OK = "ok"
    }
}
