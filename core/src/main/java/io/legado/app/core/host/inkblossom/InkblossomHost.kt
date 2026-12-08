package io.legado.app.core.host.inkblossom

import io.legado.app.core.host.inkblossom.BlossomSpec
import io.legado.app.core.host.inkblossom.BlossomState
import io.legado.app.core.host.inkblossom.InkblossomEvent
import io.legado.app.core.host.inkblossom.InkblossomMark
import io.legado.app.core.host.inkblossom.InkblossomStage
import io.legado.app.core.host.inkblossom.InkblossomStats
import kotlin.math.min

/**
 * 墨花状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，花瓣数与墨晕钳制、
 * 绽势折算与漶漫判定收口在本类，接线侧只能发事件不能就地改状态；
 * 适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① petalCount 钳到 [3, 20]，越界计 clamped。
 * - ② inkBleed 钳到 [0, 1]，越界计 clamped。
 * - ③ bloom = min(1, petalCount/20 × 0.5 + (1 − inkBleed) × 0.5)，钳到 [0, 1]。
 * - ④ inkBleed > 0.85 时 smeared=true，计 smeared。
 * - ⑤ 同瓣数同墨晕幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / smeared）/ Empty（未设花瓣）/ Failed。
 */
class InkblossomHost {

    private companion object {
        /** 花瓣数下限（判据①）。 */
        const val PETAL_MIN = 3

        /** 花瓣数上限（判据①）。 */
        const val PETAL_MAX = 20

        /** 墨晕下限（判据②）。 */
        const val BLEED_MIN = 0f

        /** 墨晕上限（判据②）。 */
        const val BLEED_MAX = 1f

        /** 绽势归一化花瓣分母（判据③）。 */
        const val PETAL_DIVISOR = 20f

        /** 绽势上限（判据③）。 */
        const val BLOOM_MAX = 1f

        /** 漶漫墨晕阈值：墨晕高于该值判漶漫（判据④，严格大于）。 */
        const val SMEAR_BLEED = 0.85f
    }

    /** 当前墨花快照（不可变，外部只读）。 */
    var state: BlossomState = BlossomState(
        spec = BlossomSpec(petalCount = 3, inkBleed = 0f),
        bloom = 0f,
        smeared = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkblossomStage = InkblossomStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkblossomMark = InkblossomMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkblossomStats = InkblossomStats.Empty
        private set

    /** 当前花瓣数（已钳制）。 */
    private var petalCount: Int = 3

    /** 当前墨晕（已钳制）。 */
    private var inkBleed: Float = 0f

    /** 是否已设花瓣（判据⑥ Empty 口径）。 */
    private var petalsKnown: Boolean = false

    /** 墨晕是否已上报；漶漫判定需两维齐套（判据④）。 */
    private var bleedSet: Boolean = false

    /** 当前漶漫标志（快照回读）。 */
    private var smeared: Boolean = false

    /** 当前绽势（快照回读）。 */
    private var bloom: Float = 0f

    /** 上一条原始花瓣数；用于判据⑤幂等比对。 */
    private var rawPetal: Int? = null

    /** 上一条原始墨晕；用于判据⑤幂等比对。 */
    private var rawBleed: Float? = null

    /** 降级置位：发生过 clamped / smeared 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkblossomEvent): BlossomState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkblossomEvent.SetPetals -> onSetPetals(event.n)
            is InkblossomEvent.SetBleed -> onSetBleed(event.b)
            InkblossomEvent.Reset -> onReset()
        }
    }

    private fun onSetPetals(n: Int): BlossomState {
        if (stage == InkblossomStage.Failed) {
            return reject()
        }
        petalsKnown = true

        // 判据⑤：连续同瓣数同墨晕幂等，早退不改状态，避免重复累加漶漫 / 钳制计数。
        val idempotent = rawPetal != null && rawPetal == n
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkblossomMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < PETAL_MIN || n > PETAL_MAX
        petalCount = n.coerceIn(PETAL_MIN, PETAL_MAX)
        rawPetal = n

        recomputeBloom()
        // 判据④：次维未上报时不据默认零值判漶漫；齐套后按 false→true 跃迁落账一次。
        val wasSmeared = smeared
        val smearedNow = bleedSet && inkBleed > SMEAR_BLEED
        smeared = smearedNow

        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkblossomMark.CLAMPED
            }
            smearedNow -> {
                degraded = true
                if (!wasSmeared) {
                    stats = stats.copy(smearedCount = stats.smearedCount + 1)
                }
                lastMark = InkblossomMark.SMEARED
            }
            else -> lastMark = InkblossomMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetBleed(b: Float): BlossomState {
        if (stage == InkblossomStage.Failed) {
            return reject()
        }
        // 判据⑥：未设花瓣时墨晕上报被拒，快照保持 Empty。
        if (!petalsKnown) {
            return reject()
        }
        if (b.isNaN() || b.isInfinite()) {
            fail("墨晕非有限值：$b")
            return state
        }

        // 判据⑤：连续同墨晕同瓣数幂等，早退不改状态。
        val idempotent = rawBleed != null && rawBleed == b
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkblossomMark.IDEMPOTENT
            return publish()
        }

        val clamped = b < BLEED_MIN || b > BLEED_MAX
        inkBleed = b.coerceIn(BLEED_MIN, BLEED_MAX)
        rawBleed = b
        bleedSet = true

        recomputeBloom()
        val wasSmeared = smeared
        val smearedNow = inkBleed > SMEAR_BLEED
        smeared = smearedNow

        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkblossomMark.CLAMPED
            }
            smearedNow -> {
                degraded = true
                if (!wasSmeared) {
                    stats = stats.copy(smearedCount = stats.smearedCount + 1)
                }
                lastMark = InkblossomMark.SMEARED
            }
            else -> lastMark = InkblossomMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): BlossomState {
        petalCount = 3
        inkBleed = 0f
        petalsKnown = false
        bleedSet = false
        smeared = false
        bloom = 0f
        rawPetal = null
        rawBleed = null
        degraded = false
        stage = InkblossomStage.Empty
        reason = null
        lastMark = InkblossomMark.PLAIN
        return publish()
    }

    /** 判据③：绽势 = min(1, 瓣数/20 × 0.5 + (1 − 墨晕) × 0.5)，钳到 [0, 1]。 */
    private fun recomputeBloom() {
        val raw = petalCount.toFloat() / PETAL_DIVISOR * 0.5f + (1f - inkBleed) * 0.5f
        bloom = min(BLOOM_MAX, raw.coerceIn(0f, BLOOM_MAX))
    }

    private fun refreshStage() {
        if (stage == InkblossomStage.Failed) {
            return
        }
        stage = when {
            !petalsKnown -> InkblossomStage.Empty
            degraded -> InkblossomStage.Degraded
            else -> InkblossomStage.Ready
        }
    }

    private fun reject(): BlossomState {
        lastMark = InkblossomMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = InkblossomStage.Failed
        lastMark = InkblossomMark.INVALID
    }

    private fun publish(): BlossomState {
        state = BlossomState(
            spec = BlossomSpec(petalCount = petalCount, inkBleed = inkBleed),
            bloom = bloom,
            smeared = smeared,
        )
        return state
    }
}
