package io.legado.app.core.host.gooseblank

/**
 * 雁阵纹压印·空态巡检主机（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径（按优先级从上到下短路）：
 * 1. 雁数、雁宽任一为负先落 Failed。
 * 2. 雁数为零：空态类别 [KIND_COUNT_ZERO]，文案键 gooseblank-count-zero。
 * 3. 阵角小于零或大于 180 度：空态类别 [KIND_ANGLE_INVALID]，文案键 gooseblank-angle-invalid。
 * 4. 雁宽为零：空态类别 [KIND_WIDTH_ZERO]，文案键 gooseblank-width-zero。
 * 5. 雁数为一：降级提示单雁不成阵；参数齐备落 Ready。
 * 6. 纯 JVM，无平台依赖与协程；nowMs 仅入参透传；包间互不 import。
 */
class GooseblankHost {

    /** 当前巡检结果（不可变，外部只读）。 */
    var state: BlankResult = BlankResult(
        emptyKind = KIND_NONE,
        copyKey = "",
        suggestion = "",
        gooseCount = 0,
        angleDeg = 0,
        gooseWidth = 0,
    )
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: BlankStage = BlankStage.Empty
        private set

    /** Failed 原因码；常规态为 0。 */
    var reasonCode: Int = 0
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: BlankMark = BlankMark.READY
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: GooseblankStats = GooseblankStats.Empty
        private set

    private var configured: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发；判定口径只在本宿主管，壳层不直改巡检结果。 */
    fun dispatch(event: BlankEvent): BlankResult {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is BlankEvent.Inspect -> onInspect(event)
            BlankEvent.Reset -> onReset()
        }
    }

    private fun onInspect(e: BlankEvent.Inspect): BlankResult {
        if (e.gooseCount < 0 || e.gooseWidth < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = BlankMark.INVALID
            reasonCode = CODE_INVALID_INPUT
            stage = BlankStage.Failed
            return state
        }
        if (e.gooseCount == 0) {
            return settleEmpty(
                kind = KIND_COUNT_ZERO,
                mark = BlankMark.COUNT_ZERO,
                copyKey = "gooseblank-count-zero",
                suggestion = "添雁后再布阵",
                e = e,
            )
        }
        if (e.angleDeg < 0 || e.angleDeg > MAX_ANGLE) {
            return settleEmpty(
                kind = KIND_ANGLE_INVALID,
                mark = BlankMark.ANGLE_INVALID,
                copyKey = "gooseblank-angle-invalid",
                suggestion = "阵角须在零至一百八十度之间",
                e = e,
            )
        }
        if (e.gooseWidth == 0) {
            return settleEmpty(
                kind = KIND_WIDTH_ZERO,
                mark = BlankMark.WIDTH_ZERO,
                copyKey = "gooseblank-width-zero",
                suggestion = "给定雁宽后再排相邻雁距",
                e = e,
            )
        }
        if (e.gooseCount == 1) {
            state = BlankResult(
                emptyKind = KIND_NONE,
                copyKey = "gooseblank-single",
                suggestion = "单雁不成阵，建议至少两雁",
                gooseCount = e.gooseCount,
                angleDeg = e.angleDeg,
                gooseWidth = e.gooseWidth,
            )
            configured = true
            reasonCode = 0
            stats = stats.copy(singleCount = stats.singleCount + 1)
            lastMark = BlankMark.SINGLE
            stage = BlankStage.Degraded
            return state
        }

        state = BlankResult(
            emptyKind = KIND_NONE,
            copyKey = "",
            suggestion = "",
            gooseCount = e.gooseCount,
            angleDeg = e.angleDeg,
            gooseWidth = e.gooseWidth,
        )
        configured = true
        reasonCode = 0
        lastMark = BlankMark.READY
        stage = BlankStage.Ready
        return state
    }

    private fun settleEmpty(
        kind: Int,
        mark: BlankMark,
        copyKey: String,
        suggestion: String,
        e: BlankEvent.Inspect,
    ): BlankResult {
        state = BlankResult(
            emptyKind = kind,
            copyKey = copyKey,
            suggestion = suggestion,
            gooseCount = e.gooseCount,
            angleDeg = e.angleDeg,
            gooseWidth = e.gooseWidth,
        )
        configured = true
        reasonCode = 0
        stats = stats.copy(emptyCount = stats.emptyCount + 1)
        lastMark = mark
        stage = BlankStage.Empty
        return state
    }

    private fun onReset(): BlankResult {
        state = BlankResult(
            emptyKind = KIND_NONE,
            copyKey = "",
            suggestion = "",
            gooseCount = 0,
            angleDeg = 0,
            gooseWidth = 0,
        )
        configured = false
        stage = BlankStage.Empty
        reasonCode = 0
        lastMark = BlankMark.READY
        return state
    }

    companion object {
        /** 非空态类别。 */
        const val KIND_NONE = 0

        /** 雁数为零类别。 */
        const val KIND_COUNT_ZERO = 1

        /** 阵角非法类别。 */
        const val KIND_ANGLE_INVALID = 2

        /** 雁宽为零类别。 */
        const val KIND_WIDTH_ZERO = 3

        /** 阵角合法上限：雁阵开合角取 0–180 度。 */
        const val MAX_ANGLE = 180

        const val CODE_INVALID_INPUT = 1
    }
}
