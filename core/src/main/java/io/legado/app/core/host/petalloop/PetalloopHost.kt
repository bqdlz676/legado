package io.legado.app.core.host.petalloop

/**
 * 花边排花状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：总长、花距 ≥0 合法，负值落 Failed；总长为 0 或花距为 0 落 Empty；
 * 花朵数 = 总长 / 花距，余长 = 总长 % 花距；余长大于 0 记需收尾并落 Degraded；
 * 除法前先判花距非零；花位按 (花序) × 花距依次落定，首尾相接不重不漏。
 */
class PetalloopHost {

    /** 当前排布结果（不可变，外部只读）。 */
    var state: LoopResult = LoopResult(
        totalLength = 0,
        pitch = 0,
        flowerCount = 0,
        remainder = 0,
        needTail = false,
        flowers = emptyList(),
    )
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: LoopStage = LoopStage.Empty
        private set

    /** Failed 原因码；常规态为 0。 */
    var reasonCode: Int = 0
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: LoopMark = LoopMark.READY
        private set

    /** 最近一次可读提示码；无提示为空串。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: PetalloopStats = PetalloopStats.Empty
        private set

    private var configured: Boolean = false

    /** 事件入口。 */
    fun dispatch(event: LoopEvent): LoopResult {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is LoopEvent.Plan -> onPlan(event)
            LoopEvent.Reset -> onReset()
        }
    }

    private fun onPlan(e: LoopEvent.Plan): LoopResult {
        if (e.totalLength < 0 || e.pitch < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = LoopMark.INVALID
            lastHint = "loop-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = LoopStage.Failed
            return state
        }
        if (e.totalLength == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = LoopMark.LENGTH_ZERO
            lastHint = "loop-length-zero"
            reasonCode = 0
            state = LoopResult(
                totalLength = 0,
                pitch = e.pitch,
                flowerCount = 0,
                remainder = 0,
                needTail = false,
                flowers = emptyList(),
            )
            configured = true
            stage = LoopStage.Empty
            return state
        }
        if (e.pitch == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = LoopMark.PITCH_ZERO
            lastHint = "loop-pitch-zero"
            reasonCode = 0
            state = LoopResult(
                totalLength = e.totalLength,
                pitch = 0,
                flowerCount = 0,
                remainder = 0,
                needTail = false,
                flowers = emptyList(),
            )
            configured = true
            stage = LoopStage.Empty
            return state
        }
        val flowerCount = e.totalLength / e.pitch
        val remainder = e.totalLength % e.pitch
        val needTail = remainder > 0
        val flowers = ArrayList<LoopFlower>(flowerCount)
        for (i in 0 until flowerCount) {
            flowers.add(
                LoopFlower(seq = i + 1, offset = (i + 1) * e.pitch),
            )
        }
        state = LoopResult(
            totalLength = e.totalLength,
            pitch = e.pitch,
            flowerCount = flowerCount,
            remainder = remainder,
            needTail = needTail,
            flowers = flowers,
        )
        configured = true
        reasonCode = 0
        stats = stats.copy(
            tailCount = stats.tailCount + if (needTail) 1 else 0,
            flowerTotal = stats.flowerTotal + flowerCount,
            lengthTotal = stats.lengthTotal + e.totalLength,
        )
        lastMark = if (needTail) LoopMark.TAIL else LoopMark.READY
        lastHint = if (needTail) "loop-tail-needed" else ""
        refreshStage(needTail)
        return state
    }

    private fun onReset(): LoopResult {
        state = LoopResult(
            totalLength = 0,
            pitch = 0,
            flowerCount = 0,
            remainder = 0,
            needTail = false,
            flowers = emptyList(),
        )
        configured = false
        stage = LoopStage.Empty
        reasonCode = 0
        lastMark = LoopMark.READY
        lastHint = ""
        return state
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage(tail: Boolean) {
        if (stage == LoopStage.Failed) return
        stage = when {
            !configured -> LoopStage.Empty
            tail -> LoopStage.Degraded
            else -> LoopStage.Ready
        }
    }

    companion object {
        const val CODE_INVALID_INPUT = 1
    }
}
