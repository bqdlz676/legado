package io.legado.app.core.host.shelvesconcheon

/**
 * 檐下垫圈状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，深度 / 环数钳制
 * 与荷载判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、
 * 不碰平台类型、不启协程、不做 IO）。
 *
 * 迁移要点（对应派单判据）：
 * - ① seatDepth 钳到 [0, 1]，越界计 clamped。
 * - ② ringCount 钳到 [1, 8]，越界计 clamped。
 * - ③ 已落座状态下再 Seat，ringLoad +1；首次落座不增荷载。
 * - ④ ringLoad > ringCount（严格大于）判 Overloaded，计 overloaded。
 * - ⑤ 同 depth / 同 count / 同 stage 再入幂等，ringLoad 不变，计 idempotent。
 * - ⑥ 四态 Idle / Seated / Overloaded / Unseated 穷尽。
 *
 * @param initial 构造入参规格；两维越界在构造时先钳到合法区间，后续事件在此基线上迁移。
 */
class ShelvesconcheonHost(initial: EscutcheonSpec) {

    private companion object {
        /** 落座深度下限（判据①）。 */
        const val DEPTH_MIN = 0f

        /** 落座深度上限（判据①）。 */
        const val DEPTH_MAX = 1f

        /** 环数下限（判据②）。 */
        const val RING_MIN = 1

        /** 环数上限（判据②）。 */
        const val RING_MAX = 8
    }

    /** 构造基线深度（钳制后），Reset 时回到该基线。 */
    private val baseDepth: Float = initial.seatDepth.coerceIn(DEPTH_MIN, DEPTH_MAX)

    /** 构造基线环数（钳制后），Reset 时回到该基线。 */
    private val baseRings: Int = initial.ringCount.coerceIn(RING_MIN, RING_MAX)

    /** 当前落座深度（钳制后）。 */
    private var depth: Float = baseDepth

    /** 当前环数（钳制后）。 */
    private var rings: Int = baseRings

    /** 当前是否落座。 */
    private var seated: Boolean = false

    /** 环上累计荷载（判据③）。 */
    private var ringLoad: Int = 0

    /** 是否曾落座；未落座落 Idle，落座后起身落 Unseated（判据⑥）。 */
    private var depthSet: Boolean = false

    /** 上一条原始深度；用于判据⑤幂等比对。 */
    private var lastRawDepth: Float? = null

    /** 上一条原始环数；用于判据⑤幂等比对。 */
    private var lastRawCount: Int? = null

    /** 上一条事件处置落定后的阶段；用于判据⑤「同 stage 再入」比对。 */
    private var lastStage: EscutcheonStage? = null

    /** 当前垫圈快照（不可变，外部只读）。 */
    var state: EscutcheonState = EscutcheonState(
        spec = EscutcheonSpec(seatDepth = depth, ringCount = rings),
        seated = seated,
        ringLoad = ringLoad,
    )
        private set

    /** 宿主显式阶段：Idle / Seated / Overloaded / Unseated。 */
    var stage: EscutcheonStage = EscutcheonStage.Idle
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: EscutcheonMark = EscutcheonMark.PLAIN
        private set

    /** 非法输入携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelvesconcheonStats = ShelvesconcheonStats.Empty
        private set

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: EscutcheonEvent): EscutcheonState {
        stats = stats.bump(ShelvesconcheonStats.Kind.EVENT)
        return when (event) {
            is EscutcheonEvent.Seat -> onSeat(event.depth)
            EscutcheonEvent.Unseat -> onUnseat()
            is EscutcheonEvent.SetRings -> onSetRings(event.count)
            EscutcheonEvent.Reset -> onReset()
        }
    }

    /** 只读快照：等价于 [state]，供接线侧一次性取走不可变视图。 */
    fun snapshot(): EscutcheonState = state

    private fun onSeat(d: Float): EscutcheonState {
        if (d.isNaN() || d.isInfinite()) {
            invalidate("落座深度非有限值：$d")
            return state
        }

        val clamped = d < DEPTH_MIN || d > DEPTH_MAX
        depth = d.coerceIn(DEPTH_MIN, DEPTH_MAX)
        val idempotent = isIdempotent(rawDepth = d, rawCount = rings)

        // 判据③：仅在已落座且非幂等时荷载 +1；首次落座（seated=false）不增。
        if (seated && !idempotent) {
            ringLoad += 1
        }
        seated = true
        depthSet = true

        when {
            clamped -> {
                lastMark = EscutcheonMark.CLAMPED
                stats = stats.bump(ShelvesconcheonStats.Kind.CLAMPED)
            }
            isOverloaded() -> {
                lastMark = EscutcheonMark.OVERLOADED
                stats = stats.bump(ShelvesconcheonStats.Kind.OVERLOADED)
            }
            idempotent -> {
                lastMark = EscutcheonMark.IDEMPOTENT
                stats = stats.bump(ShelvesconcheonStats.Kind.IDEMPOTENT)
            }
            else -> lastMark = EscutcheonMark.PLAIN
        }
        stats = stats.bump(ShelvesconcheonStats.Kind.SUCCESS)
        refreshStage()
        rememberRaw(rawDepth = d, rawCount = rings)
        return publish()
    }

    private fun onSetRings(n: Int): EscutcheonState {
        val clamped = n < RING_MIN || n > RING_MAX
        rings = n.coerceIn(RING_MIN, RING_MAX)
        val idempotent = isIdempotent(rawDepth = depth, rawCount = n)

        when {
            clamped -> {
                lastMark = EscutcheonMark.CLAMPED
                stats = stats.bump(ShelvesconcheonStats.Kind.CLAMPED)
            }
            isOverloaded() -> {
                lastMark = EscutcheonMark.OVERLOADED
                stats = stats.bump(ShelvesconcheonStats.Kind.OVERLOADED)
            }
            idempotent -> {
                lastMark = EscutcheonMark.IDEMPOTENT
                stats = stats.bump(ShelvesconcheonStats.Kind.IDEMPOTENT)
            }
            else -> lastMark = EscutcheonMark.PLAIN
        }
        stats = stats.bump(ShelvesconcheonStats.Kind.SUCCESS)
        refreshStage()
        rememberRaw(rawDepth = depth, rawCount = n)
        return publish()
    }

    private fun onUnseat(): EscutcheonState {
        seated = false
        lastMark = EscutcheonMark.PLAIN
        stats = stats.bump(ShelvesconcheonStats.Kind.SUCCESS)
        refreshStage()
        return publish()
    }

    private fun onReset(): EscutcheonState {
        depth = baseDepth
        rings = baseRings
        seated = false
        ringLoad = 0
        depthSet = false
        lastRawDepth = null
        lastRawCount = null
        lastStage = null
        reason = null
        stage = EscutcheonStage.Idle
        lastMark = EscutcheonMark.PLAIN
        return publish()
    }

    /** 超载判定：ringLoad 严格大于 ringCount（判据④）。 */
    private fun isOverloaded(): Boolean = ringLoad > rings

    /** 判据⑤幂等：原始 depth / count / 处置落定 stage 三者全等再入。 */
    private fun isIdempotent(rawDepth: Float, rawCount: Int): Boolean =
        lastRawDepth != null && lastRawCount != null && lastStage != null &&
            lastRawDepth == rawDepth && lastRawCount == rawCount && lastStage == stage

    private fun rememberRaw(rawDepth: Float, rawCount: Int) {
        lastRawDepth = rawDepth
        lastRawCount = rawCount
        lastStage = stage
    }

    private fun refreshStage() {
        stage = when {
            isOverloaded() -> EscutcheonStage.Overloaded
            !seated && depthSet -> EscutcheonStage.Unseated
            seated -> EscutcheonStage.Seated
            else -> EscutcheonStage.Idle
        }
    }

    private fun invalidate(reasonText: String) {
        reason = reasonText
        lastMark = EscutcheonMark.INVALID
        stats = stats.bump(ShelvesconcheonStats.Kind.REJECTED)
    }

    private fun publish(): EscutcheonState {
        state = EscutcheonState(
            spec = EscutcheonSpec(seatDepth = depth, ringCount = rings),
            seated = seated,
            ringLoad = ringLoad,
        )
        return state
    }
}
