package io.legado.app.core.host.lotusstep

/**
 * 莲纹压印·层径递降状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：层数、基径 ≥0 合法，负值落 Failed；基径为零落 Failed；层数为零落 Empty；
 * 层径自外向内 = 基径 ×（层数 - 层序）/ 层数；每层瓣数 = 层径 / 瓣距单位；
 * 总瓣数 = 各层瓣数合计；层数 >3 判需限层落 Degraded。除法前先判层数非零；
 * 乘积走 Long 中间量防整型溢出；nowMs 仅入参透传。
 */
class LotusstepHost {

    /** 当前层叠结论（不可变，外部只读）。 */
    var state: StepResolution = StepResolution(
        reason = StepReason.READY,
        messageKey = "",
        adviceKey = "",
        resolved = false,
        layerCount = 0,
        baseDiameter = 0,
        layerDiameters = emptyList(),
        layerPetals = emptyList(),
        totalPetals = 0,
        needLimit = false,
        advisedLayers = 0,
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
    var stats: LotusstepStats = LotusstepStats.Empty
        private set

    private var configured: Boolean = false

    /** 事件入口。 */
    fun dispatch(event: StepEvent): StepResolution {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is StepEvent.Inspect -> onInspect(event)
            StepEvent.Reset -> onReset()
        }
    }

    private fun onInspect(e: StepEvent.Inspect): StepResolution {
        if (e.layerCount < 0 || e.baseDiameter < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = StepMark.INVALID
            lastHint = "lotusstep-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = StepStage.Failed
            return state
        }
        if (e.baseDiameter == 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = StepMark.INVALID
            lastHint = "lotusstep-diameter-zero"
            reasonCode = CODE_DIAMETER_ZERO
            stage = StepStage.Failed
            return state
        }
        if (e.layerCount == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = StepMark.LAYER_ZERO
            lastHint = "lotusstep-layer-zero"
            reasonCode = 0
            state = StepResolution(
                reason = StepReason.LAYER_ZERO,
                messageKey = "lotusstep-layer-zero",
                adviceKey = "lotusstep-advice-add-layer",
                resolved = false,
                layerCount = 0,
                baseDiameter = e.baseDiameter,
                layerDiameters = emptyList(),
                layerPetals = emptyList(),
                totalPetals = 0,
                needLimit = false,
                advisedLayers = ADVISED_LAYERS,
            )
            configured = true
            stage = StepStage.Empty
            return state
        }
        val diameters = ArrayList<Int>(e.layerCount)
        val petals = ArrayList<Int>(e.layerCount)
        var total = 0
        for (i in 0 until e.layerCount) {
            val diameter = (e.baseDiameter.toLong() * (e.layerCount - i) / e.layerCount).toInt()
            val layerPetal = diameter / PETAL_UNIT
            diameters.add(diameter)
            petals.add(layerPetal)
            total += layerPetal
        }
        val needLimit = e.layerCount > LAYER_LIMIT
        if (needLimit) {
            stats = stats.copy(
                degradedCount = stats.degradedCount + 1,
                limitNeededCount = stats.limitNeededCount + 1,
            )
            lastMark = StepMark.LIMIT_NEEDED
            lastHint = "lotusstep-limit-needed"
            reasonCode = 0
            state = StepResolution(
                reason = StepReason.LIMIT_NEEDED,
                messageKey = "lotusstep-limit-needed",
                adviceKey = "lotusstep-advice-cut-layer",
                resolved = false,
                layerCount = e.layerCount,
                baseDiameter = e.baseDiameter,
                layerDiameters = diameters,
                layerPetals = petals,
                totalPetals = total,
                needLimit = true,
                advisedLayers = ADVISED_LAYERS,
            )
            configured = true
            stage = StepStage.Degraded
            return state
        }
        stats = stats.copy(readyCount = stats.readyCount + 1)
        lastMark = StepMark.READY
        lastHint = ""
        reasonCode = 0
        state = StepResolution(
            reason = StepReason.READY,
            messageKey = "lotusstep-ready",
            adviceKey = "lotusstep-advice-none",
            resolved = true,
            layerCount = e.layerCount,
            baseDiameter = e.baseDiameter,
            layerDiameters = diameters,
            layerPetals = petals,
            totalPetals = total,
            needLimit = false,
            advisedLayers = ADVISED_LAYERS,
        )
        configured = true
        stage = StepStage.Ready
        return state
    }

    private fun onReset(): StepResolution {
        state = StepResolution(
            reason = StepReason.READY,
            messageKey = "",
            adviceKey = "",
            resolved = false,
            layerCount = 0,
            baseDiameter = 0,
            layerDiameters = emptyList(),
            layerPetals = emptyList(),
            totalPetals = 0,
            needLimit = false,
            advisedLayers = 0,
        )
        configured = false
        stage = StepStage.Empty
        reasonCode = 0
        lastMark = StepMark.READY
        lastHint = ""
        return state
    }

    companion object {
        const val CODE_INVALID_INPUT = 1
        const val CODE_DIAMETER_ZERO = 2
        const val LAYER_LIMIT = 3
        const val ADVISED_LAYERS = 3
        const val PETAL_UNIT = 10
    }
}
