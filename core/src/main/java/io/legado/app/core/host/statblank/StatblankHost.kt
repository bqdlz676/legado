package io.legado.app.core.host.statblank

/**
 * 统计空态判定状态机（纯 JVM，可单测；不读系统钟）。
 * 负分钟与重复天序号记损坏；空表判无记录；合法记录为零分钟或仅一天判不足一天；
 * 损坏与合法混杂降级；全损坏判失败。三类空态各配固定文案键与建议键。
 */
class StatblankHost {

    private var view: BlankView = baselineView()
    private var stage: BlankStage = BlankStage.Empty
    private val recorder = StatblankStatsRecorder()

    /** 投递事件，返回判定回执。 */
    fun accept(event: BlankEvent): BlankResult {
        recorder.recordEvent()
        return when (event) {
            is BlankEvent.Evaluate -> onEvaluate(event.days)
            is BlankEvent.Reset -> onReset()
        }
    }

    /** 当前空态视图只读快照。 */
    fun view(): BlankView = view

    /** 当前宿主四态。 */
    fun stage(): BlankStage = stage

    /** 当前累计统计只读快照。 */
    fun stats(): StatblankStats = recorder.snapshot()

    private fun onEvaluate(days: List<BlankDay>): BlankResult {
        if (days.isEmpty()) {
            view = BlankView(BlankKind.NoRecord, "stat.blank.no_record", "stat.blank.suggest.open_book", "")
            stage = BlankStage.Empty
            recorder.settle(BlankKind.NoRecord, false)
            return BlankResult(view, BlankMark.EmptySource, "无源记录")
        }
        val seen = LinkedHashMap<Int, Int>()
        var corrupt = 0
        for (day in days) {
            if (day.minutes < 0) {
                corrupt += 1
            } else if (seen.containsKey(day.dayIndex)) {
                corrupt += 1
            } else {
                seen[day.dayIndex] = day.minutes
            }
        }
        if (corrupt == days.size) {
            view = BlankView(BlankKind.Corrupted, "stat.blank.corrupted", "stat.blank.suggest.reindex", "全部记录损坏")
            stage = BlankStage.Failed
            recorder.settle(BlankKind.Corrupted, false)
            recorder.recordInvalid()
            return BlankResult(view, BlankMark.Invalid, "记录全为损坏")
        }
        val kind = classify(seen)
        view = viewFor(kind, "valid=${seen.size} corrupt=$corrupt")
        recorder.settle(kind, corrupt > 0)
        return when {
            corrupt > 0 -> {
                stage = BlankStage.Degraded
                BlankResult(view, BlankMark.Degraded, "合法与损坏记录混杂")
            }
            else -> {
                stage = BlankStage.Ready
                BlankResult(view, BlankMark.Ok, "")
            }
        }
    }

    private fun onReset(): BlankResult {
        view = baselineView()
        stage = BlankStage.Empty
        return BlankResult(view, BlankMark.Ok, "")
    }

    /** 纯函数分类：零分钟或仅一天判不足一天；其余回退无记录口径。 */
    private fun classify(byDay: Map<Int, Int>): BlankKind {
        val total = byDay.values.sum()
        return if (total == 0 || byDay.size <= 1) BlankKind.LessThanOneDay else BlankKind.NoRecord
    }

    private fun viewFor(kind: BlankKind, detail: String): BlankView {
        val keys = keysFor(kind)
        return BlankView(kind, keys.first, keys.second, detail)
    }

    private fun keysFor(kind: BlankKind): Pair<String, String> {
        return when (kind) {
            BlankKind.NoRecord -> Pair("stat.blank.no_record", "stat.blank.suggest.open_book")
            BlankKind.LessThanOneDay -> Pair("stat.blank.less_than_one_day", "stat.blank.suggest.keep_reading")
            BlankKind.Corrupted -> Pair("stat.blank.corrupted", "stat.blank.suggest.reindex")
        }
    }

    private fun baselineView(): BlankView {
        return BlankView(BlankKind.NoRecord, "stat.blank.no_record", "stat.blank.suggest.open_book", "")
    }
}
