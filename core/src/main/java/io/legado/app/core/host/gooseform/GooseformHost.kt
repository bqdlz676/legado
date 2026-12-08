package io.legado.app.core.host.gooseform

/**
 * 雁阵纹压印·阵形排布主机（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：
 * 1. 雁数为负先落 Failed；阵角小于零或大于 180 度落 Empty（阵角非法）；雁数为零落 Empty。
 * 2. 横向步长取常量 [BASE_STEP]；纵向落差 = 步长 × 阵角 / 180，整数商，180 为常量不判零。
 * 3. 阵宽 = （雁数 - 1）× 横向步长；阵高 = （雁数 - 1）× 纵向落差；雁数为一时跨度为零。
 * 4. 需减雁判据：雁数超 [MAX_GEESE] 或阵宽超 [MAX_WIDTH]；建议雁数钳到 [MAX_GEESE]，下限 1。
 * 5. 纯 JVM，无平台依赖与协程；nowMs 仅入参透传；包间互不 import。
 */
class GooseformHost {

    /** 当前排布结果（不可变，外部只读）。 */
    var state: FormResult = FormResult(
        gooseCount = 0,
        angleDeg = 0,
        stepX = 0,
        stepY = 0,
        formationWidth = 0,
        formationHeight = 0,
        needTrim = false,
        advisedCount = 0,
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
    var stats: GooseformStats = GooseformStats.Empty
        private set

    private var configured: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发；排布口径只在本宿主管，壳层不直改阵形结果。 */
    fun dispatch(event: FormEvent): FormResult {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is FormEvent.Form -> onForm(event)
            FormEvent.Reset -> onReset()
        }
    }

    private fun onForm(e: FormEvent.Form): FormResult {
        if (e.gooseCount < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = FormMark.INVALID
            lastHint = "gooseform-invalid-count"
            reasonCode = CODE_INVALID_INPUT
            stage = FormStage.Failed
            return state
        }
        if (e.angleDeg < 0 || e.angleDeg > MAX_ANGLE) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = FormMark.ANGLE_INVALID
            lastHint = "gooseform-angle-invalid"
            reasonCode = 0
            state = FormResult(
                gooseCount = e.gooseCount,
                angleDeg = e.angleDeg,
                stepX = 0,
                stepY = 0,
                formationWidth = 0,
                formationHeight = 0,
                needTrim = false,
                advisedCount = 0,
            )
            configured = true
            stage = FormStage.Empty
            return state
        }
        if (e.gooseCount == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = FormMark.COUNT_ZERO
            lastHint = "gooseform-count-zero"
            reasonCode = 0
            state = FormResult(
                gooseCount = 0,
                angleDeg = e.angleDeg,
                stepX = 0,
                stepY = 0,
                formationWidth = 0,
                formationHeight = 0,
                needTrim = false,
                advisedCount = 0,
            )
            configured = true
            stage = FormStage.Empty
            return state
        }

        val stepX = BASE_STEP
        val stepY = BASE_STEP * e.angleDeg / MAX_ANGLE
        val span = e.gooseCount - 1
        val formationWidth = (span.toLong() * stepX).toInt()
        val formationHeight = (span.toLong() * stepY).toInt()
        val needTrim = e.gooseCount > MAX_GEESE || formationWidth > MAX_WIDTH
        val rawAdvised = if (needTrim) MAX_GEESE else e.gooseCount
        val advisedCount = if (rawAdvised < ADVISED_FLOOR) ADVISED_FLOOR else rawAdvised

        state = FormResult(
            gooseCount = e.gooseCount,
            angleDeg = e.angleDeg,
            stepX = stepX,
            stepY = stepY,
            formationWidth = formationWidth,
            formationHeight = formationHeight,
            needTrim = needTrim,
            advisedCount = advisedCount,
        )
        configured = true
        reasonCode = 0
        stats = stats.copy(
            trimCount = stats.trimCount + if (needTrim) 1 else 0,
            countTotal = stats.countTotal + e.gooseCount,
            angleTotal = stats.angleTotal + e.angleDeg,
        )
        lastMark = if (needTrim) FormMark.TRIM else FormMark.READY
        lastHint = if (needTrim) "gooseform-need-trim" else ""
        refreshStage(needTrim)
        return state
    }

    private fun onReset(): FormResult {
        state = FormResult(
            gooseCount = 0,
            angleDeg = 0,
            stepX = 0,
            stepY = 0,
            formationWidth = 0,
            formationHeight = 0,
            needTrim = false,
            advisedCount = 0,
        )
        configured = false
        stage = FormStage.Empty
        reasonCode = 0
        lastMark = FormMark.READY
        lastHint = ""
        return state
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage(trim: Boolean) {
        if (stage == FormStage.Failed) return
        stage = when {
            !configured -> FormStage.Empty
            trim -> FormStage.Degraded
            else -> FormStage.Ready
        }
    }

    /** 第 index 雁（零起）横向坐标偏移；下标为负按零起算。 */
    fun offsetXAt(index: Int): Int = index.coerceAtLeast(0) * state.stepX

    /** 第 index 雁（零起）纵向坐标偏移；下标为负按零起算。 */
    fun offsetYAt(index: Int): Int = index.coerceAtLeast(0) * state.stepY

    companion object {
        /** 横向步长：相邻两雁在阵形基线上的整数像素间距。 */
        const val BASE_STEP = 16

        /** 阵角合法上限：雁阵开合角取 0–180 度。 */
        const val MAX_ANGLE = 180

        /** 雁数上限：单阵排布的雁数封顶值。 */
        const val MAX_GEESE = 12

        /** 阵宽上限：阵宽超此值即提示减雁。 */
        const val MAX_WIDTH = 240

        /** 建议雁数下限：阵形再窄也至少保留一雁。 */
        const val ADVISED_FLOOR = 1

        const val CODE_INVALID_INPUT = 1
    }
}
