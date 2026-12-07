package io.legado.app.core.host.creasedepth

/**
 * 折痕深度状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：强度 0–1000 合法，越界落 Failed；厚度档位 1–10 合法，小于 1 落 Failed，
 * 大于 10 夹紧到 10 并记 Degraded；明暗差 = 强度 × 夹紧后厚度 / 10；
 * 强度达到 [PRESS_THRESHOLD] 影响字压，字压余量 = 强度 - 阈值。
 */
class CreasedepthHost {

    /** 当前装配结果（不可变，外部只读）。 */
    var state: DepthResult = DepthResult(depth = 0, shadeDiff = 0, pressInk = false, pressure = 0)
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: DepthStage = DepthStage.Empty
        private set

    /** Failed 原因码；常规态为 0。 */
    var reasonCode: Int = 0
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: DepthMark = DepthMark.PLAIN
        private set

    /** 最近一次可读提示码；无提示为空串。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: CreasedepthStats = CreasedepthStats.Empty
        private set

    private var configured: Boolean = false

    /** 事件入口。 */
    fun dispatch(event: DepthEvent): DepthResult {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is DepthEvent.Define -> onDefine(event)
            DepthEvent.Reset -> onReset()
        }
    }

    private fun onDefine(e: DepthEvent.Define): DepthResult {
        if (e.strength < STRENGTH_MIN || e.strength > STRENGTH_MAX || e.thickness < THICK_MIN) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = DepthMark.INVALID
            lastHint = "invalid-crease-depth"
            reasonCode = CODE_INVALID_INPUT
            stage = DepthStage.Failed
            return state
        }
        val thicknessClamped: Boolean
        val thicknessAdj: Int
        if (e.thickness > THICK_MAX) {
            thicknessClamped = true
            thicknessAdj = THICK_MAX
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastHint = "thickness-clamped"
        } else {
            thicknessClamped = false
            thicknessAdj = e.thickness
            lastHint = ""
        }
        val shadeDiff = shadeDiff(e.strength, thicknessAdj)
        val pressInk = e.strength >= PRESS_THRESHOLD
        val pressure = if (pressInk) e.strength - PRESS_THRESHOLD else 0
        state = DepthResult(depth = e.strength, shadeDiff = shadeDiff, pressInk = pressInk, pressure = pressure)
        configured = true
        reasonCode = 0
        val bandMark = when {
            pressInk -> {
                stats = stats.copy(deepCount = stats.deepCount + 1, pressCount = stats.pressCount + 1)
                DepthMark.PRESS
            }
            e.strength == 0 -> DepthMark.PLAIN
            e.strength < SHALLOW_MAX -> {
                stats = stats.copy(shallowCount = stats.shallowCount + 1)
                DepthMark.SHALLOW
            }
            else -> {
                stats = stats.copy(deepCount = stats.deepCount + 1)
                DepthMark.MEDIUM
            }
        }
        lastMark = if (thicknessClamped) DepthMark.THICK_CLAMP else bandMark
        refreshStage()
        return state
    }

    /** 明暗差：除法前先判零，厚度档位已保证 ≥1，结果夹紧到 0–1000。 */
    private fun shadeDiff(strength: Int, thicknessAdj: Int): Int {
        if (thicknessAdj <= 0) return 0
        val raw = strength * thicknessAdj / SHADE_BASE
        return raw.coerceIn(0, STRENGTH_MAX)
    }

    private fun onReset(): DepthResult {
        state = DepthResult(depth = 0, shadeDiff = 0, pressInk = false, pressure = 0)
        configured = false
        stage = DepthStage.Empty
        reasonCode = 0
        lastMark = DepthMark.PLAIN
        lastHint = ""
        return state
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage() {
        if (stage == DepthStage.Failed) return
        stage = when {
            !configured -> DepthStage.Empty
            stats.clampedCount > 0 -> DepthStage.Degraded
            else -> DepthStage.Ready
        }
    }

    companion object {
        const val STRENGTH_MIN = 0
        const val STRENGTH_MAX = 1000
        const val THICK_MIN = 1
        const val THICK_MAX = 10
        const val PRESS_THRESHOLD = 700
        const val SHALLOW_MAX = 300
        const val SHADE_BASE = 10
        const val CODE_INVALID_INPUT = 1
    }
}
