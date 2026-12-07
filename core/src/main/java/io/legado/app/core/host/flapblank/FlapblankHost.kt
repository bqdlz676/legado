package io.legado.app.core.host.flapblank

/**
 * 护封空态 · 判定迁移器（纯 JVM，可单测；为什么这样做：评估参数进、文案条目出，
 * 三类空态的优先级与口径收口在本类；适用条件：不取系统钟、不读资源、不碰平台类型）。
 *
 * 口径要点（优先级自上而下，先命中先归）：
 * - ① 封面宽为 0 → NO_COVER_WIDE，落 Empty。
 * - ② 折口宽为 0 → NO_FLAP_WIDE，落 Empty。
 * - ③ 纸厚为 0 → BAD_PAPER，落 Empty。
 * - ④ 参数正常 → NONE，落 Ready。
 * - ⑤ 封面宽 / 折口宽 / 纸厚为负进 Failed；Failed 下再评估只计失败不改快照。
 * - ⑥ 四态 Ready / Degraded / Empty / Failed 封闭，无 null 兜底。
 */
class FlapblankHost {

    /** 当前空态快照（不可变，外部只读）。 */
    var state: BlankResult = BlankResult(
        active = false,
        kind = BlankKind.NONE,
        entry = BlankEntry.none(),
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: FlapblankStage = FlapblankStage.Ready
        private set

    /** Failed 原因；常规态为空串，不用 null 兜底。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: FlapblankMark = FlapblankMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: FlapblankStats = FlapblankStats.Empty
        private set

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: FlapblankEvent): BlankResult {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is FlapblankEvent.Evaluate -> onEvaluate(
                coverW = event.coverW,
                flapW = event.flapW,
                paperT = event.paperT,
                nowMs = event.nowMs,
            )
            is FlapblankEvent.Reset -> onReset()
        }
    }

    private fun onEvaluate(coverW: Int, flapW: Int, paperT: Int, nowMs: Long): BlankResult {
        if (stage == FlapblankStage.Failed) {
            lastMark = FlapblankMark.REJECTED
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            return state
        }
        if (coverW < 0 || flapW < 0 || paperT < 0) {
            fail("空态参数非法：coverW=$coverW flapW=$flapW paperT=$paperT")
            return state
        }
        stats = stats.copy(lastSeenMs = nowMs)

        when {
            coverW == 0 -> {
                val entry = BlankEntry.noCover(coverW)
                stage = FlapblankStage.Empty
                lastMark = FlapblankMark.BLANK
                stats = stats.copy(blankCount = stats.blankCount + 1)
                stats = stats.copy(noCoverCount = stats.noCoverCount + 1)
                state = BlankResult(active = true, kind = BlankKind.NO_COVER_WIDE, entry = entry)
            }
            flapW == 0 -> {
                val entry = BlankEntry.noFlap(flapW)
                stage = FlapblankStage.Empty
                lastMark = FlapblankMark.BLANK
                stats = stats.copy(blankCount = stats.blankCount + 1)
                stats = stats.copy(noFlapCount = stats.noFlapCount + 1)
                state = BlankResult(active = true, kind = BlankKind.NO_FLAP_WIDE, entry = entry)
            }
            paperT == 0 -> {
                val entry = BlankEntry.badPaper(paperT)
                stage = FlapblankStage.Empty
                lastMark = FlapblankMark.BLANK
                stats = stats.copy(blankCount = stats.blankCount + 1)
                stats = stats.copy(badPaperCount = stats.badPaperCount + 1)
                state = BlankResult(active = true, kind = BlankKind.BAD_PAPER, entry = entry)
            }
            else -> {
                stage = FlapblankStage.Ready
                lastMark = FlapblankMark.PLAIN
                stats = stats.copy(successCount = stats.successCount + 1)
                state = BlankResult(active = false, kind = BlankKind.NONE, entry = BlankEntry.none())
            }
        }
        return state
    }

    private fun onReset(): BlankResult {
        stage = FlapblankStage.Ready
        reason = ""
        lastMark = FlapblankMark.RESET
        state = BlankResult(active = false, kind = BlankKind.NONE, entry = BlankEntry.none())
        return state
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = FlapblankStage.Failed
        lastMark = FlapblankMark.INVALID
        stats = stats.copy(failedCount = stats.failedCount + 1)
    }
}
