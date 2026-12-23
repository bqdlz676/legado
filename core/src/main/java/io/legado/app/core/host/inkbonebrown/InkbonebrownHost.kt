package io.legado.app.core.host.inkbonebrown

import io.legado.app.core.host.inkbonebrown.BonebrownEvent
import io.legado.app.core.host.inkbonebrown.BonebrownSpec
import io.legado.app.core.host.inkbonebrown.BonebrownStage
import io.legado.app.core.host.inkbonebrown.BonebrownState
import io.legado.app.core.host.inkbonebrown.BonebrownVerdict
import kotlin.math.min

/**
 * 骨褐状态机迁移器（纯 JVM，可单测；不读系统钟、不取随机）。
 *
 * 迁移要点（对应派单主题：暗褐沉静度与是否发灰）：
 * - 骨炭比钳到 [CHAR_MIN, CHAR_MAX]，胶浓钳到 [GLUE_MIN, GLUE_MAX]，越界记 clamped；
 * - 沉静度 = min(1, 骨炭比×0.6 + 胶浓×0.4)，再钳到 [0,1]；
 * - 胶浓 < [ASHY_THRESHOLD] 判发灰 ashy；同 char+glue 重复事件记幂等；
 * - 四态：Ready（规格完整无降级）/ Degraded（有钳制或发灰）/ Empty（未设骨炭）/ Failed（输入非法）；
 * - Reset 清空规格回到 Empty；累计统计不随 Reset 清零，便于事后审计全量事件。
 */
class InkbonebrownHost {

    private companion object {
        const val CHAR_MIN = 0f
        const val CHAR_MAX = 1f
        const val GLUE_MIN = 0f
        const val GLUE_MAX = 1f
        const val ASHY_THRESHOLD = 0.2f
        const val CHAR_WEIGHT = 0.6f
        const val GLUE_WEIGHT = 0.4f
    }

    /** 当前快照（不可变，外部只读）。 */
    var state: BonebrownState = BonebrownState(BonebrownSpec(0f, 0f), depth = 0f, ashy = false)
        private set

    /** 宿主显式四态。 */
    var stage: BonebrownStage = BonebrownStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: BonebrownVerdict = BonebrownVerdict.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkbonebrownStats = InkbonebrownStats.Empty
        private set

    private var charRatio: Float = 0f
    private var glueDensity: Float = 0f
    private var charSet: Boolean = false
    private var glueSet: Boolean = false

    /** 钳制标记跨事件粘滞：任一维度越置位即保持，落定路径回读；Reset 才清。 */
    private var clampedSeen: Boolean = false

    /** 事件入口。 */
    fun dispatch(event: BonebrownEvent): BonebrownState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        when (event) {
            is BonebrownEvent.SetChar -> onSetChar(event.v)
            is BonebrownEvent.SetGlue -> onSetGlue(event.v)
            BonebrownEvent.Reset -> onReset()
        }
        return state
    }

    private fun onSetChar(v: Float) {
        if (v.isNaN() || v.isInfinite()) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            stage = BonebrownStage.Failed
            reason = "char ratio non-finite"
            lastMark = BonebrownVerdict.INVALID
            return
        }
        if (charSet && charRatio == v) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = BonebrownVerdict.IDLE
            return
        }
        val clampedChar = v.coerceIn(CHAR_MIN, CHAR_MAX)
        val clamped = v != clampedChar
        charRatio = clampedChar
        charSet = true
        if (clamped) {
            clampedSeen = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        evaluate()
    }

    private fun onSetGlue(v: Float) {
        if (v.isNaN() || v.isInfinite()) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            stage = BonebrownStage.Failed
            reason = "glue density non-finite"
            lastMark = BonebrownVerdict.INVALID
            return
        }
        if (glueSet && glueDensity == v) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = BonebrownVerdict.IDLE
            return
        }
        val clampedGlue = v.coerceIn(GLUE_MIN, GLUE_MAX)
        val clamped = v != clampedGlue
        glueDensity = clampedGlue
        glueSet = true
        if (clamped) {
            clampedSeen = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        evaluate()
    }

    private fun onReset() {
        charRatio = 0f
        glueDensity = 0f
        charSet = false
        glueSet = false
        clampedSeen = false
        stage = BonebrownStage.Empty
        reason = null
        lastMark = BonebrownVerdict.PLAIN
        state = BonebrownState(BonebrownSpec(0f, 0f), depth = 0f, ashy = false)
    }

    /** 规格齐套后落定快照；骨炭未设则回 Empty。钳制标记跨事件粘滞，落定路径回读。 */
    private fun evaluate() {
        if (!charSet || !glueSet) {
            stage = BonebrownStage.Empty
            reason = null
            lastMark = BonebrownVerdict.PLAIN
            state = BonebrownState(BonebrownSpec(charRatio, glueDensity), depth = 0f, ashy = false)
            return
        }
        val ashy = glueDensity < ASHY_THRESHOLD
        val raw = charRatio * CHAR_WEIGHT + glueDensity * GLUE_WEIGHT
        val depth = min(1f, raw).coerceIn(0f, 1f)
        val degraded = clampedSeen || ashy
        stats = stats.copy(
            ashyCount = stats.ashyCount + if (ashy) 1 else 0,
            settleCount = stats.settleCount + 1,
        )
        stage = if (degraded) BonebrownStage.Degraded else BonebrownStage.Ready
        lastMark = when {
            clampedSeen -> BonebrownVerdict.CLAMPED
            ashy -> BonebrownVerdict.ASHY
            else -> BonebrownVerdict.PLAIN
        }
        reason = null
        state = BonebrownState(BonebrownSpec(charRatio, glueDensity), depth = depth, ashy = ashy)
    }
}
