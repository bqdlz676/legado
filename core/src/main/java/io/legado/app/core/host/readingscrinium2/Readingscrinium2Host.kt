package io.legado.app.core.host.readingscrinium2

/**
 * 书匣室状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，匣容 / 封缄度钳制、
 * 在册匣数封顶落地与满匣封缄判定收口在本类，接线侧只能发事件不能就地改状态；
 * 适用条件：不依赖系统时钟、不碰平台类型、不做 IO / 日志 / 随机）。
 *
 * 迁移要点（对应派单判据）：
 * - ① capsuleCount 钳到 [1, 80]，构造入口一次定档。
 * - ② sealLevel 钳到 [0, 1]，越界计 clamped。
 * - ③ capsules 封顶 capsuleCount、Reset 落地 0。
 * - ④ capsules >= capsuleCount → Sealed（判据④）。
 * - ⑤ 连续同参幂等，计 idempotent。
 * - ⑥ Empty / Stored / Sealed / Opened 四态穷尽。
 */
class Readingscrinium2Host(initial: ScriniumSpec) {

    private companion object {
        /** 匣容下限（判据①）。 */
        const val CAP_MIN = 1

        /** 匣容上限（判据①）。 */
        const val CAP_MAX = 80

        /** 封缄度下限（判据②）。 */
        const val SEAL_MIN = 0f

        /** 封缄度上限（判据②）。 */
        const val SEAL_MAX = 1f
    }

    /** 构造初始规格，Reset 回此口径。 */
    private val seed: ScriniumSpec = clampSpec(initial)

    /** 当前在册匣数（封顶匣容，Reset 落地 0）。 */
    private var capsules: Int = 0

    /** 当前封缄度（快照回读）。 */
    private var seal: Float = seed.sealLevel

    /** 上一条原始封缄度；判据⑤幂等比对。 */
    private var rawSeal: Float? = null

    /** 宿主显式状态：Empty / Stored / Sealed / Opened。 */
    var stage: ScriniumStage = ScriniumStage.Empty
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ScriniumMark = ScriniumMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: Readingscrinium2Stats = Readingscrinium2Stats.Empty
        private set

    /** 当前书匣室快照（不可变，外部只读）。 */
    val state: ScriniumState
        get() = snapshot()

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Readingscrinium2Event): ScriniumState {
        stats = stats.bump("eventTotal")
        return when (event) {
            Readingscrinium2Event.Store -> onStore()
            Readingscrinium2Event.Unseal -> onUnseal()
            is Readingscrinium2Event.SetSeal -> onSetSeal(event.s)
            Readingscrinium2Event.Reset -> onReset()
        }
    }

    /** 当前快照显式出口：与 [dispatch] 回读同一不可变实例口径。 */
    fun snapshot(): ScriniumState = ScriniumState(
        spec = ScriniumSpec(capsuleCount = seed.capsuleCount, sealLevel = seal),
        capsules = capsules,
        seal = seal,
    )

    private fun onStore(): ScriniumState {
        // 判据③：在册匣数 +1，封顶匣容；判据④：达到匣容即封缄。
        capsules = minOf(seed.capsuleCount, capsules + 1)
        if (capsules >= seed.capsuleCount) {
            stage = ScriniumStage.Sealed
            lastMark = ScriniumMark.SEALED
            stats = stats.bump("sealedCount")
        } else {
            stage = ScriniumStage.Stored
            lastMark = ScriniumMark.PLAIN
        }
        stats = stats.bump("successCount")
        return snapshot()
    }

    private fun onUnseal(): ScriniumState {
        // 仅 Sealed 态可启入 Opened；其余态拒入，不计成功数。
        if (stage != ScriniumStage.Sealed) {
            lastMark = ScriniumMark.REJECTED
            stats = stats.bump("rejectedCount")
            return snapshot()
        }
        stage = ScriniumStage.Opened
        lastMark = ScriniumMark.PLAIN
        stats = stats.bump("successCount")
        return snapshot()
    }

    private fun onSetSeal(s: Float): ScriniumState {
        if (!s.isFinite()) {
            return invalid()
        }
        // 判据⑤：连续同封缄度幂等，早退不改状态。
        val idempotent = rawSeal != null && rawSeal == s
        if (idempotent) {
            stats = stats.bump("idempotentCount")
            lastMark = ScriniumMark.IDEMPOTENT
            return snapshot()
        }
        val clamped = s < SEAL_MIN || s > SEAL_MAX
        seal = s.coerceIn(SEAL_MIN, SEAL_MAX)
        rawSeal = s
        if (clamped) {
            stats = stats.bump("clampedCount")
            lastMark = ScriniumMark.CLAMPED
        } else {
            lastMark = ScriniumMark.PLAIN
        }
        stats = stats.bump("successCount")
        return snapshot()
    }

    private fun onReset(): ScriniumState {
        capsules = 0
        seal = seed.sealLevel
        rawSeal = null
        // 判据⑥：四态为 Empty/Stored/Sealed/Opened，复位回到初态 Empty，不另立 Reset 变体。
        stage = ScriniumStage.Empty
        lastMark = ScriniumMark.PLAIN
        return snapshot()
    }

    private fun invalid(): ScriniumState {
        // 非有限输入进 INVALID 收口，不改快照、不计 rejectedCount；拒数只记空态 / 非法下被挡回的动作。
        lastMark = ScriniumMark.INVALID
        stats = stats.bump("invalidCount")
        return snapshot()
    }

    private fun clampSpec(spec: ScriniumSpec): ScriniumSpec = ScriniumSpec(
        capsuleCount = spec.capsuleCount.coerceIn(CAP_MIN, CAP_MAX),
        sealLevel = spec.sealLevel.coerceIn(SEAL_MIN, SEAL_MAX),
    )
}
