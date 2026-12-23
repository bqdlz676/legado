package io.legado.app.core.host.readingcryptoporticus2

import kotlin.math.min

/**
 * 阅览室地下廊状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，亮度钳制、
 * 辉光折算与巡廊完成判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖
 * 系统时钟、不碰平台类型、不启协程、不做 IO、不记日志、不取随机数）。
 *
 * 迁移要点（对应派单判据）：
 * - ① bayCount ∈ [2, 40]，构造入参越界先钳，运行期不变更。
 * - ② lampLevel 钳到 [0, 1]，越界计 clamped。
 * - ③ glow = lampLevel×0.9；Step 后 bays+1 封顶 bayCount。
 * - ④ bays >= bayCount 判 Walked（含等号）。
 * - ⑤ 同 l 再入 Light 辉光不变；满格再 Step 不变。
 * - ⑥ 四态 Dark / Lit / Walked / Sealed 穷尽。
 *
 * @param initial 构造入参规格；两维越界在构造时先钳到合法区间作为基线，Reset 回到该基线。
 */
class Readingcryptoporticus2Host(initial: CryptoporticusSpec) {

    private companion object {
        /** 廊间总数下限（判据①）。 */
        const val BAY_MIN = 2

        /** 廊间总数上限（判据①）。 */
        const val BAY_MAX = 40

        /** 亮度下限（判据②）。 */
        const val LAMP_MIN = 0f

        /** 亮度上限（判据②）。 */
        const val LAMP_MAX = 1f

        /** 辉光折算系数（判据③）。 */
        const val GLOW_FACTOR = 0.9f
    }

    /** 构造基线廊间总数（钳制后），运行期不变更。 */
    private val baseBayCount: Int = initial.bayCount.coerceIn(BAY_MIN, BAY_MAX)

    /** 构造基线亮度（钳制后），Reset 回到该值。 */
    private val baseLamp: Float = initial.lampLevel.coerceIn(LAMP_MIN, LAMP_MAX)

    /** 当前亮度（钳制后）。 */
    private var lampLevel: Float = baseLamp

    /** 已巡廊间数，仅 Step 自增并封顶 bayCount（判据③）。 */
    private var bays: Int = 0

    /** 当前辉光 = lampLevel×0.9（判据③）。 */
    private var glow: Float = baseLamp * GLOW_FACTOR

    /** 是否已点亮；Darken 清除（判据⑥ Lit）。 */
    private var litFlag: Boolean = false

    /** 是否已巡廊走完；Reset 才清除（判据⑥ Walked）。 */
    private var walkedFlag: Boolean = false

    /** 是否处于复位态；Reset 后置位，下一条非复位事件清除（判据⑥ Sealed）。 */
    private var sealedFlag: Boolean = false

    /** 上一条原始亮度；用于判据⑤幂等比对。 */
    private var lastRawLamp: Float? = null

    /** 上一条事件处置落定后的阶段；用于判据⑤「同阶段再入」比对。 */
    private var lastStage: CryptoporticusStage? = null

    /** 当前地下廊快照（不可变，外部只读）。 */
    var state: CryptoporticusState = CryptoporticusState(
        spec = CryptoporticusSpec(bayCount = baseBayCount, lampLevel = lampLevel),
        bays = bays,
        glow = glow,
    )
        private set

    /** 宿主显式阶段：Dark / Lit / Walked / Sealed。 */
    var stage: CryptoporticusStage = CryptoporticusStage.Dark
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: CryptoporticusMark = CryptoporticusMark.PLAIN
        private set

    /** 非法输入携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: Readingcryptoporticus2Stats = Readingcryptoporticus2Stats.Empty
        private set

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: CryptoporticusEvent): CryptoporticusState {
        stats = stats.bump(Readingcryptoporticus2Stats.Kind.EVENT)
        return when (event) {
            is CryptoporticusEvent.Light -> onLight(event.l)
            CryptoporticusEvent.Darken -> onDarken()
            CryptoporticusEvent.Step -> onStep()
            CryptoporticusEvent.Reset -> onReset()
        }
    }

    /** 只读快照：等价于 [state]，供接线侧一次性取走不可变视图。 */
    fun snapshot(): CryptoporticusState = state

    private fun onLight(l: Float): CryptoporticusState {
        if (l.isNaN() || l.isInfinite()) {
            invalidate("灯位亮度非有限值：$l")
            return publish()
        }

        val clamped = l < LAMP_MIN || l > LAMP_MAX
        val idempotent = lastRawLamp != null && lastStage == stage && lastRawLamp == l
        lampLevel = l.coerceIn(LAMP_MIN, LAMP_MAX)
        sealedFlag = false
        glow = lampLevel * GLOW_FACTOR
        litFlag = lampLevel > LAMP_MIN

        when {
            clamped -> {
                lastMark = CryptoporticusMark.CLAMPED
                stats = stats.bump(Readingcryptoporticus2Stats.Kind.CLAMPED)
            }
            idempotent -> {
                lastMark = CryptoporticusMark.IDEMPOTENT
                stats = stats.bump(Readingcryptoporticus2Stats.Kind.IDEMPOTENT)
            }
            else -> lastMark = CryptoporticusMark.LIT
        }
        stats = stats.bump(Readingcryptoporticus2Stats.Kind.SUCCESS)
        refreshStage()
        rememberRaw()
        return publish()
    }

    private fun onDarken(): CryptoporticusState {
        litFlag = false
        glow = 0f
        sealedFlag = false
        lastMark = CryptoporticusMark.PLAIN
        stats = stats.bump(Readingcryptoporticus2Stats.Kind.SUCCESS)
        refreshStage()
        return publish()
    }

    private fun onStep(): CryptoporticusState {
        sealedFlag = false
        val full = bays >= baseBayCount
        if (full) {
            // 判据⑤：满格再 Step 不变，计幂等。
            lastMark = CryptoporticusMark.IDEMPOTENT
            stats = stats.bump(Readingcryptoporticus2Stats.Kind.IDEMPOTENT)
            refreshStage()
            return publish()
        }

        bays = min(baseBayCount, bays + 1)
        walkedFlag = bays >= baseBayCount
        when {
            walkedFlag -> {
                lastMark = CryptoporticusMark.WALKED
                stats = stats.bump(Readingcryptoporticus2Stats.Kind.WALKED)
            }
            else -> lastMark = CryptoporticusMark.PLAIN
        }
        stats = stats.bump(Readingcryptoporticus2Stats.Kind.SUCCESS)
        refreshStage()
        return publish()
    }

    private fun onReset(): CryptoporticusState {
        bays = 0
        lampLevel = baseLamp
        glow = baseLamp * GLOW_FACTOR
        litFlag = false
        walkedFlag = false
        sealedFlag = true
        lastRawLamp = null
        lastStage = null
        reason = null
        stage = CryptoporticusStage.Sealed
        lastMark = CryptoporticusMark.PLAIN
        return publish()
    }

    private fun rememberRaw() {
        lastRawLamp = lampLevel
        lastStage = stage
    }

    private fun refreshStage() {
        stage = when {
            sealedFlag -> CryptoporticusStage.Sealed
            walkedFlag -> CryptoporticusStage.Walked
            litFlag -> CryptoporticusStage.Lit
            else -> CryptoporticusStage.Dark
        }
    }

    private fun invalidate(reasonText: String) {
        reason = reasonText
        lastMark = CryptoporticusMark.INVALID
        stats = stats.bump(Readingcryptoporticus2Stats.Kind.REJECTED)
    }

    private fun publish(): CryptoporticusState {
        state = CryptoporticusState(
            spec = CryptoporticusSpec(bayCount = baseBayCount, lampLevel = lampLevel),
            bays = bays,
            glow = glow,
        )
        return state
    }
}
