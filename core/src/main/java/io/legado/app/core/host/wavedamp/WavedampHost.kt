package io.legado.app.core.host.wavedamp

/**
 * 衰减传播迁移器（纯 JVM，可单测；全程整数，除法前先判零）。
 *
 * 判定口径：
 * - 先判时刻、周期、初幅、衰减量合法性，非法落 Failed，不抛异常；
 * - 已完成周期数 = nowMs 整除周期；相位增量 = 周期内残留毫秒 乘 360 整除周期；
 * - 当前相位 = 初相加相位增量，归一化到 0..359；
 * - 衰减后振幅 = max(0, 初幅 - 已完成周期数 乘 每周期衰减量)；
 * - 瞬时峰高 = 衰减振幅 乘 整数正弦表取值 整除 100；振幅不超过 2 记静止；
 * - 四态 Ready / Degraded / Empty / Failed。
 */
class WavedampHost {

    /** 初始占位面孔：未采样。 */
    var state: WavedampFace = emptyFace()
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: WavedampStage = WavedampStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: WavedampMark = WavedampMark.PLAIN
        private set

    /** 最近一次可读提示码（无则空串）。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: WavedampStats = WavedampStats.Empty
        private set

    /** 是否完成过至少一次合法采样。 */
    private var sampledOnce: Boolean = false

    /** 事件入口。 */
    fun dispatch(event: WavedampEvent): WavedampFace {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is WavedampEvent.Propagate -> onPropagate(
                event.nowMs,
                event.initialPhase,
                event.initialAmplitude,
                event.periodMs,
                event.decayPerCycle,
            )
            WavedampEvent.Reset -> onReset()
        }
    }

    /** 一次传播采样，装配对应面孔。 */
    fun propagate(
        nowMs: Long,
        initialPhase: Int,
        initialAmplitude: Int,
        periodMs: Long,
        decayPerCycle: Int,
    ): WavedampFace {
        if (nowMs < 0L) {
            return markInvalid("negative-time", "propagate time is negative")
        }
        if (periodMs <= 0L) {
            return markInvalid("non-positive-period", "period must be positive")
        }
        if (initialAmplitude < 0) {
            return markInvalid("negative-amplitude", "amplitude is negative")
        }
        if (decayPerCycle < 0) {
            return markInvalid("negative-decay", "decay per cycle is negative")
        }
        sampledOnce = true

        val completedCycles = (nowMs / periodMs).toInt()
        val remainderMs = nowMs % periodMs
        val phaseDelta = (remainderMs * 360L / periodMs).toInt()
        val rawPhase = initialPhase + phaseDelta
        val currentPhase = ((rawPhase % 360) + 360) % 360
        val decayedAmplitude = maxOf(0, initialAmplitude - completedCycles * decayPerCycle)
        val crestHeight = decayedAmplitude * sineUnit(currentPhase) / 100
        val staticFlag = decayedAmplitude <= STATIC_THRESHOLD

        val face = WavedampFace(
            nowMs = nowMs,
            initialPhase = initialPhase,
            currentPhase = currentPhase,
            initialAmplitude = initialAmplitude,
            decayedAmplitude = decayedAmplitude,
            completedCycles = completedCycles,
            crestHeight = crestHeight,
            staticFlag = staticFlag,
            copyKey = "wavedamp.trace",
            prompt = "相位 $currentPhase，衰减振幅 $decayedAmplitude",
        )
        state = face

        when {
            staticFlag -> {
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = WavedampMark.DEGRADED
                lastHint = "static"
            }
            else -> {
                stats = stats.copy(finishedCount = stats.finishedCount + 1)
                lastMark = WavedampMark.READY
                lastHint = ""
            }
        }
        refreshStage()
        return state
    }

    private fun onPropagate(
        nowMs: Long,
        initialPhase: Int,
        initialAmplitude: Int,
        periodMs: Long,
        decayPerCycle: Int,
    ): WavedampFace = propagate(nowMs, initialPhase, initialAmplitude, periodMs, decayPerCycle)

    private fun markInvalid(hint: String, cause: String): WavedampFace {
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
        lastMark = WavedampMark.INVALID
        lastHint = hint
        stage = WavedampStage.Failed
        reason = cause
        return state
    }

    private fun onReset(): WavedampFace {
        state = emptyFace()
        sampledOnce = false
        stage = WavedampStage.Empty
        reason = ""
        lastMark = WavedampMark.PLAIN
        lastHint = ""
        return state
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage() {
        if (stage == WavedampStage.Failed) return
        stage = when {
            stats.clampedCount > 0 -> WavedampStage.Degraded
            !sampledOnce -> WavedampStage.Empty
            else -> WavedampStage.Ready
        }
    }

    private fun emptyFace(): WavedampFace = WavedampFace(
        nowMs = 0L,
        initialPhase = 0,
        currentPhase = 0,
        initialAmplitude = 0,
        decayedAmplitude = 0,
        completedCycles = 0,
        crestHeight = 0,
        staticFlag = false,
        copyKey = "",
        prompt = "",
    )

    /**
     * 整数正弦查表：0..90° 每 15° 一档，取值 0..100；
     * 利用 180° 对称折回，避免任何浮点与三角函数调用。
     */
    private fun sineUnit(deg: Int): Int {
        val m = ((deg % 180) + 180) % 180
        val symmetric = if (m > 90) 180 - m else m
        val index = if (symmetric / 15 > SINE_TABLE.lastIndex) SINE_TABLE.lastIndex else symmetric / 15
        return SINE_TABLE[index]
    }

    companion object {
        /** 静止阈：衰减后振幅不超过该值即记静止。 */
        private const val STATIC_THRESHOLD = 2

        /** 正弦表：角度 0 / 15 / 30 / 45 / 60 / 75 / 90，取值放大到 100。 */
        private val SINE_TABLE = intArrayOf(0, 26, 50, 71, 87, 97, 100)
    }
}
