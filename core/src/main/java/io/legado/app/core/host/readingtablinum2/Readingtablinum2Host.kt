package io.legado.app.core.host.readingtablinum2

/**
 * 书斋状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，架格档数 / 采光档钳制、
 * 册数上下限收口与满架判定收口在本类，接线侧只能发事件不能就地改状态；
 * 适用条件：不依赖系统时钟、不碰平台类型、不做 IO / 日志 / 随机）。
 *
 * 迁移要点（对应派单判据）：
 * - ① shelfSlots 钳到 [1, 120]，越界在构造入口钳回。
 * - ② lightLevel 钳到 [0, 1]，越界计 clamped。
 * - ③ volumes ∈ [0, shelfSlots]；Place +n 封顶，Remove -n 落地 0。
 * - ④ volumes >= shelfSlots 入 Full（判据④）。
 * - ⑤ 连续同采光档幂等，计 idempotent。
 * - ⑥ Bare / Filling / Full / Shut 四态穷尽。
 *
 * 边界收口（规格未覆盖处的自兜口径）：
 * - 册数 n ≤ 0 的 Place / Remove 不是有效动作，挡回计 rejected，册数不变。
 * - 采光档非有限浮点（NaN / ±Inf）进 INVALID，不参与钳制与幂等比对。
 * - 满架不做粘性锁：下架使册数跌破档数即回落 Filling，册数落地 0 回落 Bare。
 *
 * 二阶影响：册数上下限由钳制后的架格档数决定，构造期越界档数先钳回再参与封顶，
 * 不会出现「档数 0 导致册数恒负」的退化；Reset 只回滚规格与册数，累计统计不清零。
 */
class Readingtablinum2Host(initial: TablinumSpec) {

    private companion object {
        /** 架格档数下限（判据①）。 */
        const val SLOT_MIN = 1

        /** 架格档数上限（判据①）。 */
        const val SLOT_MAX = 120

        /** 采光档下限（判据②）。 */
        const val LIGHT_MIN = 0f

        /** 采光档上限（判据②）。 */
        const val LIGHT_MAX = 1f
    }

    /** 构造初始规格，Reset 回此口径。 */
    private val seed: TablinumSpec = clampSpec(initial)

    /** 当前架格档数（已钳制）。 */
    private var shelfSlots: Int = seed.shelfSlots

    /** 当前采光档（已钳制）。 */
    private var lightLevel: Float = seed.lightLevel

    /** 当前上架册数（判据③回读）。 */
    private var volumes: Int = 0

    /** 当前温煦度：随采光档快照回读。 */
    private var warmth: Float = seed.lightLevel

    /** 上一条原始采光档；判据⑤幂等比对。 */
    private var rawLight: Float? = null

    /** 宿主显式状态：Bare / Filling / Full / Shut。 */
    var stage: TablinumStage = TablinumStage.Bare
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: TablinumMark = TablinumMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: Readingtablinum2Stats = Readingtablinum2Stats.Empty
        private set

    /** 当前书斋快照（不可变，外部只读）。 */
    val state: TablinumState
        get() = snapshot()

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: TablinumEvent): TablinumState {
        stats = stats.bump("eventTotal")
        return when (event) {
            is TablinumEvent.Place -> onPlace(event.n)
            is TablinumEvent.Remove -> onRemove(event.n)
            is TablinumEvent.SetLight -> onSetLight(event.l)
            TablinumEvent.Reset -> onReset()
        }
    }

    /** 当前快照显式出口：与 [dispatch] 回读同一不可变实例口径。 */
    fun snapshot(): TablinumState = TablinumState(
        spec = TablinumSpec(shelfSlots = shelfSlots, lightLevel = lightLevel),
        volumes = volumes,
        warmth = warmth,
    )

    /** 上架分发：先拦非正册数，再按封顶口径增量，最后回读册数状态。 */
    private fun onPlace(n: Int): TablinumState {
        // 判据③：册数 n ≤ 0 不是有效上架动作，挡回不计成功。
        if (n <= 0) {
            lastMark = TablinumMark.REJECTED
            stats = stats.bump("rejectedCount")
            return snapshot()
        }
        // 判据③：+n 封顶到架格档数，触顶记 clamped。
        val capped = volumes + n > shelfSlots
        volumes = minOf(shelfSlots, volumes + n)
        if (capped) {
            stats = stats.bump("clampedCount")
            lastMark = TablinumMark.CLAMPED
        } else {
            lastMark = TablinumMark.PLAIN
        }
        stats = stats.bump("successCount")
        refreshStageAfterVolumes()
        // 未触顶跨入满架记 FULL；触顶封顶仍以 CLAMPED 优先。
        if (!capped && stage == TablinumStage.Full) {
            lastMark = TablinumMark.FULL
        }
        return snapshot()
    }

    /** 下架分发：先拦非正册数，再按落地 0 口径减量，最后回读册数状态。 */
    private fun onRemove(n: Int): TablinumState {
        // 判据③：册数 n ≤ 0 不是有效下架动作，挡回不计成功。
        if (n <= 0) {
            lastMark = TablinumMark.REJECTED
            stats = stats.bump("rejectedCount")
            return snapshot()
        }
        // 判据③：-n 落地 0，不会出现负册数。
        volumes = maxOf(0, volumes - n)
        lastMark = TablinumMark.PLAIN
        stats = stats.bump("successCount")
        refreshStageAfterVolumes()
        return snapshot()
    }

    /** 采光档分发：非有限进 INVALID；同参幂等；越界钳回 [0, 1]，不动册数状态。 */
    private fun onSetLight(l: Float): TablinumState {
        if (!l.isFinite()) {
            return invalid()
        }
        // 判据⑤：连续同采光档幂等，早退不改状态。
        val idempotent = rawLight != null && rawLight == l
        if (idempotent) {
            stats = stats.bump("idempotentCount")
            lastMark = TablinumMark.IDEMPOTENT
            return snapshot()
        }
        val clamped = l < LIGHT_MIN || l > LIGHT_MAX
        lightLevel = l.coerceIn(LIGHT_MIN, LIGHT_MAX)
        rawLight = l
        warmth = lightLevel
        if (clamped) {
            stats = stats.bump("clampedCount")
            lastMark = TablinumMark.CLAMPED
        } else {
            lastMark = TablinumMark.PLAIN
        }
        stats = stats.bump("successCount")
        return snapshot()
    }

    /** 复位分发：规格与册数回种子口径，幂等比对缓存清空；累计统计保留不清零。 */
    private fun onReset(): TablinumState {
        shelfSlots = seed.shelfSlots
        lightLevel = seed.lightLevel
        volumes = 0
        warmth = seed.lightLevel
        rawLight = null
        stage = TablinumStage.Shut
        lastMark = TablinumMark.PLAIN
        return snapshot()
    }

    /** 册数变动后回读状态：满架粘性由册数本身决定，下架即回落。 */
    private fun refreshStageAfterVolumes() {
        val wasFull = stage == TablinumStage.Full
        stage = when {
            isFull() -> TablinumStage.Full
            hasVolume() -> TablinumStage.Filling
            else -> TablinumStage.Bare
        }
        // 判据④：仅从非满架跨入满架记一次 fullCount，重复 Place 不重复计。
        if (stage == TablinumStage.Full && !wasFull) {
            stats = stats.bump("fullCount")
        }
    }

    /** 判据④谓词：册数达到架格档数即为满架。 */
    private fun isFull(): Boolean = volumes >= shelfSlots

    /** 非空谓词：册数大于 0 即进入 Filling。 */
    private fun hasVolume(): Boolean = volumes > 0

    /** 非法收口：非有限浮点进 INVALID，册数与规格均不被污染。 */
    private fun invalid(): TablinumState {
        // 非有限输入进 INVALID 收口，不计 rejectedCount；拒数只记册数非正的上架 / 下架。
        lastMark = TablinumMark.INVALID
        stats = stats.bump("invalidCount")
        return snapshot()
    }

    /** 构造期规格钳制：档数回 [1,120]、采光档回 [0,1]，后续封顶以此为准。 */
    private fun clampSpec(spec: TablinumSpec): TablinumSpec = TablinumSpec(
        shelfSlots = spec.shelfSlots.coerceIn(SLOT_MIN, SLOT_MAX),
        lightLevel = spec.lightLevel.coerceIn(LIGHT_MIN, LIGHT_MAX),
    )
}
