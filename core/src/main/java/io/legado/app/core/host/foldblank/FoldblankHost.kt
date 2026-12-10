package io.legado.app.core.host.foldblank

/**
 * 折角空态 · 判定迁移器（纯 JVM，可单测；为什么这样做：评估参数进、文案条目出，
 * 三类空态的优先级与口径收口在本类；适用条件：不取系统钟、不读资源、不碰平台类型）。
 *
 * 口径要点（优先级自上而下，先命中先归）：
 * - ① 页面宽或高为 0 → NO_PAGE_WIDE，落 Empty。
 * - ② 折边超过页面宽或高 → FOLD_OVERSIZE，落 Degraded（可缩回恢复）。
 * - ③ 顶点越出 [0,pageW]×[0,pageH] → VERTEX_OOB，落 Empty。
 * - ④ 参数正常 → NONE，落 Ready。
 * - ⑤ 宽高 / 折边为负进 Failed；Failed 下再评估只计失败不改快照。
 * - ⑥ 四态 Ready / Degraded / Empty / Failed 封闭，无 null 兜底。
 */
class FoldblankHost {

    /** 当前空态快照（不可变，外部只读）。 */
    var state: BlankResult = BlankResult(
        active = false,
        kind = BlankKind.NONE,
        entry = BlankEntry.none(),
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: FoldblankStage = FoldblankStage.Ready
        private set

    /** Failed 原因；常规态为空串，不用 null 兜底。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: FoldblankMark = FoldblankMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: FoldblankStats = FoldblankStats.Empty
        private set

    /** 事件入口：合法评估事件先计入事件总数，再按封闭集合分发；Reset 不进事件总数。 */
    fun dispatch(event: FoldblankEvent): BlankResult {
        when (event) {
            is FoldblankEvent.Evaluate -> stats = stats.copy(eventTotal = stats.eventTotal + 1)
            is FoldblankEvent.Reset -> Unit
        }
        return when (event) {
            is FoldblankEvent.Evaluate -> onEvaluate(
                pageW = event.pageW,
                pageH = event.pageH,
                side = event.side,
                vx = event.vx,
                vy = event.vy,
                nowMs = event.nowMs,
            )
            is FoldblankEvent.Reset -> onReset()
        }
    }

    private fun onEvaluate(pageW: Int, pageH: Int, side: Int, vx: Int, vy: Int, nowMs: Long): BlankResult {
        if (stage == FoldblankStage.Failed) {
            stats = stats.copy(failedCount = stats.failedCount + 1)
            return state
        }
        if (pageW < 0 || pageH < 0 || side < 0) {
            fail("参数非法：pageW=$pageW pageH=$pageH side=$side")
            return state
        }
        stats = stats.copy(lastSeenMs = nowMs)

        when {
            pageW <= 0 || pageH <= 0 -> {
                val entry = BlankEntry.noPage(pageW)
                stage = FoldblankStage.Empty
                lastMark = FoldblankMark.BLANK
                stats = stats.copy(blankCount = stats.blankCount + 1)
                stats = stats.copy(noPageCount = stats.noPageCount + 1)
                state = BlankResult(active = true, kind = BlankKind.NO_PAGE_WIDE, entry = entry)
            }
            side > pageW || side > pageH -> {
                val entry = BlankEntry.oversize(side, pageW, pageH)
                stage = FoldblankStage.Degraded
                lastMark = FoldblankMark.BLANK
                stats = stats.copy(blankCount = stats.blankCount + 1)
                stats = stats.copy(oversizeCount = stats.oversizeCount + 1)
                state = BlankResult(active = true, kind = BlankKind.FOLD_OVERSIZE, entry = entry)
            }
            vx < 0 || vx > pageW || vy < 0 || vy > pageH -> {
                val entry = BlankEntry.vertexOob(vx, vy)
                stage = FoldblankStage.Empty
                lastMark = FoldblankMark.BLANK
                stats = stats.copy(blankCount = stats.blankCount + 1)
                stats = stats.copy(oobCount = stats.oobCount + 1)
                state = BlankResult(active = true, kind = BlankKind.VERTEX_OOB, entry = entry)
            }
            else -> {
                stage = FoldblankStage.Ready
                lastMark = FoldblankMark.PLAIN
                stats = stats.copy(successCount = stats.successCount + 1)
                state = BlankResult(active = false, kind = BlankKind.NONE, entry = BlankEntry.none())
            }
        }
        return state
    }

    private fun onReset(): BlankResult {
        stage = FoldblankStage.Ready
        reason = ""
        lastMark = FoldblankMark.RESET
        state = BlankResult(active = false, kind = BlankKind.NONE, entry = BlankEntry.none())
        return state
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = FoldblankStage.Failed
        lastMark = FoldblankMark.INVALID
        stats = stats.copy(failedCount = stats.failedCount + 1)
    }
}
