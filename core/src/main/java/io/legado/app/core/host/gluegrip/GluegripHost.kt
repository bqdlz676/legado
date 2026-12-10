package io.legado.app.core.host.gluegrip

/**
 * 拉力承力宿主（纯 JVM，无 IO、无系统时钟、无协程、无正则、无随机）。
 *
 * 判定口径（按顺序命中即返回）：
 * - 拉力不在 0..1000：进 Failed 态，给拉力量程提示。
 * - 页数为负数：进 Failed 态，给页数核对建议。
 * - 页数为 0：进 Empty 态，给录入页数建议。
 * - 每页承力低于 150：进 Degraded 态，给加大拉力建议。
 * - 以上均未命中：进 Ready 态，给出承力稳固的正常文案。
 *
 * 除法先判零；乘法先升 Long，建议拉力上限收口在 1000。
 */
class GluegripHost {

    private val recorder = GluegripStatsRecorder()

    private var initialized = false
    private var current: GripStage = GripStage.Empty
    private var last: GripOut = idleState()

    /** 投递一个拉力探测事件，返回承力判定结果。
     * 为什么单设事件入口：壳层只发封闭事件不直改内部状态，保证探测与复位共用同一套统计口径。 */
    fun accept(event: GripEvent): GripOut = when (event) {
        is GripEvent.Probe -> probe(
            pullForce = event.pullForce,
            pageCount = event.pageCount,
        )

        GripEvent.Reset -> onReset()
    }

    /** 上报拉力与页数，返回每页承力与脱页判定。 */
    fun probe(pullForce: Int, pageCount: Int): GripOut {
        recorder.recordEvent()
        if (pullForce < MIN_FORCE || pullForce > MAX_FORCE) {
            recorder.recordFailed()
            recorder.recordForceOutOfRange()
            current = GripStage.Failed
            initialized = true
            last = failedOut(pullForce, pageCount, KEY_FORCE, MSG_FORCE, SUG_FORCE, REASON_FORCE)
            return last
        }
        if (pageCount < 0) {
            recorder.recordFailed()
            recorder.recordPagesNegative()
            current = GripStage.Failed
            initialized = true
            last = failedOut(pullForce, pageCount, KEY_PAGES_NEG, MSG_PAGES_NEG, SUG_PAGES_NEG, REASON_PAGES_NEG)
            return last
        }
        if (pageCount == 0) {
            recorder.recordEmpty()
            recorder.recordPagesZero()
            current = GripStage.Empty
            initialized = true
            last = GripOut(
                pullForce,
                pageCount,
                0L,
                false,
                0,
                KEY_PAGES,
                MSG_PAGES,
                SUG_PAGES,
                REASON_PAGES,
            )
            return last
        }
        val perPage = pullForce.toLong() / pageCount.toLong()
        val detached = perPage < PER_PAGE_MIN
        val suggested = if (detached) suggestedPull(pageCount) else pullForce
        if (detached) {
            recorder.recordDegraded()
            recorder.recordDetachedRisk()
            current = GripStage.Degraded
            initialized = true
            last = GripOut(
                pullForce,
                pageCount,
                perPage,
                true,
                suggested,
                KEY_LOOSE,
                MSG_LOOSE,
                SUG_LOOSE,
                REASON_LOOSE,
            )
            return last
        }
        recorder.recordReady()
        recorder.recordHoldsFirm()
        current = GripStage.Ready
        initialized = true
        last = GripOut(
            pullForce,
            pageCount,
            perPage,
            false,
            suggested,
            KEY_READY,
            MSG_READY,
            SUG_READY,
            REASON_OK,
        )
        return last
    }

    /** 当前承力判定只读结果。 */
    fun state(): GripOut = last

    /** 当前宿主显式状态。 */
    fun stage(): GripStage = if (!initialized) GripStage.Empty else current

    /** 当前累计统计只读快照。 */
    fun stats(): GluegripStats = recorder.snapshot()

    private fun onReset(): GripOut {
        initialized = false
        current = GripStage.Empty
        last = idleState()
        return last
    }

    private fun idleState(): GripOut =
        GripOut(0, 0, 0L, false, 0, "", "", "", REASON_OK)

    private fun failedOut(
        pullForce: Int,
        pageCount: Int,
        key: String,
        message: String,
        suggestion: String,
        reason: String,
    ): GripOut = GripOut(
        pullForce,
        pageCount,
        0L,
        false,
        0,
        key,
        message,
        suggestion,
        reason,
    )

    private fun suggestedPull(pageCount: Int): Int {
        val needed = PER_PAGE_MIN.toLong() * pageCount.toLong()
        return if (needed >= MAX_FORCE.toLong()) MAX_FORCE else needed.toInt()
    }

    private companion object {
        const val MIN_FORCE = 0
        const val MAX_FORCE = 1000
        const val PER_PAGE_MIN = 150L

        const val KEY_FORCE = "glue.grip.force"
        const val KEY_PAGES_NEG = "glue.grip.pagesneg"
        const val KEY_PAGES = "glue.grip.pages"
        const val KEY_LOOSE = "glue.grip.loose"
        const val KEY_READY = "glue.grip.ready"

        const val MSG_FORCE = "拉力不在 0 到 1000 的量程内。"
        const val MSG_PAGES_NEG = "页数为负数，参数非法。"
        const val MSG_PAGES = "页数为 0，无法分摊拉力。"
        const val MSG_LOOSE = "每页承力不足，存在脱页风险。"
        const val MSG_READY = "每页承力达到装订下限。"

        const val SUG_FORCE = "把拉力调整到 0 到 1000 之间。"
        const val SUG_PAGES_NEG = "核对章节页数，确保为非负整数。"
        const val SUG_PAGES = "录入章节页数后再判定承力。"
        const val SUG_LOOSE = "加大装订拉力，使每页承力不低于 150。"
        const val SUG_READY = "保持当前拉力即可定型。"

        const val REASON_FORCE = "force"
        const val REASON_PAGES_NEG = "pagesneg"
        const val REASON_PAGES = "pages"
        const val REASON_LOOSE = "loose"
        const val REASON_OK = "ok"
    }
}
