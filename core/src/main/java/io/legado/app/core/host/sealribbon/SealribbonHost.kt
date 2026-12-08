package io.legado.app.core.host.sealribbon

import io.legado.app.core.host.sealribbon.RibbonDrop
import io.legado.app.core.host.sealribbon.SealribbonEvent
import io.legado.app.core.host.sealribbon.SealribbonMark
import io.legado.app.core.host.sealribbon.SealribbonStage
import io.legado.app.core.host.sealribbon.SealribbonState
import io.legado.app.core.host.sealribbon.SealribbonStats
import kotlin.math.min

/**
 * 印绶状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - ① weightG 钳到 [5, 120] g，越界计 clamped。
 * - ② hangMs 只在 anchored 时累加，deltaMs ≤0 被拒计 rejected。
 * - ③ angleDeg = min(18, weightG/120 × 18 + hangMs/60000 × 2)，结果钳到 [0, 18]。
 * - ④ Unhang 后 hangMs 归零但 weightG 保留计 unhung。
 * - ⑤ 未悬挂时 Tick noop 计 noop。
 * - ⑥ 四态 Ready / Degraded(有 clamped) / Empty(未悬挂) / Failed。
 *
 * Host 不取系统时钟、不碰平台类型；非有限浮点输入进 Failed，快照内不产生 NaN。
 */
class SealribbonHost {

    private companion object {
        /** 重量下限（g，判据①）。 */
        const val WEIGHT_MIN = 5f

        /** 重量上限（g）。 */
        const val WEIGHT_MAX = 120f

        /** 垂坠角度上限（度，判据③）。 */
        const val ANGLE_MAX = 18f

        /** 重量折算系数：满重对应满角。 */
        const val WEIGHT_ANGLE = ANGLE_MAX / WEIGHT_MAX

        /** 时长折算系数：满一分钟贡献 2 度（判据③）。 */
        const val TIME_ANGLE_PER_MS = 2f / 60000f

        /** 兜底重量（g，未挂印前的快照值）。 */
        const val DEFAULT_WEIGHT = 60f
    }

    /** 当前印绶快照（不可变，外部只读）。 */
    var state: SealribbonState = SealribbonState(
        drop = RibbonDrop(weightG = DEFAULT_WEIGHT, hangMs = 0L, angleDeg = 0f),
        anchored = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: SealribbonStage = SealribbonStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: SealribbonMark = SealribbonMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: SealribbonStats = SealribbonStats.Empty
        private set

    /** 当前印章重量（g）；解绶后保留（判据④）。 */
    private var weightG: Float = DEFAULT_WEIGHT

    /** 累计悬挂时长（ms）；仅悬挂中累加（判据②）。 */
    private var hangMs: Long = 0L

    /** 当前是否悬挂中。 */
    private var anchored: Boolean = false

    /** 降级置位：发生过 clamped 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: SealribbonEvent): SealribbonState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is SealribbonEvent.Hang -> onHang(event.weightG)
            is SealribbonEvent.Tick -> onTick(event.deltaMs)
            is SealribbonEvent.Unhang -> onUnhang()
            is SealribbonEvent.Reset -> onReset()
        }
    }

    private fun onHang(rawWeight: Float): SealribbonState {
        if (stage == SealribbonStage.Failed) {
            return reject()
        }
        if (rawWeight.isNaN() || rawWeight.isInfinite()) {
            fail("印章重量含非有限浮点值：$rawWeight")
            return publish()
        }
        val clamped = rawWeight < WEIGHT_MIN || rawWeight > WEIGHT_MAX
        weightG = rawWeight.coerceIn(WEIGHT_MIN, WEIGHT_MAX)
        hangMs = 0L
        anchored = true
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = SealribbonMark.CLAMPED
        } else {
            lastMark = SealribbonMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onTick(deltaMs: Long): SealribbonState {
        if (stage == SealribbonStage.Failed) {
            return reject()
        }
        if (!anchored) {
            // 判据⑤：未悬挂时 Tick noop，不改变状态。
            stats = stats.copy(noopCount = stats.noopCount + 1)
            lastMark = SealribbonMark.NOOP
            return publish()
        }
        if (deltaMs <= 0L) {
            // 判据②：非正时长被拒，不累加。
            return reject()
        }
        hangMs += deltaMs
        lastMark = SealribbonMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onUnhang(): SealribbonState {
        if (stage == SealribbonStage.Failed) {
            return reject()
        }
        if (!anchored) {
            return reject()
        }
        // 判据④：hangMs 归零，weightG 保留。
        anchored = false
        hangMs = 0L
        stats = stats.copy(unhungCount = stats.unhungCount + 1)
        lastMark = SealribbonMark.UNHUNG
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): SealribbonState {
        weightG = DEFAULT_WEIGHT
        hangMs = 0L
        anchored = false
        degraded = false
        stage = SealribbonStage.Empty
        reason = null
        lastMark = SealribbonMark.PLAIN
        return publish()
    }

    /** 判据③：min(18, 重量贡献 + 时长贡献)，再钳到 [0, 18]。 */
    private fun computeAngle(): Float {
        val weightPart = weightG * WEIGHT_ANGLE
        val timePart = hangMs.toFloat() * TIME_ANGLE_PER_MS
        val raw = weightPart + timePart
        return min(ANGLE_MAX, raw).coerceIn(0f, ANGLE_MAX)
    }

    private fun refreshStage() {
        if (stage == SealribbonStage.Failed) {
            return
        }
        stage = when {
            !anchored -> SealribbonStage.Empty
            degraded -> SealribbonStage.Degraded
            else -> SealribbonStage.Ready
        }
    }

    private fun reject(): SealribbonState {
        lastMark = SealribbonMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = SealribbonStage.Failed
        lastMark = SealribbonMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
    }

    private fun publish(): SealribbonState {
        val next = SealribbonState(
            drop = RibbonDrop(weightG = weightG, hangMs = hangMs, angleDeg = computeAngle()),
            anchored = anchored,
        )
        state = next
        return next
    }
}
