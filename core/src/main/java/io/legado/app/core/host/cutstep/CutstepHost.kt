package io.legado.app.core.host.cutstep

/**
 * 阶梯切档状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：页数、档数 ≥0 合法，负值落 Failed；页数为 0 或档数为 0 落 Empty；
 * 均分后余数依次加进前若干档；档深 <4 记浅档并落 Degraded；
 * 页码为闭区间且首尾相接、不重不漏；除法前先判档数非零。
 */
class CutstepHost {

    /** 当前切档结果（不可变，外部只读）。 */
    var state: StepResult = StepResult(
        totalPages = 0,
        tierCount = 0,
        tiers = emptyList(),
        shallowCount = 0,
    )
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: StepStage = StepStage.Empty
        private set

    /** Failed 原因码；常规态为 0。 */
    var reasonCode: Int = 0
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: StepMark = StepMark.READY
        private set

    /** 最近一次可读提示码；无提示为空串。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: CutstepStats = CutstepStats.Empty
        private set

    private var configured: Boolean = false

    /** 事件入口。 */
    fun dispatch(event: StepEvent): StepResult {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is StepEvent.Layout -> onLayout(event)
            StepEvent.Reset -> onReset()
        }
    }

    private fun onLayout(e: StepEvent.Layout): StepResult {
        if (e.totalPages < 0 || e.tierCount < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = StepMark.INVALID
            lastHint = "invalid-step-input"
            reasonCode = CODE_INVALID_INPUT
            stage = StepStage.Failed
            return state
        }
        if (e.totalPages == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = StepMark.PAGES_ZERO
            lastHint = "step-no-pages"
            reasonCode = 0
            state = StepResult(totalPages = 0, tierCount = e.tierCount, tiers = emptyList(), shallowCount = 0)
            configured = true
            stage = StepStage.Empty
            return state
        }
        if (e.tierCount == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = StepMark.TIERS_ZERO
            lastHint = "step-no-tiers"
            reasonCode = 0
            state = StepResult(totalPages = e.totalPages, tierCount = 0, tiers = emptyList(), shallowCount = 0)
            configured = true
            stage = StepStage.Empty
            return state
        }
        val base = e.totalPages / e.tierCount
        val rem = e.totalPages % e.tierCount
        val tiers = ArrayList<StepTier>(e.tierCount)
        var cursor = 0
        var shallow = 0
        for (i in 0 until e.tierCount) {
            val size = base + if (i < rem) 1 else 0
            val start = cursor + 1
            val end = cursor + size
            cursor = end
            val isShallow = size < MIN_DEPTH
            if (isShallow) shallow += 1
            tiers.add(
                StepTier(
                    seq = i + 1,
                    startPage = start,
                    endPage = end,
                    depth = size,
                    shallow = isShallow,
                ),
            )
        }
        state = StepResult(
            totalPages = e.totalPages,
            tierCount = e.tierCount,
            tiers = tiers,
            shallowCount = shallow,
        )
        configured = true
        reasonCode = 0
        stats = stats.copy(
            shallowCount = stats.shallowCount + shallow,
            tierTotal = stats.tierTotal + e.tierCount,
            pageTotal = stats.pageTotal + e.totalPages,
        )
        lastMark = if (shallow > 0) StepMark.SHALLOW else StepMark.READY
        lastHint = if (shallow > 0) "step-shallow-tier" else ""
        refreshStage(shallow > 0)
        return state
    }

    private fun onReset(): StepResult {
        state = StepResult(totalPages = 0, tierCount = 0, tiers = emptyList(), shallowCount = 0)
        configured = false
        stage = StepStage.Empty
        reasonCode = 0
        lastMark = StepMark.READY
        lastHint = ""
        return state
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage(shallow: Boolean) {
        if (stage == StepStage.Failed) return
        stage = when {
            !configured -> StepStage.Empty
            shallow -> StepStage.Degraded
            else -> StepStage.Ready
        }
    }

    companion object {
        /** 最小档深：小于该值判浅档。 */
        const val MIN_DEPTH = 4
        const val CODE_INVALID_INPUT = 1
    }
}
