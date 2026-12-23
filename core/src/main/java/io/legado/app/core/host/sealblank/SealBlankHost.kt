package io.legado.app.core.host.sealblank

/**
 * 无印章空态判定迁移器（纯 JVM，可单测；不读系统钟、不做 IO、不碰平台类型）。
 *
 * 判定口径（顺序收口）：
 * - 尚无印章 → [BlankCase.NONE]，空态；
 * - 有印章但边长小于等于 0 → [BlankCase.ZERO_SIZE]，空态；
 * - 边长齐备但纸色 alpha 为 0 → [BlankCase.INVALID_PAPER]，空态；
 * - 边长超上限按上限兜底收回，记 recovered；其余齐备 → [BlankCase.VALID]。
 * 文案键与建议逐字取自枚举，Host 不拼接用户数据。
 */
class SealBlankHost {

    /** 当前判定结果（不可变，外部只读）。 */
    var state: BlankResult = BlankResult(
        case = BlankCase.VALID,
        key = BlankCase.VALID.key,
        advice = BlankCase.VALID.advice,
        recovered = false,
    )
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: BlankStage = BlankStage.Empty
        private set

    /** Failed 原因码；常规态为 0。 */
    var reasonCode: Int = 0
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: BlankMark = BlankMark.PLAIN
        private set

    /** 最近一次可读提示码；无提示为空串。 */
    var lastHint: String = ""
        private set

    /** 最近一次事件携带的时间锚；Host 不读系统钟。 */
    var lastEventMs: Long = 0
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: SealBlankStats = SealBlankStats.Empty
        private set

    private var configured: Boolean = false
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: BlankEvent): BlankResult {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is BlankEvent.Inspect -> onInspect(event)
            is BlankEvent.Reset -> onReset()
        }
    }

    private fun onInspect(e: BlankEvent.Inspect): BlankResult {
        if (stage == BlankStage.Failed) {
            return reject()
        }
        lastEventMs = e.nowMs
        when {
            !e.hasSeal -> {
                state = BlankResult(BlankCase.NONE, BlankCase.NONE.key, BlankCase.NONE.advice, recovered = false)
                stage = BlankStage.Empty
                lastMark = BlankMark.NONE
                stats = stats.copy(noneCount = stats.noneCount + 1)
            }
            e.side <= 0 -> {
                state = BlankResult(BlankCase.ZERO_SIZE, BlankCase.ZERO_SIZE.key, BlankCase.ZERO_SIZE.advice, recovered = false)
                stage = BlankStage.Empty
                lastMark = BlankMark.ZERO_SIZE
                stats = stats.copy(zeroSizeCount = stats.zeroSizeCount + 1)
            }
            !isValid(e.paper) -> {
                state = BlankResult(BlankCase.INVALID_PAPER, BlankCase.INVALID_PAPER.key, BlankCase.INVALID_PAPER.advice, recovered = false)
                stage = BlankStage.Empty
                lastMark = BlankMark.INVALID_PAPER
                stats = stats.copy(invalidPaperCount = stats.invalidPaperCount + 1)
            }
            e.side > SIDE_MAX -> {
                state = BlankResult(BlankCase.VALID, BlankCase.VALID.key, BlankCase.VALID.advice, recovered = true)
                degraded = true
                lastMark = BlankMark.RECOVERED
                stats = stats.copy(recoveredCount = stats.recoveredCount + 1)
                stats = stats.copy(validCount = stats.validCount + 1)
                refreshStage()
            }
            else -> {
                state = BlankResult(BlankCase.VALID, BlankCase.VALID.key, BlankCase.VALID.advice, recovered = false)
                lastMark = BlankMark.PLAIN
                stats = stats.copy(validCount = stats.validCount + 1)
                refreshStage()
            }
        }
        configured = true
        reasonCode = 0
        return state
    }

    private fun onReset(): BlankResult {
        state = BlankResult(BlankCase.VALID, BlankCase.VALID.key, BlankCase.VALID.advice, recovered = false)
        configured = false
        degraded = false
        stage = BlankStage.Empty
        reasonCode = 0
        lastMark = BlankMark.PLAIN
        lastHint = ""
        lastEventMs = 0
        return state
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage() {
        if (stage == BlankStage.Failed) {
            return
        }
        stage = when {
            !configured -> BlankStage.Empty
            degraded -> BlankStage.Degraded
            else -> BlankStage.Ready
        }
    }

    private fun reject(): BlankResult {
        lastMark = BlankMark.REJECTED
        return state
    }

    private fun isValid(color: Int): Boolean = (color ushr 24) and 0xff != 0

    companion object {
        const val SIDE_MIN = 1
        const val SIDE_MAX = 96
        const val CODE_INVALID_INPUT = 1
    }
}
