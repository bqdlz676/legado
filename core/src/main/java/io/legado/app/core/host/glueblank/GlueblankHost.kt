package io.legado.app.core.host.glueblank

/**
 * 胶装空态宿主（纯 JVM，无 IO、无系统时钟、无协程、无正则、无随机）。
 *
 * 判定口径（按顺序命中即返回）：
 * - 书脊高为负：进 Failed 态，给尺寸核对建议。
 * - 上胶厚为负：进 Failed 态，给胶厚核对建议。
 * - 页数为负：进 Failed 态，给页数核对建议。
 * - 书脊高为 0：进 Empty 态，给测量书脊建议。
 * - 页数为 0：进 Empty 态，给录入页数建议。
 * - 上胶厚为 0：进 Degraded 态，给补胶建议。
 * - 以上均未命中：进 Ready 态，给出可装订的正常文案。
 */
class GlueblankHost {

    private val recorder = GlueblankStatsRecorder()

    private var initialized = false
    private var current: GlueBlankStage = GlueBlankStage.Empty
    private var last: GlueblankOut = idleState()

    /** 投递一个空态探测事件，返回空态文案结果。
     * 为什么单设事件入口：壳层只发封闭事件不直改内部状态，保证探测与复位共用同一套统计口径。 */
    fun accept(event: GlueBlankEvent): GlueblankOut = when (event) {
        is GlueBlankEvent.Probe -> probe(
            spineHeight = event.spineHeight,
            glueThickness = event.glueThickness,
            pageCount = event.pageCount,
        )

        GlueBlankEvent.Reset -> onReset()
    }

    /** 上报书脊高、上胶厚与页数，返回命中的空态文案。 */
    fun probe(spineHeight: Int, glueThickness: Int, pageCount: Int): GlueblankOut {
        recorder.recordEvent()
        if (spineHeight < 0) {
            recorder.recordFailed()
            recorder.recordHeightNegative()
            current = GlueBlankStage.Failed
            initialized = true
            last = out(spineHeight, glueThickness, pageCount, KEY_HEIGHT_NEG, MSG_HEIGHT_NEG, SUG_HEIGHT_NEG, REASON_HEIGHT_NEG)
            return last
        }
        if (glueThickness < 0) {
            recorder.recordFailed()
            recorder.recordThicknessIllegal()
            current = GlueBlankStage.Failed
            initialized = true
            last = out(spineHeight, glueThickness, pageCount, KEY_THICKNESS, MSG_THICKNESS, SUG_THICKNESS, REASON_THICKNESS)
            return last
        }
        if (pageCount < 0) {
            recorder.recordFailed()
            recorder.recordPagesNegative()
            current = GlueBlankStage.Failed
            initialized = true
            last = out(spineHeight, glueThickness, pageCount, KEY_PAGES_NEG, MSG_PAGES_NEG, SUG_PAGES_NEG, REASON_PAGES_NEG)
            return last
        }
        if (spineHeight == 0) {
            recorder.recordEmpty()
            recorder.recordHeightZero()
            current = GlueBlankStage.Empty
            initialized = true
            last = out(spineHeight, glueThickness, pageCount, KEY_HEIGHT, MSG_HEIGHT, SUG_HEIGHT, REASON_HEIGHT)
            return last
        }
        if (pageCount == 0) {
            recorder.recordEmpty()
            recorder.recordPagesZero()
            current = GlueBlankStage.Empty
            initialized = true
            last = out(spineHeight, glueThickness, pageCount, KEY_PAGES, MSG_PAGES, SUG_PAGES, REASON_PAGES)
            return last
        }
        if (glueThickness == 0) {
            recorder.recordDegraded()
            recorder.recordBorderlineZero()
            current = GlueBlankStage.Degraded
            initialized = true
            last = out(spineHeight, glueThickness, pageCount, KEY_THICKNESS_ZERO, MSG_THICKNESS_ZERO, SUG_THICKNESS_ZERO, REASON_THICKNESS_ZERO)
            return last
        }
        recorder.recordReady()
        current = GlueBlankStage.Ready
        initialized = true
        last = out(spineHeight, glueThickness, pageCount, KEY_READY, MSG_READY, SUG_READY, REASON_OK)
        return last
    }

    /** 当前文案只读结果。 */
    fun state(): GlueblankOut = last

    /** 当前宿主显式状态。 */
    fun stage(): GlueBlankStage = if (!initialized) GlueBlankStage.Empty else current

    /** 当前累计统计只读快照。 */
    fun stats(): GlueblankStats = recorder.snapshot()

    private fun onReset(): GlueblankOut {
        initialized = false
        current = GlueBlankStage.Empty
        last = idleState()
        return last
    }

    private fun idleState(): GlueblankOut =
        GlueblankOut(0, 0, 0, "", "", "", REASON_OK)

    private fun out(
        spineHeight: Int,
        glueThickness: Int,
        pageCount: Int,
        key: String,
        message: String,
        suggestion: String,
        reason: String,
    ): GlueblankOut = GlueblankOut(
        spineHeight,
        glueThickness,
        pageCount,
        key,
        message,
        suggestion,
        reason,
    )

    private companion object {
        const val KEY_HEIGHT_NEG = "glue.blank.heightneg"
        const val KEY_THICKNESS = "glue.blank.thickness"
        const val KEY_PAGES_NEG = "glue.blank.pagesneg"
        const val KEY_HEIGHT = "glue.blank.height"
        const val KEY_PAGES = "glue.blank.pages"
        const val KEY_THICKNESS_ZERO = "glue.blank.thicknesszero"
        const val KEY_READY = "glue.blank.ready"

        const val MSG_HEIGHT_NEG = "书脊高为负数，尺寸非法。"
        const val MSG_THICKNESS = "上胶厚为负数，参数非法。"
        const val MSG_PAGES_NEG = "页数为负数，参数非法。"
        const val MSG_HEIGHT = "书脊高为 0，尚未测量书脊。"
        const val MSG_PAGES = "页数为 0，尚未录入章节页数。"
        const val MSG_THICKNESS_ZERO = "上胶厚为 0，书脊尚未上胶。"
        const val MSG_READY = "装订参数齐全，可以上胶压合。"

        const val SUG_HEIGHT_NEG = "核对书脊高，确保为非负整数毫米。"
        const val SUG_THICKNESS = "核对上胶厚，确保为非负整数毫米。"
        const val SUG_PAGES_NEG = "核对章节页数，确保为非负整数。"
        const val SUG_HEIGHT = "量取书脊高度后再执行胶装。"
        const val SUG_PAGES = "录入章节页数后再执行胶装。"
        const val SUG_THICKNESS_ZERO = "在书脊上补涂一层胶。"
        const val SUG_READY = "确认对齐书芯后压合定型。"

        const val REASON_HEIGHT_NEG = "heightneg"
        const val REASON_THICKNESS = "thickness"
        const val REASON_PAGES_NEG = "pagesneg"
        const val REASON_HEIGHT = "height"
        const val REASON_PAGES = "pages"
        const val REASON_THICKNESS_ZERO = "thicknesszero"
        const val REASON_OK = "ok"
    }
}
