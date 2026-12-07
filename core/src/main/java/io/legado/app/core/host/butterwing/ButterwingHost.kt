package io.legado.app.core.host.butterwing

/**
 * 蝶翼对称性测算状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：左右翼宽 ≥0 合法，负值落 Failed；两翼皆为 0 落 Empty；
 * 宽差 = 左右宽整数绝对差；总翼宽 = 左右宽之和；宽差严格大于容差 1 判需镜像修正并落 Degraded；
 * 建议修版与需修正同口径。nowMs 仅入参透传，不取系统时钟；包间互不 import。
 */
class ButterwingHost {

    /** 当前测算结果（不可变，外部只读）。 */
    var state: WingResult = WingResult(
        leftWidth = 0,
        rightWidth = 0,
        widthDiff = 0,
        totalWidth = 0,
        needMirrorFix = false,
        advisedMirror = false,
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
    var stats: ButterwingStats = ButterwingStats.Empty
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
        if (e.leftWidth < 0 || e.rightWidth < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = WingMark.INVALID
            lastHint = "butterwing-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = WingStage.Failed
            return state
        }
        if (e.leftWidth == 0 && e.rightWidth == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = WingMark.WING_ZERO
            lastHint = "butterwing-wing-zero"
            reasonCode = 0
            state = WingResult(
                leftWidth = 0,
                rightWidth = 0,
                widthDiff = 0,
                totalWidth = 0,
                needMirrorFix = false,
                advisedMirror = false,
            )
            configured = true
            stage = WingStage.Empty
            return state
        }
        val diff = if (e.leftWidth >= e.rightWidth) {
            e.leftWidth - e.rightWidth
        } else {
            e.rightWidth - e.leftWidth
        }
        val total = e.leftWidth + e.rightWidth
        val needMirrorFix = diff > MIRROR_TOLERANCE
        state = WingResult(
            leftWidth = e.leftWidth,
            rightWidth = e.rightWidth,
            widthDiff = diff,
            totalWidth = total,
            needMirrorFix = needMirrorFix,
            advisedMirror = needMirrorFix,
        )
        configured = true
        reasonCode = 0
        stats = stats.copy(
            mirrorFixCount = stats.mirrorFixCount + if (needMirrorFix) 1 else 0,
            widthTotal = stats.widthTotal + total,
            diffTotal = stats.diffTotal + diff,
        )
        lastMark = if (needMirrorFix) WingMark.MIRROR else WingMark.READY
        lastHint = if (needMirrorFix) "butterwing-mirror-fix" else ""
        refreshStage(needMirrorFix)
        return state
    }

    private fun onReset(): WingResult {
        state = WingResult(
            leftWidth = 0,
            rightWidth = 0,
            widthDiff = 0,
            totalWidth = 0,
            needMirrorFix = false,
            advisedMirror = false,
        )
        configured = false
        stage = WingStage.Empty
        reasonCode = 0
        lastMark = WingMark.READY
        lastHint = ""
        return state
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage(mirror: Boolean) {
        if (stage == WingStage.Failed) return
        stage = when {
            !configured -> WingStage.Empty
            mirror -> WingStage.Degraded
            else -> WingStage.Ready
        }
    }

    companion object {
        /** 对称容差：宽差严格大于 1 才判需镜像修正。 */
        const val MIRROR_TOLERANCE = 1

        const val CODE_INVALID_INPUT = 1
    }
}
