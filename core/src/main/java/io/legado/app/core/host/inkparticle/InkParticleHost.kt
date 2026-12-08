package io.legado.app.core.host.inkparticle

import io.legado.app.core.host.inkparticle.InkFpsTier
import io.legado.app.core.host.inkparticle.InkMark
import io.legado.app.core.host.inkparticle.InkParticleEvent
import io.legado.app.core.host.inkparticle.InkParticleStats
import io.legado.app.core.host.inkparticle.InkQuality
import io.legado.app.core.host.inkparticle.InkStage
import io.legado.app.core.host.inkparticle.InkState
import io.legado.app.core.host.inkparticle.ParticleBudget
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 墨爆粒子状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - ① 预算按帧率分档：fps ≥55 用 target、30–55 用 70%、<30 用 40%；跨档计档位切换并置降级。
 * - ② [InkParticleEvent.Burst] 超出剩余预算的部分丢弃并累加 dropped；不申请新内存、不超发。
 * - ③ 画质 LOW/MID/HIGH 各乘系数 0.5/0.75/1.0；非法名回落 MID 计 invalid。
 * - ④ 每帧结束 current 归 0；emitted 跨帧累计不清。
 * - ⑤ dropped/(emitted+dropped) > 0.3 时画质自动降一档并计 autoDown。
 * - ⑥ 四态 Ready / Degraded（降档或丢弃）/ Empty（未开始帧）/ Failed（携带 reason）。
 *
 * Host 不取系统时钟、不碰平台类型；非有限浮点输入进 Failed，不产生 NaN 状态。
 */
class InkParticleHost {

    private companion object {
        /** 满帧目标粒子数（判据①，保守省电）。 */
        const val DEFAULT_TARGET = 600

        /** 丢包率自动降档阈值（判据⑤）。 */
        const val DROP_RATIO_THRESHOLD = 0.3f

        /** 高帧档预算系数。 */
        const val TIER_FACTOR_HIGH = 1f

        /** 中帧档预算系数。 */
        const val TIER_FACTOR_MID = 0.7f

        /** 低帧档预算系数。 */
        const val TIER_FACTOR_LOW = 0.4f

        /** 高帧档下界（判据①）：fps ≥ 此值用满预算。 */
        const val FPS_HIGH_GATE = 55f

        /** 中帧档下界（判据①）：fps ≥ 此值用七成预算，否则四成。 */
        const val FPS_MID_GATE = 30f

        /** 低画质系数（判据③）。 */
        const val QUALITY_FACTOR_LOW = 0.5f

        /** 中画质系数（判据③）。 */
        const val QUALITY_FACTOR_MID = 0.75f

        /** 高画质系数（判据③）。 */
        const val QUALITY_FACTOR_HIGH = 1f
    }

    /** 当前粒子快照（不可变，外部只读）。 */
    var state: InkState = InkState(
        budget = ParticleBudget(target = DEFAULT_TARGET, current = 0, quality = InkQuality.HIGH.name),
        emitted = 0,
        dropped = 0,
        fps = 0f,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkStage = InkStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkMark = InkMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkParticleStats = InkParticleStats.Empty
        private set

    /** 当前画质档位。 */
    private var quality: InkQuality = InkQuality.HIGH

    /** 当前帧率档位；未开始帧为 null。 */
    private var tier: InkFpsTier? = null

    /** 本帧已用粒子数（帧界归 0）。 */
    private var current: Int = 0

    /** 跨帧累计已发射粒子。 */
    private var emitted: Int = 0

    /** 跨帧累计被丢弃粒子。 */
    private var dropped: Int = 0

    /** 最近一帧帧率。 */
    private var fps: Float = 0f

    /** 降级置位：发生过档位切换 / 丢弃 / 自动降档即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 是否已接过帧界事件。 */
    private var started: Boolean = false

    /** 当前有效预算容量（帧档系数 × 画质系数后），供观测与测试对账。 */
    val budgetCapacity: Int
        get() = effectiveBudget()

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkParticleEvent): InkState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkParticleEvent.Frame -> onFrame(event.fps)
            is InkParticleEvent.Burst -> onBurst(event.count)
            is InkParticleEvent.SetQuality -> onSetQuality(event.quality)
            is InkParticleEvent.Reset -> onReset()
        }
    }

    private fun onFrame(frameFps: Float): InkState {
        if (stage == InkStage.Failed) {
            return reject()
        }
        if (!frameFps.isFinite()) {
            fail("帧率非有限值：$frameFps")
            return publish()
        }
        val newTier = tierOf(frameFps)
        if (started && newTier != tier) {
            degraded = true
            lastMark = InkMark.TIER_SWITCH
            stats = stats.copy(tierSwitchCount = stats.tierSwitchCount + 1)
        } else if (lastMark != InkMark.AUTO_DOWN) {
            lastMark = InkMark.PLAIN
        }
        tier = newTier
        fps = frameFps
        // 判据④：帧界到，上一帧用量归 0；emitted / dropped 保留累计。
        current = 0
        started = true
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onBurst(count: Int): InkState {
        if (stage == InkStage.Empty || stage == InkStage.Failed) {
            return reject()
        }
        if (count <= 0) {
            return reject()
        }
        val budget = effectiveBudget()
        val remaining = (budget - current).coerceAtLeast(0)
        val accepted = min(count, remaining)
        val overflow = count - accepted
        if (overflow > 0) {
            dropped += overflow
            degraded = true
            lastMark = InkMark.DROPPED
            stats = stats.copy(droppedCount = stats.droppedCount + overflow)
        }
        current += accepted
        emitted += accepted
        maybeAutoDown()
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetQuality(name: String): InkState {
        if (stage == InkStage.Failed) {
            return reject()
        }
        val resolved = resolveQuality(name)
        if (resolved == null) {
            quality = InkQuality.MID
            lastMark = InkMark.INVALID
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
        } else {
            quality = resolved
            lastMark = InkMark.PLAIN
        }
        // 画质系数变化只重算预算，本帧已用量与累计量原样保留。
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): InkState {
        quality = InkQuality.HIGH
        tier = null
        current = 0
        emitted = 0
        dropped = 0
        fps = 0f
        degraded = false
        started = false
        stage = InkStage.Empty
        reason = null
        lastMark = InkMark.PLAIN
        return publish()
    }

    /** 判据⑤：丢包率超阈值则画质降一档；已在 LOW 不再下探。 */
    private fun maybeAutoDown() {
        val total = emitted + dropped
        if (total <= 0) {
            return
        }
        val ratio = dropped.toFloat() / total.toFloat()
        if (ratio <= DROP_RATIO_THRESHOLD) {
            return
        }
        if (quality == InkQuality.LOW) {
            return
        }
        quality = when (quality) {
            InkQuality.HIGH -> InkQuality.MID
            InkQuality.MID -> InkQuality.LOW
            InkQuality.LOW -> InkQuality.LOW
        }
        degraded = true
        lastMark = InkMark.AUTO_DOWN
        stats = stats.copy(autoDownCount = stats.autoDownCount + 1)
    }

    /** 有效预算 = target × 帧率档系数 × 画质系数，整数颗，不低于 0。 */
    private fun effectiveBudget(): Int {
        val fpsFactor = when (tier ?: InkFpsTier.MID_FPS) {
            InkFpsTier.HIGH_FPS -> TIER_FACTOR_HIGH
            InkFpsTier.MID_FPS -> TIER_FACTOR_MID
            InkFpsTier.LOW_FPS -> TIER_FACTOR_LOW
        }
        val qualityFactor = when (quality) {
            InkQuality.LOW -> QUALITY_FACTOR_LOW
            InkQuality.MID -> QUALITY_FACTOR_MID
            InkQuality.HIGH -> QUALITY_FACTOR_HIGH
        }
        val raw = DEFAULT_TARGET.toFloat() * fpsFactor * qualityFactor
        return raw.roundToInt().coerceAtLeast(0)
    }

    private fun tierOf(frameFps: Float): InkFpsTier = when {
        frameFps >= FPS_HIGH_GATE -> InkFpsTier.HIGH_FPS
        frameFps >= FPS_MID_GATE -> InkFpsTier.MID_FPS
        else -> InkFpsTier.LOW_FPS
    }

    private fun resolveQuality(name: String): InkQuality? =
        InkQuality.entries.firstOrNull { it.name.equals(name, ignoreCase = true) }

    private fun refreshStage() {
        if (stage == InkStage.Failed) {
            return
        }
        stage = when {
            !started -> InkStage.Empty
            degraded -> InkStage.Degraded
            else -> InkStage.Ready
        }
    }

    private fun reject(): InkState {
        lastMark = InkMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = InkStage.Failed
        lastMark = InkMark.INVALID
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
    }

    private fun publish(): InkState {
        state = InkState(
            budget = ParticleBudget(target = DEFAULT_TARGET, current = current, quality = quality.name),
            emitted = emitted,
            dropped = dropped,
            fps = fps,
        )
        return state
    }
}
