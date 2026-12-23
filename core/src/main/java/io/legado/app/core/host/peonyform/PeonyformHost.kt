package io.legado.app.core.host.peonyform

/**
 * 牡丹纹压印·瓣面排布主机（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径（按优先级从上到下短路）：
 * 1. 瓣数、花径任一为负先落 Failed。
 * 2. 瓣数为零落 Empty（PETAL_ZERO）；花径为零或超 [MAX_DIAMETER] 落 Empty（DIAMETER_INVALID）。
 * 3. 每瓣开角 = 360 / 瓣数，整数度商；瓣数已先判零，除数安全。
 * 4. 外瓣长 = 花径 × [LEN_NUM] / [LEN_DEN]，整数像素商。
 * 5. 需内层判据：每瓣角严格大于 [INNER_ANGLE_BOUND] 度；需内层落 Degraded，建议瓣数取 [ADVISED_INNER_COUNT]。
 * 6. 纯 JVM，无平台依赖与协程；nowMs 仅入参透传；包间互不 import。
 */
class PeonyformHost {

    /** 当前排布结果（不可变，外部只读）。 */
    var state: FormResult = FormResult(
        petalCount = 0,
        flowerDiameter = 0,
        petalAngleDeg = 0,
        outerPetalLength = 0,
        needInnerLayer = false,
        advisedPetalCount = 0,
    )
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: FormStage = FormStage.Empty
        private set

    /** Failed 原因码；常规态为 0。 */
    var reasonCode: Int = 0
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: FormMark = FormMark.READY
        private set

    /** 最近一次可读提示码；无提示为空串。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: PeonyformStats = PeonyformStats.Empty
        private set

    private var configured: Boolean = false

    /** 事件入口。 */
    fun dispatch(event: FormEvent): FormResult {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is FormEvent.Form -> onForm(event)
            FormEvent.Reset -> onReset()
        }
    }

    private fun onForm(e: FormEvent.Form): FormResult {
        if (e.petalCount < 0 || e.flowerDiameter < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = FormMark.INVALID
            lastHint = "peonyform-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = FormStage.Failed
            return state
        }
        if (e.petalCount == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = FormMark.PETAL_ZERO
            lastHint = "peonyform-petal-zero"
            reasonCode = 0
            state = FormResult(
                petalCount = 0,
                flowerDiameter = e.flowerDiameter,
                petalAngleDeg = 0,
                outerPetalLength = 0,
                needInnerLayer = false,
                advisedPetalCount = 0,
            )
            configured = true
            stage = FormStage.Empty
            return state
        }
        if (e.flowerDiameter == 0 || e.flowerDiameter > MAX_DIAMETER) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = FormMark.DIAMETER_INVALID
            lastHint = "peonyform-diameter-invalid"
            reasonCode = 0
            state = FormResult(
                petalCount = e.petalCount,
                flowerDiameter = e.flowerDiameter,
                petalAngleDeg = 0,
                outerPetalLength = 0,
                needInnerLayer = false,
                advisedPetalCount = 0,
            )
            configured = true
            stage = FormStage.Empty
            return state
        }

        val petalAngleDeg = FULL_CIRCLE / e.petalCount
        val outerPetalLength = e.flowerDiameter * LEN_NUM / LEN_DEN
        val needInnerLayer = petalAngleDeg > INNER_ANGLE_BOUND
        val advisedRaw = if (needInnerLayer) ADVISED_INNER_COUNT else e.petalCount
        val advisedPetalCount = if (advisedRaw < ADVISED_FLOOR) ADVISED_FLOOR else advisedRaw

        state = FormResult(
            petalCount = e.petalCount,
            flowerDiameter = e.flowerDiameter,
            petalAngleDeg = petalAngleDeg,
            outerPetalLength = outerPetalLength,
            needInnerLayer = needInnerLayer,
            advisedPetalCount = advisedPetalCount,
        )
        configured = true
        reasonCode = 0
        stats = stats.copy(
            innerCount = stats.innerCount + if (needInnerLayer) 1 else 0,
            countTotal = stats.countTotal + e.petalCount,
            angleTotal = stats.angleTotal + petalAngleDeg,
            diameterTotal = stats.diameterTotal + e.flowerDiameter,
        )
        lastMark = if (needInnerLayer) FormMark.INNER else FormMark.READY
        lastHint = if (needInnerLayer) "peonyform-need-inner" else ""
        refreshStage(needInnerLayer)
        return state
    }

    private fun onReset(): FormResult {
        state = FormResult(
            petalCount = 0,
            flowerDiameter = 0,
            petalAngleDeg = 0,
            outerPetalLength = 0,
            needInnerLayer = false,
            advisedPetalCount = 0,
        )
        configured = false
        stage = FormStage.Empty
        reasonCode = 0
        lastMark = FormMark.READY
        lastHint = ""
        return state
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage(inner: Boolean) {
        if (stage == FormStage.Failed) return
        stage = when {
            !configured -> FormStage.Empty
            inner -> FormStage.Degraded
            else -> FormStage.Ready
        }
    }

    /** 第 index 瓣（零起）沿花径方向的外缘落点；下标为负按零起算。 */
    fun petalTipAt(index: Int): Int = index.coerceAtLeast(0) * state.outerPetalLength

    companion object {
        /** 整圆周：开角取 360 度均分到各瓣。 */
        const val FULL_CIRCLE = 360

        /** 需内层开角上限：每瓣角严格大于 20 度时补内层。 */
        const val INNER_ANGLE_BOUND = 20

        /** 外瓣长分子：花径 × 3。 */
        const val LEN_NUM = 3

        /** 外瓣长分母：花径 / 10。 */
        const val LEN_DEN = 10

        /** 花径合法上限：超此值判非法空态。 */
        const val MAX_DIAMETER = 1000

        /** 建议内层瓣数：开角收到 20 度以内的均分瓣数。 */
        const val ADVISED_INNER_COUNT = 18

        /** 建议瓣数下限：瓣形再疏也至少保留一瓣。 */
        const val ADVISED_FLOOR = 1

        const val CODE_INVALID_INPUT = 1
    }
}
