package io.legado.app.core.host.readingbibliotheca2

/**
 * 藏书阁状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，架位 / 目录深度钳制、
 * 充盈度折算与满架判定收口在本类，接线侧只能发事件不能就地改状态；
 * 适用条件：不依赖系统时钟、不碰平台类型、不做 IO / 日志 / 随机）。
 *
 * 迁移要点（对应派单判据）：
 * - ① shelfCap 钳到 [1, 500]，越界在构造入口钳回。
 * - ② catalogDepth 钳到 [0, 1]，越界计 clamped。
 * - ③ shelved 恒落 [0, shelfCap]：Shelve 封顶、Withdraw 落地 0。
 * - ④ shelved >= shelfCap 入 Full（判据④）。
 * - ⑤ 满架再 Shelve 不变、空架再 Withdraw 不变、同目录深度重复幂等（判据⑤）。
 * - ⑥ Empty / Shelving / Full / Sealed 四态穷尽。
 */
class Readingbibliotheca2Host(initial: BibliothecaSpec) {

    private companion object {
        /** 架位容量下限（判据①）。 */
        const val CAP_MIN = 1

        /** 架位容量上限（判据①）。 */
        const val CAP_MAX = 500

        /** 目录深度下限（判据②）。 */
        const val DEPTH_MIN = 0f

        /** 目录深度上限（判据②）。 */
        const val DEPTH_MAX = 1f

        /** 架上充盈度项权重（可达览度折算）。 */
        const val WEIGHT_SHELVED = 0.7f

        /** 目录深度项权重（可达览度折算）。 */
        const val WEIGHT_DEPTH = 0.3f

        /** 可达览度上限。 */
        const val REACH_MAX = 1f
    }

    /** 构造初始规格，Reset 回此口径。 */
    private val seed: BibliothecaSpec = clampSpec(initial)

    /** 当前架位容量（构造钳制后恒定）。 */
    private val cap: Int = seed.shelfCap

    /** 当前目录深度（已钳制）。 */
    private var depth: Float = seed.catalogDepth

    /** 当前在架册数（判据③回读）。 */
    private var shelved: Int = 0

    /** 当前可达览度（快照回读）。 */
    private var reach: Float = computeReach()

    /** 上一条原始目录深度；判据⑤幂等比对。 */
    private var rawDepth: Float? = null

    /** 宿主显式状态：Empty / Shelving / Full / Sealed。 */
    var stage: BibliothecaStage = BibliothecaStage.Empty
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: BibliothecaMark = BibliothecaMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: Readingbibliotheca2Stats = Readingbibliotheca2Stats.Empty
        private set

    /** 当前藏书阁快照（不可变，外部只读）。 */
    val state: BibliothecaState
        get() = snapshot()

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Readingbibliotheca2Event): BibliothecaState {
        stats = stats.bump("eventTotal")
        return when (event) {
            is Readingbibliotheca2Event.Shelve -> onShelve(event.n)
            is Readingbibliotheca2Event.Withdraw -> onWithdraw(event.n)
            is Readingbibliotheca2Event.Catalog -> onCatalog(event.d)
            Readingbibliotheca2Event.Reset -> onReset()
        }
    }

    /** 当前快照显式出口：与 [dispatch] 回读同一不可变实例口径。 */
    fun snapshot(): BibliothecaState = BibliothecaState(
        spec = BibliothecaSpec(shelfCap = cap, catalogDepth = depth),
        shelved = shelved,
        reach = reach,
    )

    private fun onShelve(n: Int): BibliothecaState {
        // 判据③：上架册数负值按 0 处理，结果封顶 cap。
        val add = n.coerceAtLeast(0)
        val next = (shelved + add).coerceAtMost(cap)
        // 判据⑤：满架再上架，在架册数不变，记幂等。
        if (next == shelved) {
            stats = stats.bump("idempotentCount")
            lastMark = BibliothecaMark.IDEMPOTENT
            return snapshot()
        }
        shelved = next
        recomputeReach()
        if (shelved >= cap) {
            stage = BibliothecaStage.Full
            lastMark = BibliothecaMark.FULL
            stats = stats.bump("fullCount")
        } else {
            stage = BibliothecaStage.Shelving
            lastMark = BibliothecaMark.PLAIN
        }
        stats = stats.bump("successCount")
        return snapshot()
    }

    private fun onWithdraw(n: Int): BibliothecaState {
        // 判据③：下架册数负值按 0 处理，结果落地 0。
        val sub = n.coerceAtLeast(0)
        val next = (shelved - sub).coerceAtLeast(0)
        // 判据⑤：空架再下架，在架册数不变，记幂等。
        if (next == shelved) {
            stats = stats.bump("idempotentCount")
            lastMark = BibliothecaMark.IDEMPOTENT
            return snapshot()
        }
        shelved = next
        recomputeReach()
        refreshStageAfterMove()
        stats = stats.bump("successCount")
        return snapshot()
    }

    private fun onCatalog(d: Float): BibliothecaState {
        if (!d.isFinite()) {
            return invalid()
        }
        // 判据⑤：连续同目录深度幂等，早退不改状态。
        val idempotent = rawDepth != null && rawDepth == d
        if (idempotent) {
            stats = stats.bump("idempotentCount")
            lastMark = BibliothecaMark.IDEMPOTENT
            return snapshot()
        }
        val clamped = d < DEPTH_MIN || d > DEPTH_MAX
        depth = d.coerceIn(DEPTH_MIN, DEPTH_MAX)
        rawDepth = d
        recomputeReach()
        if (clamped) {
            stats = stats.bump("clampedCount")
            lastMark = BibliothecaMark.CLAMPED
        } else {
            lastMark = BibliothecaMark.PLAIN
        }
        stats = stats.bump("successCount")
        refreshStageAfterParam()
        return snapshot()
    }

    private fun onReset(): BibliothecaState {
        depth = seed.catalogDepth
        shelved = 0
        reach = computeReach()
        rawDepth = null
        stage = BibliothecaStage.Sealed
        lastMark = BibliothecaMark.PLAIN
        return snapshot()
    }

    /** 判据③配套：可达览度 = min(1, 充盈度/容量×0.7 + 目录深度×0.3)。 */
    private fun recomputeReach() {
        reach = computeReach()
    }

    /** 撤架后回读状态：满架粘性解除，按册数回落 Shelving / Empty。 */
    private fun refreshStageAfterMove() {
        stage = when {
            shelved >= cap -> BibliothecaStage.Full
            shelved > 0 -> BibliothecaStage.Shelving
            else -> BibliothecaStage.Empty
        }
    }

    /** 编目后回读状态：Full 为粘性态，其余按册数回读。 */
    private fun refreshStageAfterParam() {
        if (stage == BibliothecaStage.Full) {
            return
        }
        stage = when {
            shelved > 0 -> BibliothecaStage.Shelving
            else -> BibliothecaStage.Empty
        }
    }

    private fun invalid(): BibliothecaState {
        // 非有限输入进 INVALID 收口，不计 rejectedCount；拒数只记空态 / 非法下被挡回的动作。
        lastMark = BibliothecaMark.INVALID
        stats = stats.bump("invalidCount")
        return snapshot()
    }

    private fun clampSpec(spec: BibliothecaSpec): BibliothecaSpec = BibliothecaSpec(
        shelfCap = spec.shelfCap.coerceIn(CAP_MIN, CAP_MAX),
        catalogDepth = spec.catalogDepth.coerceIn(DEPTH_MIN, DEPTH_MAX),
    )

    private fun computeReach(): Float = minOf(
        REACH_MAX,
        shelved.toFloat() / cap * WEIGHT_SHELVED + depth * WEIGHT_DEPTH,
    )
}
