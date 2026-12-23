package io.legado.app.core.host.readingvestry

import io.legado.app.core.host.readingvestry.ReadingvestryEvent
import io.legado.app.core.host.readingvestry.ReadingvestryMark
import io.legado.app.core.host.readingvestry.ReadingvestryStage
import io.legado.app.core.host.readingvestry.ReadingvestryStats
import io.legado.app.core.host.readingvestry.VestrySpec
import io.legado.app.core.host.readingvestry.VestryState
import kotlin.math.min

/**
 * 阅读圣器室状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，册函 / 密存钳制、
 * 珍藏度折算与霉变判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① codexCount 钳到 [1, 120]，越界计 clamped。
 * - ② sealGrade 钳到 [0, 5]，越界计 clamped。
 * - ③ preciousness = min(1, 册数/120×0.4 + 等级/5×0.6)，钳到 [0, 1]。
 * - ④ 等级 ≤ 1 且册数 > 80 时 mouldy=true，计 mouldy。
 * - ⑤ 同册同级幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / mouldy）/ Empty（册函与密存尚未双设）/ Failed。
 */
class ReadingvestryHost {

    private companion object {
        /** 册数下限（判据①）。 */
        const val CODEX_MIN = 1

        /** 册数上限（判据①）。 */
        const val CODEX_MAX = 120

        /** 册数折算基准：120 册时册项为 1（判据③）。 */
        const val CODEX_BASE = 120

        /** 等级下限（判据②）。 */
        const val SEAL_MIN = 0

        /** 等级上限（判据②）。 */
        const val SEAL_MAX = 5

        /** 等级折算基准：5 级时级项为 1（判据③）。 */
        const val SEAL_BASE = 5

        /** 册项权重（判据③）。 */
        const val CODEX_WEIGHT = 0.4f

        /** 级项权重（判据③）。 */
        const val SEAL_WEIGHT = 0.6f

        /** 珍藏度下限（判据③）。 */
        const val PRECIOUS_MIN = 0f

        /** 珍藏度上限（判据③）。 */
        const val PRECIOUS_MAX = 1f

        /** 霉变等级闸门：等级小于等于 1 才计入（判据④，含等号）。 */
        const val MOULDY_SEAL_GATE = 1

        /** 霉变册数闸门：册数严格大于 80 才计入（判据④）。 */
        const val MOULDY_CODEX_GATE = 80
    }

    /** 当前圣器室快照（不可变，外部只读）。 */
    var state: VestryState = VestryState(
        spec = VestrySpec(codexCount = CODEX_MIN, sealGrade = SEAL_MIN),
        preciousness = 0f,
        mouldy = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingvestryStage = ReadingvestryStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingvestryMark = ReadingvestryMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingvestryStats = ReadingvestryStats.Empty
        private set

    /** 当前册数（已钳制）。 */
    private var codex: Int = CODEX_MIN

    /** 当前密存等级（已钳制）。 */
    private var seal: Int = SEAL_MIN

    /** 是否已设册函（判据⑥：等级事件的乱序门槛）。 */
    private var codexKnown: Boolean = false

    /** 是否已设等级；未设前不触发霉变标记，避免空数据误报。 */
    private var sealKnown: Boolean = false

    /** 当前霉变标记（快照回读）。 */
    private var mouldy: Boolean = false

    /** 当前珍藏度（快照回读）。 */
    private var preciousness: Float = 0f

    /** 上一条原始册数；用于判据⑤幂等比对。 */
    private var rawCodex: Int? = null

    /** 上一条原始等级；用于判据⑤幂等比对。 */
    private var rawSeal: Int? = null

    /** 降级置位：发生过 clamped / mouldy 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingvestryEvent): VestryState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingvestryEvent.SetCodex -> onSetCodex(event.n)
            is ReadingvestryEvent.SetSeal -> onSetSeal(event.g)
            ReadingvestryEvent.Reset -> onReset()
        }
    }

    private fun onSetCodex(n: Int): VestryState {
        if (stage == ReadingvestryStage.Failed) {
            return reject()
        }
        codexKnown = true

        // 判据⑤：连续同册同级幂等，早退不改状态，避免重复累加霉变 / 钳制计数。
        val idempotent = rawCodex != null && rawCodex == n && rawSeal != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingvestryMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < CODEX_MIN || n > CODEX_MAX
        codex = n.coerceIn(CODEX_MIN, CODEX_MAX)
        rawCodex = n

        recomputePreciousness()
        // 霉变由等级闸门共同判定：册数事件只回读快照标记，不重复累计霉变计数，避免同态双计。
        mouldy = sealKnown && seal <= MOULDY_SEAL_GATE && codex > MOULDY_CODEX_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = ReadingvestryMark.CLAMPED
        } else {
            lastMark = ReadingvestryMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetSeal(g: Int): VestryState {
        if (stage == ReadingvestryStage.Failed) {
            return reject()
        }
        // 判据⑥：未设册函时等级上报被拒，快照保持 Empty。
        if (!codexKnown) {
            return reject()
        }
        sealKnown = true

        // 判据⑤：连续同级同册幂等，早退不改状态。
        val idempotent = rawCodex != null && rawSeal != null && rawSeal == g
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingvestryMark.IDEMPOTENT
            return publish()
        }

        val clamped = g < SEAL_MIN || g > SEAL_MAX
        seal = g.coerceIn(SEAL_MIN, SEAL_MAX)
        rawSeal = g

        recomputePreciousness()
        mouldy = seal <= MOULDY_SEAL_GATE && codex > MOULDY_CODEX_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingvestryMark.CLAMPED
            }
            mouldy -> {
                degraded = true
                stats = stats.copy(mouldyCount = stats.mouldyCount + 1)
                lastMark = ReadingvestryMark.MOULDY
            }
            else -> lastMark = ReadingvestryMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：珍藏度 = min(1, 册数/120×0.4 + 等级/5×0.6)，再钳到 [0, 1]。 */
    private fun recomputePreciousness() {
        val codexPart = codex.toFloat() / CODEX_BASE * CODEX_WEIGHT
        val sealPart = seal.toFloat() / SEAL_BASE * SEAL_WEIGHT
        val rawPrecious = codexPart + sealPart
        preciousness = min(PRECIOUS_MAX, rawPrecious.coerceIn(PRECIOUS_MIN, PRECIOUS_MAX))
    }

    private fun onReset(): VestryState {
        codex = CODEX_MIN
        seal = SEAL_MIN
        codexKnown = false
        sealKnown = false
        mouldy = false
        preciousness = 0f
        rawCodex = null
        rawSeal = null
        degraded = false
        stage = ReadingvestryStage.Empty
        reason = null
        lastMark = ReadingvestryMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ReadingvestryStage.Failed) {
            return
        }
        // 判据⑥：册函与密存双设之前落 Empty；双设后出现 clamped/mouldy 即落 Degraded，
        // 空态判定不得抢占降级判定。
        stage = when {
            !sealKnown -> ReadingvestryStage.Empty
            degraded -> ReadingvestryStage.Degraded
            else -> ReadingvestryStage.Ready
        }
    }

    private fun reject(): VestryState {
        lastMark = ReadingvestryMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun publish(): VestryState {
        state = VestryState(
            spec = VestrySpec(codexCount = codex, sealGrade = seal),
            preciousness = preciousness,
            mouldy = mouldy,
        )
        return state
    }
}
