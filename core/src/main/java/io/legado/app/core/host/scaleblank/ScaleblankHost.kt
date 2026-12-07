package io.legado.app.core.host.scaleblank

/**
 * 鳞纹空态装配迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径（整数几何）：
 * - 先判负值落 Failed；再按鳞径为零、版心非法、压深为零的次序落 Empty；
 * - 鳞径大于版心任一边落 Degraded；其余参数齐备落 Ready；
 * - 每种空态给稳定文案键与可读建议，空态面孔均不可接续动作；
 * - 四态 Ready / Degraded / Empty / Failed，Failed 一旦落定不被常规事件覆盖。
 */
class ScaleblankHost {

    /** 当前提示面孔（不可变，外部只读）。 */
    var state: BlankFace = BlankFace(
        kind = BlankKind.NONE,
        copyKey = "",
        suggestion = "",
        actionable = false,
        retryHint = "",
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

    /** 只读累计统计，不参与判定。 */
    var stats: ScaleblankStats = ScaleblankStats.Empty
        private set

    private var inspectedOnce: Boolean = false

    /** 事件入口。 */
    fun dispatch(event: BlankEvent): BlankFace {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is BlankEvent.Inspect -> onInspect(event)
            BlankEvent.Reset -> onReset()
        }
    }

    private fun onInspect(e: BlankEvent.Inspect): BlankFace {
        if (e.bodyWidth < 0 || e.bodyHeight < 0 || e.scaleDiameter < 0 || e.pressDepth < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = BlankMark.INVALID
            lastHint = "invalid-blank-input"
            reasonCode = CODE_INVALID_INPUT
            stage = BlankStage.Failed
            return state
        }
        inspectedOnce = true
        when {
            e.scaleDiameter == 0 -> {
                state = face(BlankKind.DIAM_ZERO)
                stats = stats.copy(
                    blankCount = stats.blankCount + 1,
                    diamZeroCount = stats.diamZeroCount + 1,
                )
                lastMark = BlankMark.DIAM_ZERO
                lastHint = "blank-diam-zero"
                stage = BlankStage.Empty
            }
            e.bodyWidth <= 0 || e.bodyHeight <= 0 -> {
                state = face(BlankKind.BODY_INVALID)
                stats = stats.copy(
                    blankCount = stats.blankCount + 1,
                    bodyInvalidCount = stats.bodyInvalidCount + 1,
                )
                lastMark = BlankMark.BODY_INVALID
                lastHint = "blank-body-invalid"
                stage = BlankStage.Empty
            }
            e.pressDepth == 0 -> {
                state = face(BlankKind.DEPTH_ZERO)
                stats = stats.copy(
                    blankCount = stats.blankCount + 1,
                    depthZeroCount = stats.depthZeroCount + 1,
                )
                lastMark = BlankMark.DEPTH_ZERO
                lastHint = "blank-depth-zero"
                stage = BlankStage.Empty
            }
            e.scaleDiameter > e.bodyWidth || e.scaleDiameter > e.bodyHeight -> {
                state = face(BlankKind.OVERSIZE)
                lastMark = BlankMark.OVERSIZE
                lastHint = "blank-oversize"
                stage = BlankStage.Degraded
            }
            else -> {
                state = face(BlankKind.NONE)
                stats = stats.copy(readyCount = stats.readyCount + 1)
                lastMark = BlankMark.READY
                lastHint = ""
                stage = BlankStage.Ready
            }
        }
        reasonCode = 0
        return state
    }

    /** 按分区给出稳定文案键、建议与重试提示。 */
    private fun face(kind: BlankKind): BlankFace = when (kind) {
        BlankKind.NONE -> BlankFace(
            kind = kind,
            copyKey = "scaleblank.ready",
            suggestion = "版心参数齐备，可铺鳞纹",
            actionable = true,
            retryHint = "",
        )
        BlankKind.DIAM_ZERO -> BlankFace(
            kind = kind,
            copyKey = "scaleblank.diam_zero",
            suggestion = "鳞径为零，请先设定鳞片直径",
            actionable = false,
            retryHint = "retry-set-diameter",
        )
        BlankKind.BODY_INVALID -> BlankFace(
            kind = kind,
            copyKey = "scaleblank.body_invalid",
            suggestion = "版心宽高需为正数，请调整版心尺寸",
            actionable = false,
            retryHint = "retry-set-body",
        )
        BlankKind.DEPTH_ZERO -> BlankFace(
            kind = kind,
            copyKey = "scaleblank.depth_zero",
            suggestion = "压深为零，请设定压印深度",
            actionable = false,
            retryHint = "retry-set-depth",
        )
        BlankKind.OVERSIZE -> BlankFace(
            kind = kind,
            copyKey = "scaleblank.oversize",
            suggestion = "鳞径大于版心，建议缩小鳞径",
            actionable = false,
            retryHint = "retry-shrink-diameter",
        )
    }

    private fun onReset(): BlankFace {
        state = BlankFace(
            kind = BlankKind.NONE,
            copyKey = "",
            suggestion = "",
            actionable = false,
            retryHint = "",
        )
        inspectedOnce = false
        stage = BlankStage.Empty
        reasonCode = 0
        lastMark = BlankMark.PLAIN
        lastHint = ""
        return state
    }

    companion object {
        /** 非法入参原因码。 */
        const val CODE_INVALID_INPUT = 1
    }
}
