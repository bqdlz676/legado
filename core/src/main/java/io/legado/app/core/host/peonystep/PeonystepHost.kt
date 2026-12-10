package io.legado.app.core.host.peonystep

/**
 * 牡丹纹压印·层径递降主机（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径（按优先级从上到下短路）：
 * 1. 层数、外层花径任一为负先落 Failed。
 * 2. 层数为零落 Empty（LAYER_ZERO）；外层花径为零落 Empty（DIAMETER_ZERO）。
 * 3. 第 i 层（零起）层径 = 外层花径 - i × [DESCENT]，低于 [MIN_DIAMETER] 按保底径取值；
 *    该层瓣数 = 层径 / [PETAL_UNIT]，整数商，瓣数单位为常量不判零。
 * 4. 总瓣数 = 各层瓣数求和；需限层判据：层数严格大于 [MAX_LAYER]，落 Degraded，建议层数钳到 [MAX_LAYER]。
 * 5. 纯 JVM，无平台依赖与协程；nowMs 仅入参透传；包间互不 import。
 */
class PeonystepHost {

    /** 当前递降结果（不可变，外部只读）。 */
    var state: StepResult = StepResult(
        layerCount = 0,
        baseDiameter = 0,
        layerPetals = emptyList(),
        totalPetals = 0,
        needLimitLayer = false,
        advisedLayerCount = 0,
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
    var stats: PeonystepStats = PeonystepStats.Empty
        private set

    private var configured: Boolean = false

    /** 事件入口。 */
    fun dispatch(event: StepEvent): StepResult {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is StepEvent.Inspect -> onInspect(event)
            StepEvent.Reset -> onReset()
        }
    }

    private fun onInspect(e: StepEvent.Inspect): StepResult {
        if (e.layerCount < 0 || e.baseDiameter < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = StepMark.INVALID
            lastHint = "peonystep-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = StepStage.Failed
            return state
        }
        if (e.layerCount == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = StepMark.LAYER_ZERO
            lastHint = "peonystep-layer-zero"
            reasonCode = 0
            state = StepResult(
                layerCount = 0,
                baseDiameter = e.baseDiameter,
                layerPetals = emptyList(),
                totalPetals = 0,
                needLimitLayer = false,
                advisedLayerCount = 0,
            )
            configured = true
            stage = StepStage.Empty
            return state
        }
        if (e.baseDiameter == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = StepMark.DIAMETER_ZERO
            lastHint = "peonystep-diameter-zero"
            reasonCode = 0
            state = StepResult(
                layerCount = e.layerCount,
                baseDiameter = 0,
                layerPetals = emptyList(),
                totalPetals = 0,
                needLimitLayer = false,
                advisedLayerCount = 0,
            )
            configured = true
            stage = StepStage.Empty
            return state
        }

        val layers = ArrayList<Int>()
        var total = 0
        for (i in 0 until e.layerCount) {
            val rawDiameter = (e.baseDiameter.toLong() - i.toLong() * DESCENT).toInt()
            val layerDiameter = if (rawDiameter < MIN_DIAMETER) MIN_DIAMETER else rawDiameter
            val petals = layerDiameter / PETAL_UNIT
            layers.add(petals)
            total += petals
        }
        val needLimitLayer = e.layerCount > MAX_LAYER
        val advisedRaw = if (needLimitLayer) MAX_LAYER else e.layerCount
        val advisedLayerCount = if (advisedRaw < ADVISED_FLOOR) ADVISED_FLOOR else advisedRaw

        state = StepResult(
            layerCount = e.layerCount,
            baseDiameter = e.baseDiameter,
            layerPetals = layers,
            totalPetals = total,
            needLimitLayer = needLimitLayer,
            advisedLayerCount = advisedLayerCount,
        )
        configured = true
        reasonCode = 0
        stats = stats.copy(
            limitCount = stats.limitCount + if (needLimitLayer) 1 else 0,
            layerTotal = stats.layerTotal + e.layerCount,
            petalTotal = stats.petalTotal + total,
            diameterTotal = stats.diameterTotal + e.baseDiameter,
        )
        lastMark = if (needLimitLayer) StepMark.LIMIT else StepMark.READY
        lastHint = if (needLimitLayer) "peonystep-need-limit" else ""
        refreshStage(needLimitLayer)
        return state
    }

    private fun onReset(): StepResult {
        state = StepResult(
            layerCount = 0,
            baseDiameter = 0,
            layerPetals = emptyList(),
            totalPetals = 0,
            needLimitLayer = false,
            advisedLayerCount = 0,
        )
        configured = false
        stage = StepStage.Empty
        reasonCode = 0
        lastMark = StepMark.READY
        lastHint = ""
        return state
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage(limit: Boolean) {
        if (stage == StepStage.Failed) return
        stage = when {
            !configured -> StepStage.Empty
            limit -> StepStage.Degraded
            else -> StepStage.Ready
        }
    }

    /** 第 index 层（零起）瓣数；越界按下界兜底返回 0，下标为负按零起算。 */
    fun petalsAtLayer(index: Int): Int {
        if (index < 0) return 0
        if (index >= state.layerPetals.size) return 0
        return state.layerPetals[index]
    }

    companion object {
        /** 层径递降步长：向内每一层直径收窄的整数像素。 */
        const val DESCENT = 20

        /** 层径保底：内层径再小也不低于此值。 */
        const val MIN_DIAMETER = 20

        /** 瓣数单位：层径 / 单位得该层瓣数。 */
        const val PETAL_UNIT = 12

        /** 层数上限：层数严格大于 3 即提示限层。 */
        const val MAX_LAYER = 3

        /** 建议层数下限：再疏也至少保留一层。 */
        const val ADVISED_FLOOR = 1

        const val CODE_INVALID_INPUT = 1
    }
}
