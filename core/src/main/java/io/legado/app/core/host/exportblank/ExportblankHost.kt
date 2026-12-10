package io.legado.app.core.host.exportblank

/**
 * 空态判定迁移器（纯 JVM，可单测；无 IO / 协程 / 日志 / 随机 / 平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - totalCount 为 0 → NO_MARKS；范围内命中 0 → RANGE_EMPTY；重复数等于总数 → ALL_DUPLICATES；
 * - 其余计数自洽 → NONE 可导出；任一计数为负 → Degraded 非法态；
 * - 每类空态给稳定文案键与兜底建议；四态：Ready / Degraded / Empty / Failed。
 */
class ExportblankHost {

    /** 当前判定报告快照（不可变，外部只读）。 */
    var report: BlankReport = BlankReport(
        advice = BlankAdvice(kind = BlankKind.NONE, copyKey = "", suggestion = ""),
        markCount = 0,
        rangeCount = 0,
        duplicateCount = 0,
    )
        private set

    /** 宿主显式状态。 */
    var stage: BlankStage = BlankStage.Empty
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: BlankVerdict = BlankVerdict.INVALID
        private set

    /** 失败原因；常规态为空串，不做 null 兜底。 */
    var reason: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ExportblankStats = ExportblankStats.Empty
        private set

    /** 事件入口：每条事件先累计 eventTotal，再按 Assess 判定 / DataMissing 落失败 / Reset 清报告，判定与计数在同一处收口。 */
    fun dispatch(event: BlankEvent): BlankReport {
        stats = stats.bumpEvent(1)
        when (event) {
            is BlankEvent.Assess -> onAssess(event.markCount, event.rangeCount, event.duplicateCount, event.totalCount)
            is BlankEvent.DataMissing -> onDataMissing(event.reason)
            BlankEvent.Reset -> onReset()
        }
        return report
    }

    private fun onAssess(markCount: Int, rangeCount: Int, duplicateCount: Int, totalCount: Int) {
        if (markCount < 0 || rangeCount < 0 || duplicateCount < 0 || totalCount < 0) {
            stage = BlankStage.Degraded
            lastMark = BlankVerdict.INVALID
            publish(adviceInvalid(), markCount, rangeCount, duplicateCount)
            return
        }
        val advice: BlankAdvice
        when {
            totalCount == 0 -> {
                advice = adviceNoMarks()
                stage = BlankStage.Empty
                lastMark = BlankVerdict.NO_MARK
                stats = stats.bumpNoMarks(1)
            }
            rangeCount == 0 -> {
                advice = adviceRangeEmpty()
                stage = BlankStage.Empty
                lastMark = BlankVerdict.RANGE
                stats = stats.bumpRangeEmpty(1)
            }
            duplicateCount > 0 && duplicateCount == totalCount -> {
                advice = adviceAllDuplicates()
                stage = BlankStage.Empty
                lastMark = BlankVerdict.DUP
                stats = stats.bumpAllDuplicates(1)
            }
            else -> {
                advice = adviceReady()
                stage = BlankStage.Ready
                lastMark = BlankVerdict.READY
                stats = stats.bumpReady(1)
            }
        }
        publish(advice, markCount, rangeCount, duplicateCount)
    }

    private fun adviceNoMarks() = BlankAdvice(
        kind = BlankKind.NO_MARKS,
        copyKey = "blank.mark.none",
        suggestion = "先在正文中长按划出第一条批注。",
    )

    private fun adviceRangeEmpty() = BlankAdvice(
        kind = BlankKind.RANGE_EMPTY,
        copyKey = "blank.range.empty",
        suggestion = "调整章节区间或重新勾选要导出的划线。",
    )

    private fun adviceAllDuplicates() = BlankAdvice(
        kind = BlankKind.ALL_DUPLICATES,
        copyKey = "blank.duplicate.all",
        suggestion = "去除重复划线后再导出，或仅保留首条批注。",
    )

    private fun adviceReady() = BlankAdvice(
        kind = BlankKind.NONE,
        copyKey = "blank.ready",
        suggestion = "内容齐备，可执行导出。",
    )

    private fun adviceInvalid() = BlankAdvice(
        kind = BlankKind.NONE,
        copyKey = "blank.invalid",
        suggestion = "计数异常，请刷新后重试。",
    )

    private fun publish(advice: BlankAdvice, markCount: Int, rangeCount: Int, duplicateCount: Int) {
        report = BlankReport(
            advice = advice,
            markCount = markCount,
            rangeCount = rangeCount,
            duplicateCount = duplicateCount,
        )
    }

    private fun onReset() {
        report = BlankReport(
            advice = BlankAdvice(kind = BlankKind.NONE, copyKey = "", suggestion = ""),
            markCount = 0,
            rangeCount = 0,
            duplicateCount = 0,
        )
        stage = BlankStage.Empty
        lastMark = BlankVerdict.INVALID
        reason = ""
    }

    private fun onDataMissing(missing: String) {
        report = BlankReport(
            advice = BlankAdvice(kind = BlankKind.NONE, copyKey = "", suggestion = ""),
            markCount = 0,
            rangeCount = 0,
            duplicateCount = 0,
        )
        stage = BlankStage.Failed
        lastMark = BlankVerdict.INVALID
        reason = missing.ifEmpty { "source-missing" }
    }
}
