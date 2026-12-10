package io.legado.app.core.host.readingandron

import io.legado.app.core.host.readingandron.AndronEvent
import io.legado.app.core.host.readingandron.AndronSpec
import io.legado.app.core.host.readingandron.AndronStage
import io.legado.app.core.host.readingandron.AndronState
import io.legado.app.core.host.readingandron.AndronVerdict
import kotlin.math.min

/**
 * 读厅状态机迁移器（纯 JVM，可单测；不读系统钟、不取随机）。
 *
 * 迁移要点（对应派单主题：私密阅读度与是否扰扰）：
 * - 席位钳到 [COUCHES_MIN, COUCHES_MAX]，帘幕钳到 [CURTAIN_MIN, CURTAIN_MAX]，越界记 clamped；
 * - 私密度 = min(1, (12−席位)/11×0.45 + 帘幕/12×0.55)，再钳到 [0,1]；
 * - 帘幕 < 席位半数判扰扰 disturbed；同 couches+curtains 重复事件记幂等；
 * - 四态：Ready（规格完整无降级）/ Degraded（有钳制或扰扰）/ Empty（未设席位）/ Failed（输入非法）；
 *   纯 Int 入参路径上无非有限值，Failed 为预留态，不由常规事件发出；
 * - Reset 清空规格回到 Empty；累计统计不随 Reset 清零，便于事后审计全量事件。
 */
class ReadingandronHost {

    private companion object {
        const val COUCHES_MIN = 1
        const val COUCHES_MAX = 12
        const val CURTAIN_MIN = 0
        const val CURTAIN_MAX = 12
        const val COUCH_WEIGHT = 0.45f
        const val CURTAIN_WEIGHT = 0.55f
    }

    /** 当前快照（不可变，外部只读）。 */
    var state: AndronState = AndronState(AndronSpec(0, 0), privacy = 0f, disturbed = false)
        private set

    /** 宿主显式四态。 */
    var stage: AndronStage = AndronStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: AndronVerdict = AndronVerdict.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingandronStats = ReadingandronStats.Empty
        private set

    private var couches: Int = 0
    private var curtains: Int = 0
    private var couchesSet: Boolean = false
    private var curtainsSet: Boolean = false
    private var clampedSeen: Boolean = false

    /** 事件入口。 */
    fun dispatch(event: AndronEvent): AndronState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        when (event) {
            is AndronEvent.SetCouches -> onSetCouches(event.n)
            is AndronEvent.SetCurtains -> onSetCurtains(event.k)
            AndronEvent.Reset -> onReset()
        }
        return state
    }

    private fun onSetCouches(n: Int) {
        if (couchesSet && couches == n) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = AndronVerdict.IDLE
            return
        }
        val clampedCouches = n.coerceIn(COUCHES_MIN, COUCHES_MAX)
        val clamped = n != clampedCouches
        couches = clampedCouches
        couchesSet = true
        if (clamped) {
            clampedSeen = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        evaluate(clamped)
    }

    private fun onSetCurtains(k: Int) {
        if (curtainsSet && curtains == k) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = AndronVerdict.IDLE
            return
        }
        val clampedCurtains = k.coerceIn(CURTAIN_MIN, CURTAIN_MAX)
        val clamped = k != clampedCurtains
        curtains = clampedCurtains
        curtainsSet = true
        if (clamped) {
            clampedSeen = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        evaluate(clamped)
    }

    private fun onReset() {
        couches = 0
        curtains = 0
        couchesSet = false
        curtainsSet = false
        clampedSeen = false
        stage = AndronStage.Empty
        reason = null
        lastMark = AndronVerdict.PLAIN
        state = AndronState(AndronSpec(0, 0), privacy = 0f, disturbed = false)
    }

    /** 规格齐套后落定快照；席位未设则回 Empty。 */
    private fun evaluate(clamped: Boolean) {
        if (!couchesSet || !curtainsSet) {
            stage = AndronStage.Empty
            reason = null
            lastMark = AndronVerdict.PLAIN
            state = AndronState(AndronSpec(couches, curtains), privacy = 0f, disturbed = false)
            return
        }
        val halfCouches = couches.toFloat() / 2f
        val disturbed = curtains < halfCouches
        val raw = (COUCHES_MAX.toFloat() - couches.toFloat()) / 11f * COUCH_WEIGHT +
            curtains.toFloat() / CURTAIN_MAX.toFloat() * CURTAIN_WEIGHT
        val privacy = raw.coerceAtMost(1f).coerceIn(0f, 1f)
        val degraded = clampedSeen || disturbed
        stats = stats.copy(
            disturbCount = stats.disturbCount + if (disturbed) 1 else 0,
            settleCount = stats.settleCount + 1,
        )
        stage = if (degraded) AndronStage.Degraded else AndronStage.Ready
        lastMark = when {
            clampedSeen -> AndronVerdict.CLAMPED
            disturbed -> AndronVerdict.DISTURB
            else -> AndronVerdict.PLAIN
        }
        reason = null
        state = AndronState(AndronSpec(couches, curtains), privacy = privacy, disturbed = disturbed)
    }
}
