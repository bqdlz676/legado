package io.legado.app.core.host.inksplash

import io.legado.app.core.host.inksplash.InksplashEvent
import io.legado.app.core.host.inksplash.InksplashMark
import io.legado.app.core.host.inksplash.InksplashStage
import io.legado.app.core.host.inksplash.InksplashState
import io.legado.app.core.host.inksplash.InksplashStats
import io.legado.app.core.host.inksplash.Splotch
import kotlin.math.floor

/**
 * 墨溅状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，溅射半径 / 扩散角 /
 * 墨点分布规则收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① power / roughness 各钳到 [0, 1]，越界字段各计 clamped。
 * - ② 溅点数 = 3 + floor(power × 6)，恒在 [3, 9]。
 * - ③ 每个墨点半径 = 0.3 + power × roughness × 1.2，钳到 [0.3, 1.5]。
 * - ④ spreadDeg = 30 + power × 90，钳到 [30, 120]；墨点角从 0 均匀分布到 spreadDeg。
 * - ⑤ 连续相同 power + roughness 幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（有 clamped）/ Empty（未落笔）/ Failed。
 */
class InksplashHost {

    private companion object {
        /** 力度 / 粗糙度下限（判据①）。 */
        const val RANGE_MIN = 0f

        /** 力度 / 粗糙度上限（判据①）。 */
        const val RANGE_MAX = 1f

        /** 溅点数基数（判据②）。 */
        const val BASE_SPLOTCHES = 3

        /** 力度每满 1 额外出的墨点数（判据②）。 */
        const val EXTRA_PER_POWER = 6

        /** 溅点数硬顶（判据②）。 */
        const val MAX_SPLOTCHES = 9

        /** 扩散角基数（度，判据④）。 */
        const val SPREAD_BASE = 30f

        /** 力度每满 1 增加的扩散角（度，判据④）。 */
        const val SPREAD_PER_POWER = 90f

        /** 扩散角下限（度，判据④）。 */
        const val SPREAD_MIN = 30f

        /** 扩散角上限（度，判据④）。 */
        const val SPREAD_MAX = 120f

        /** 半径基数（毫米，判据③）。 */
        const val RADIUS_BASE = 0.3f

        /** 半径随力度 × 粗糙度增长的系数（判据③）。 */
        const val RADIUS_FACTOR = 1.2f

        /** 半径下限（毫米，判据③）。 */
        const val RADIUS_MIN = 0.3f

        /** 半径上限（毫米，判据③）。 */
        const val RADIUS_MAX = 1.5f
    }

    /** 当前墨溅快照（不可变，外部只读）。 */
    var state: InksplashState = InksplashState(
        splotches = emptyList(),
        spreadDeg = 0f,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InksplashStage = InksplashStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InksplashMark = InksplashMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InksplashStats = InksplashStats.Empty
        private set

    /** 当前溅射墨点清单。 */
    private var splotches: List<Splotch> = emptyList()

    /** 当前扩散角（度）。 */
    private var spreadDeg: Float = 0f

    /** 上一条原始力度；用于判据⑤幂等比对。 */
    private var lastRawPower: Float? = null

    /** 上一条原始粗糙度；用于判据⑤幂等比对。 */
    private var lastRawRoughness: Float? = null

    /** 降级置位：发生过 clamped 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InksplashEvent): InksplashState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InksplashEvent.Splash -> onSplash(event.power, event.roughness)
            InksplashEvent.Reset -> onReset()
        }
    }

    private fun onSplash(rawPower: Float, rawRoughness: Float): InksplashState {
        if (stage == InksplashStage.Failed) {
            return reject()
        }
        if (rawPower.isNaN() || rawPower.isInfinite()
            || rawRoughness.isNaN() || rawRoughness.isInfinite()
        ) {
            fail("溅射参数含非有限浮点：power=$rawPower roughness=$rawRoughness")
            return state
        }
        // 判据⑤：连续相同 power + roughness 幂等，不改状态。
        if (lastRawPower != null && lastRawRoughness != null
            && lastRawPower == rawPower && lastRawRoughness == rawRoughness
        ) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InksplashMark.IDEMPOTENT
            return publish()
        }

        // 判据①：力度与粗糙度分别钳制，越界字段逐字段计数。
        var clampedFields = 0
        val power = rawPower.coerceIn(RANGE_MIN, RANGE_MAX)
        if (power != rawPower) {
            clampedFields += 1
        }
        val roughness = rawRoughness.coerceIn(RANGE_MIN, RANGE_MAX)
        if (roughness != rawRoughness) {
            clampedFields += 1
        }

        // 判据④：扩散角 = 30 + power × 90，钳到 [30, 120]。
        spreadDeg = (SPREAD_BASE + power * SPREAD_PER_POWER).coerceIn(SPREAD_MIN, SPREAD_MAX)
        // 判据②：溅点数 = 3 + floor(power × 6)，防御性钳到 [3, 9]。
        val count = (BASE_SPLOTCHES + floor(power * EXTRA_PER_POWER).toInt())
            .coerceIn(BASE_SPLOTCHES, MAX_SPLOTCHES)
        // 判据③：半径 = 0.3 + power × roughness × 1.2，钳到 [0.3, 1.5]。
        val radius = (RADIUS_BASE + power * roughness * RADIUS_FACTOR)
            .coerceIn(RADIUS_MIN, RADIUS_MAX)
        splotches = buildList {
            for (i in 0 until count) {
                val angle = spreadDeg * i / (count - 1)
                add(Splotch(radiusMm = radius, angleDeg = angle))
            }
        }

        lastRawPower = rawPower
        lastRawRoughness = rawRoughness
        if (clampedFields > 0) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + clampedFields)
        }
        lastMark = if (clampedFields > 0) InksplashMark.CLAMPED else InksplashMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): InksplashState {
        splotches = emptyList()
        spreadDeg = 0f
        lastRawPower = null
        lastRawRoughness = null
        degraded = false
        stage = InksplashStage.Empty
        reason = null
        lastMark = InksplashMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == InksplashStage.Failed) {
            return
        }
        stage = when {
            splotches.isEmpty() -> InksplashStage.Empty
            degraded -> InksplashStage.Degraded
            else -> InksplashStage.Ready
        }
    }

    private fun reject(): InksplashState {
        lastMark = InksplashMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = InksplashStage.Failed
        lastMark = InksplashMark.INVALID
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
    }

    private fun publish(): InksplashState {
        state = InksplashState(splotches = splotches, spreadDeg = spreadDeg)
        return state
    }
}
