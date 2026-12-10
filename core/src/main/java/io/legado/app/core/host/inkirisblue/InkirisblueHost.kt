package io.legado.app.core.host.inkirisblue

import io.legado.app.core.host.inkirisblue.IrisblueEvent
import io.legado.app.core.host.inkirisblue.IrisblueSpec
import io.legado.app.core.host.inkirisblue.IrisblueStage
import io.legado.app.core.host.inkirisblue.IrisblueState
import io.legado.app.core.host.inkirisblue.IrisblueVerdict
import kotlin.math.min

/**
 * 鸢尾蓝状态机迁移器（纯 JVM，可单测；不读系统钟、不取随机）。
 *
 * 迁移要点（对应派单主题：清冷蓝雅致）：
 * - 浸提浓度钳到 [0, 1]，灰调比例钳到 [0, 1]，越界记 clamped；
 * - 雅致度 = min(1, 浸提×0.65 + (1−灰调)×0.35)，再钳到 [0,1]；
 * - 灰调比例 > [LEADEN_THRESHOLD] 判发铅 leadened；同 root+grey 重复事件记幂等；
 * - 四态：Ready（规格完整无降级）/ Degraded（有钳制或发铅）/ Empty（未设浸提）/ Failed（输入非法）；
 * - Reset 清空规格回到 Empty；累计统计不随 Reset 清零，便于事后审计全量事件。
 */
class InkirisblueHost {

    private companion object {
        const val MIN = 0f
        const val MAX = 1f
        const val LEADEN_THRESHOLD = 0.75f
        const val ROOT_WEIGHT = 0.65f
        const val GREY_WEIGHT = 0.35f
    }

    /** 当前快照（不可变，外部只读）。 */
    var state: IrisblueState = IrisblueState(IrisblueSpec(0f, 0f), elegance = 0f, leadened = false)
        private set

    /** 宿主显式四态。 */
    var stage: IrisblueStage = IrisblueStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: IrisblueVerdict = IrisblueVerdict.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkirisblueStats = InkirisblueStats.Empty
        private set

    private var root: Float = 0f
    private var grey: Float = 0f
    private var rootSet: Boolean = false
    private var greySet: Boolean = false

    /** 各维钳制留痕：齐套前先到的钳制标记不丢，待两维齐套后一并落账。 */
    private var rootClamped: Boolean = false
    private var greyClamped: Boolean = false

    /** 事件入口。 */
    fun dispatch(event: IrisblueEvent): IrisblueState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        when (event) {
            is IrisblueEvent.SetRoot -> onSetRoot(event.v)
            is IrisblueEvent.SetGrey -> onSetGrey(event.v)
            IrisblueEvent.Reset -> onReset()
        }
        return state
    }

    private fun onSetRoot(v: Float) {
        if (v.isNaN() || v.isInfinite()) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            stage = IrisblueStage.Failed
            reason = "root extract non-finite"
            lastMark = IrisblueVerdict.INVALID
            return
        }
        if (rootSet && root == v) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = IrisblueVerdict.IDLE
            return
        }
        val clampedRoot = v.coerceIn(MIN, MAX)
        val clamped = v != clampedRoot
        root = clampedRoot
        rootSet = true
        rootClamped = clamped
        evaluate()
    }

    private fun onSetGrey(v: Float) {
        if (v.isNaN() || v.isInfinite()) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            stage = IrisblueStage.Failed
            reason = "grey shift non-finite"
            lastMark = IrisblueVerdict.INVALID
            return
        }
        if (greySet && grey == v) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = IrisblueVerdict.IDLE
            return
        }
        val clampedGrey = v.coerceIn(MIN, MAX)
        val clamped = v != clampedGrey
        grey = clampedGrey
        greySet = true
        greyClamped = clamped
        evaluate()
    }

    private fun onReset() {
        root = 0f
        grey = 0f
        rootSet = false
        greySet = false
        rootClamped = false
        greyClamped = false
        stage = IrisblueStage.Empty
        reason = null
        lastMark = IrisblueVerdict.PLAIN
        state = IrisblueState(IrisblueSpec(0f, 0f), elegance = 0f, leadened = false)
    }

    /** 规格齐套后落定快照；浸提未设则回 Empty。 */
    private fun evaluate() {
        if (!rootSet || !greySet) {
            stage = IrisblueStage.Empty
            reason = null
            lastMark = IrisblueVerdict.PLAIN
            state = IrisblueState(IrisblueSpec(root, grey), elegance = 0f, leadened = false)
            return
        }
        val clamped = rootClamped || greyClamped
        val leadened = grey > LEADEN_THRESHOLD
        val raw = root * ROOT_WEIGHT + (1f - grey) * GREY_WEIGHT
        val elegance = raw.coerceAtMost(1f).coerceIn(MIN, MAX)
        val degraded = clamped || leadened
        stats = stats.copy(
            clampedCount = stats.clampedCount + if (clamped) 1 else 0,
            leadenedCount = stats.leadenedCount + if (leadened) 1 else 0,
            settleCount = stats.settleCount + 1,
        )
        stage = if (degraded) IrisblueStage.Degraded else IrisblueStage.Ready
        lastMark = when {
            clamped -> IrisblueVerdict.CLAMPED
            leadened -> IrisblueVerdict.LEADEN
            else -> IrisblueVerdict.PLAIN
        }
        reason = null
        state = IrisblueState(IrisblueSpec(root, grey), elegance = elegance, leadened = leadened)
    }
}
