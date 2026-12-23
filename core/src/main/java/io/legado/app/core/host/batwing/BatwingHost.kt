package io.legado.app.core.host.batwing

/**
 * 蝠翼折纹测算状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：翼展、折数 ≥0 合法，负值落 Failed；翼展为 0 或折数为 0 落 Empty；
 * 每折长 = 翼展 / 折数（整数商，除法前先判折数非零）；翼尖到中线距 = 翼展 / 2；
 * 折数严格大于上限 8 判需减折并落 Degraded；建议折数取上限 8，合规时回写原折数。
 * nowMs 仅入参透传，不取系统时钟；包间互不 import。
 */
class BatwingHost {

    /** 当前测算结果（不可变，外部只读）。 */
    var state: WingResult = WingResult(
        wingspan = 0,
        foldCount = 0,
        foldLength = 0,
        tipHalfSpan = 0,
        needReduceFolds = false,
        advisedFolds = 0,
    )
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: WingStage = WingStage.Empty
        private set

    /** Failed 原因码；常规态为 0。 */
    var reasonCode: Int = 0
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: WingMark = WingMark.READY
        private set

    /** 最近一次可读提示码；无提示为空串。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: BatwingStats = BatwingStats.Empty
        private set

    private var configured: Boolean = false

    /** 事件入口。 */
    fun dispatch(event: WingEvent): WingResult {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is WingEvent.Measure -> onMeasure(event)
            WingEvent.Reset -> onReset()
        }
    }

    private fun onMeasure(e: WingEvent.Measure): WingResult {
        if (e.wingspan < 0 || e.foldCount < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = WingMark.INVALID
            lastHint = "batwing-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = WingStage.Failed
            return state
        }
        if (e.wingspan == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = WingMark.SPAN_ZERO
            lastHint = "batwing-span-zero"
            reasonCode = 0
            state = WingResult(
                wingspan = 0,
                foldCount = e.foldCount,
                foldLength = 0,
                tipHalfSpan = 0,
                needReduceFolds = false,
                advisedFolds = 0,
            )
            configured = true
            stage = WingStage.Empty
            return state
        }
        if (e.foldCount == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = WingMark.FOLD_ZERO
            lastHint = "batwing-fold-zero"
            reasonCode = 0
            state = WingResult(
                wingspan = e.wingspan,
                foldCount = 0,
                foldLength = 0,
                tipHalfSpan = e.wingspan / HALF,
                needReduceFolds = false,
                advisedFolds = 0,
            )
            configured = true
            stage = WingStage.Empty
            return state
        }
        val foldLength = e.wingspan / e.foldCount
        val tipHalfSpan = e.wingspan / HALF
        val needReduceFolds = e.foldCount > FOLD_MAX
        val advisedFolds = if (needReduceFolds) FOLD_MAX else e.foldCount
        state = WingResult(
            wingspan = e.wingspan,
            foldCount = e.foldCount,
            foldLength = foldLength,
            tipHalfSpan = tipHalfSpan,
            needReduceFolds = needReduceFolds,
            advisedFolds = advisedFolds,
        )
        configured = true
        reasonCode = 0
        stats = stats.copy(
            reduceCount = stats.reduceCount + if (needReduceFolds) 1 else 0,
            spanTotal = stats.spanTotal + e.wingspan,
            foldTotal = stats.foldTotal + e.foldCount,
        )
        lastMark = if (needReduceFolds) WingMark.REDUCE else WingMark.READY
        lastHint = if (needReduceFolds) "batwing-reduce-folds" else ""
        refreshStage(needReduceFolds)
        return state
    }

    private fun onReset(): WingResult {
        state = WingResult(
            wingspan = 0,
            foldCount = 0,
            foldLength = 0,
            tipHalfSpan = 0,
            needReduceFolds = false,
            advisedFolds = 0,
        )
        configured = false
        stage = WingStage.Empty
        reasonCode = 0
        lastMark = WingMark.READY
        lastHint = ""
        return state
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage(reduce: Boolean) {
        if (stage == WingStage.Failed) return
        stage = when {
            !configured -> WingStage.Empty
            reduce -> WingStage.Degraded
            else -> WingStage.Ready
        }
    }

    companion object {
        /** 折数上限：超过即判需减折。 */
        const val FOLD_MAX = 8

        /** 中线除数：翼展对折得翼尖到中线距。 */
        const val HALF = 2

        const val CODE_INVALID_INPUT = 1
    }
}
