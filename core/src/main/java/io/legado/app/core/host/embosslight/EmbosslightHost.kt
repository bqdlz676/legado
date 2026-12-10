package io.legado.app.core.host.embosslight

/**
 * 光照角度与金属度状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：角度 0–359 合法，越界落 Failed；金属度 0–1000 合法，小于 0 落 Failed，
 * 大于 1000 夹紧到 1000 并记 Degraded；高光位置按角度整数映射到千分比；
 * 反光带为 45–135 与 225–315，带内反光强度 ×12/10，带外 ×10/10；
 * 金属度与强度同时触阈才需二次反光，余量 = 强度 - 二次反光阈值。
 */
class EmbosslightHost {

    /** 当前装配结果（不可变，外部只读）。 */
    var state: LightResult = LightResult(highlightX = 0, highlightY = 0, reflectIntensity = 0, doubleReflect = false, reflectMargin = 0, bandCode = 0)
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: LightStage = LightStage.Empty
        private set

    /** Failed 原因码；常规态为 0。 */
    var reasonCode: Int = 0
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: LightMark = LightMark.PLAIN
        private set

    /** 最近一次可读提示码；无提示为空串。 */
    var lastHint: String = ""
        private set

    /** 最近一次事件时间戳；未装配为 0。 */
    var lastEventMs: Long = 0L
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: EmbosslightStats = EmbosslightStats.Empty
        private set

    private var configured: Boolean = false

    /**
     * 事件入口：每条事件先计入事件总数，再分派到反光装配判定或复位分支。
     * 先计总量是为了让观测打点连同非法与复位事件一起覆盖，不漏统计被拒收的入参。
     */
    fun dispatch(event: LightEvent): LightResult {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is LightEvent.Define -> onDefine(event)
            LightEvent.Reset -> onReset()
        }
    }

    private fun onDefine(e: LightEvent.Define): LightResult {
        if (e.angleDeg < ANGLE_MIN || e.angleDeg > ANGLE_MAX || e.metalness < METAL_MIN) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = LightMark.INVALID
            lastHint = "invalid-emboss-light"
            reasonCode = CODE_INVALID_INPUT
            stage = LightStage.Failed
            lastEventMs = e.nowMs
            return state
        }
        val metalClamped: Boolean
        val metalAdj: Int
        if (e.metalness > METAL_MAX) {
            metalClamped = true
            metalAdj = METAL_MAX
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastHint = "metalness-clamped"
        } else {
            metalClamped = false
            metalAdj = e.metalness
            lastHint = ""
        }
        val bandCode = if (inBand(e.angleDeg)) BAND_ON else BAND_OFF
        val factor = if (bandCode == BAND_ON) BAND_FACTOR else PLAIN_FACTOR
        val highlightX = e.angleDeg * RATIO_BASE / ANGLE_SPAN
        val yAngle = (e.angleDeg + Y_OFFSET) % ANGLE_SPAN
        val highlightY = yAngle * RATIO_BASE / ANGLE_SPAN
        val reflectIntensity = (metalAdj * factor / INTENSITY_BASE).coerceIn(0, METAL_MAX)
        val doubleReflect = metalAdj >= DOUBLE_METAL && reflectIntensity >= DOUBLE_INTENSITY
        val reflectMargin = if (doubleReflect) reflectIntensity - DOUBLE_INTENSITY else 0
        state = LightResult(
            highlightX = highlightX,
            highlightY = highlightY,
            reflectIntensity = reflectIntensity,
            doubleReflect = doubleReflect,
            reflectMargin = reflectMargin,
            bandCode = bandCode,
        )
        configured = true
        reasonCode = 0
        lastEventMs = e.nowMs
        if (bandCode == BAND_ON) {
            stats = stats.copy(bandCount = stats.bandCount + 1)
        }
        val bandMark = when {
            doubleReflect -> {
                stats = stats.copy(doubleCount = stats.doubleCount + 1)
                LightMark.DOUBLE
            }
            reflectIntensity >= HIGH_THRESHOLD -> LightMark.HIGH
            bandCode == BAND_ON -> LightMark.BAND
            else -> {
                stats = stats.copy(plainCount = stats.plainCount + 1)
                LightMark.PLAIN
            }
        }
        lastMark = if (metalClamped) LightMark.METAL_CLAMP else bandMark
        refreshStage()
        return state
    }

    /** 反光带：45–135 与 225–315 闭区间。 */
    private fun inBand(angle: Int): Boolean =
        (angle >= BAND_A_LO && angle <= BAND_A_HI) || (angle >= BAND_B_LO && angle <= BAND_B_HI)

    private fun onReset(): LightResult {
        state = LightResult(highlightX = 0, highlightY = 0, reflectIntensity = 0, doubleReflect = false, reflectMargin = 0, bandCode = 0)
        configured = false
        stage = LightStage.Empty
        reasonCode = 0
        lastMark = LightMark.PLAIN
        lastHint = ""
        lastEventMs = 0L
        return state
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage() {
        if (stage == LightStage.Failed) return
        stage = when {
            !configured -> LightStage.Empty
            stats.clampedCount > 0 -> LightStage.Degraded
            else -> LightStage.Ready
        }
    }

    companion object {
        const val ANGLE_MIN = 0
        const val ANGLE_MAX = 359
        const val ANGLE_SPAN = 360
        const val METAL_MIN = 0
        const val METAL_MAX = 1000
        const val RATIO_BASE = 1000
        const val INTENSITY_BASE = 10
        const val Y_OFFSET = 90
        const val BAND_OFF = 0
        const val BAND_ON = 1
        const val BAND_A_LO = 45
        const val BAND_A_HI = 135
        const val BAND_B_LO = 225
        const val BAND_B_HI = 315
        const val BAND_FACTOR = 12
        const val PLAIN_FACTOR = 10
        const val HIGH_THRESHOLD = 700
        const val DOUBLE_METAL = 850
        const val DOUBLE_INTENSITY = 900
        const val CODE_INVALID_INPUT = 1
    }
}
