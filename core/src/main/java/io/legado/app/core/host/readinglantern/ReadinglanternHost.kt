package io.legado.app.core.host.readinglantern

import io.legado.app.core.host.readinglantern.LanternSpec
import io.legado.app.core.host.readinglantern.LanternState
import io.legado.app.core.host.readinglantern.ReadinglanternEvent
import io.legado.app.core.host.readinglantern.ReadinglanternMark
import io.legado.app.core.host.readinglantern.ReadinglanternStage
import io.legado.app.core.host.readinglantern.ReadinglanternStats

/**
 * 阅读灯笼状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，亮度 / 透光率钳制
 * 与刺目判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① wickLumen 钳到 [0, 500]，越界计 clamped。
 * - ② shadeTransmittance 钳到 [0, 1]，越界计 clamped。
 * - ③ illuminance = min(1, 灯芯亮度/500 × 灯罩透光率)，钳到 [0, 1]。
 * - ④ illuminance > 0.8 且 shadeTransmittance > 0.7 时 glaring=true，计 glaring。
 * - ⑤ 同亮度同透光率重复提交幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（clamped / glaring）/ Empty（未设灯芯）/ Failed。
 */
class ReadinglanternHost {

    private companion object {
        /** 灯芯亮度下限（判据①）。 */
        const val WICK_MIN = 0f

        /** 灯芯亮度上限（判据①）。 */
        const val WICK_MAX = 500f

        /** 透光率下限（判据②）。 */
        const val SHADE_MIN = 0f

        /** 透光率上限（判据②）。 */
        const val SHADE_MAX = 1f

        /** 刺目照度阈值（判据④）：严格大于才刺目。 */
        const val GLARE_ILLUMINANCE = 0.8f

        /** 刺目透光率阈值（判据④）：严格大于才刺目。 */
        const val GLARE_SHADE = 0.7f
    }

    /** 当前灯笼快照（不可变，外部只读）。 */
    var state: LanternState = LanternState(
        spec = LanternSpec(wickLumen = WICK_MIN, shadeTransmittance = SHADE_MIN),
        illuminance = 0f,
        glaring = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadinglanternStage = ReadinglanternStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadinglanternMark = ReadinglanternMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadinglanternStats = ReadinglanternStats.Empty
        private set

    /** 灯芯是否已设置；未设置落 Empty（判据⑥）。 */
    private var hasWick: Boolean = false

    /** 当前灯芯亮度（钳制后）。 */
    private var wick: Float = WICK_MIN

    /** 当前灯罩透光率（钳制后）。 */
    private var shade: Float = SHADE_MIN

    /** 当前刺目标记（快照回读；记忆前值供边沿收口，避免同态二次累计）。 */
    private var glaring: Boolean = false

    /** 上一条原始灯芯亮度；用于判据⑤幂等比对。 */
    private var lastRawWick: Float? = null

    /** 上一条原始透光率；用于判据⑤幂等比对。 */
    private var lastRawShade: Float? = null

    /** 降级置位：发生过 clamped / glaring 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadinglanternEvent): LanternState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadinglanternEvent.SetWick -> onSetWick(event.l)
            is ReadinglanternEvent.SetShade -> onSetShade(event.t)
            ReadinglanternEvent.Reset -> onReset()
        }
    }

    private fun onSetWick(l: Float): LanternState {
        if (stage == ReadinglanternStage.Failed) {
            return reject()
        }
        if (!l.isFinite()) {
            return fail("灯芯亮度非有限值：$l")
        }

        val clamped = l < WICK_MIN || l > WICK_MAX
        wick = l.coerceIn(WICK_MIN, WICK_MAX)
        hasWick = true
        val idempotent = lastRawWick != null && lastRawShade != null &&
            lastRawWick == l && lastRawShade == shade
        lastRawWick = l
        lastRawShade = shade

        val wasGlaring = glaring
        glaring = glaringNow()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadinglanternMark.CLAMPED
            }
            glaring && !wasGlaring -> {
                degraded = true
                stats = stats.copy(glaringCount = stats.glaringCount + 1)
                lastMark = ReadinglanternMark.GLARING
            }
            glaring -> {
                degraded = true
                lastMark = ReadinglanternMark.GLARING
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = ReadinglanternMark.IDEMPOTENT
            }
            else -> lastMark = ReadinglanternMark.PLAIN
        }
        // 幂等早退仍计入 successCount：合规处置每发生一次落一次成功账。
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetShade(t: Float): LanternState {
        if (stage == ReadinglanternStage.Failed) {
            return reject()
        }
        // 判据⑥：未设灯芯时透光率动作被拒，快照保持空态。
        if (!hasWick) {
            return reject()
        }
        if (!t.isFinite()) {
            return fail("灯罩透光率非有限值：$t")
        }

        val clamped = t < SHADE_MIN || t > SHADE_MAX
        shade = t.coerceIn(SHADE_MIN, SHADE_MAX)
        val idempotent = lastRawWick != null && lastRawShade != null &&
            lastRawWick == wick && lastRawShade == t
        lastRawWick = wick
        lastRawShade = t

        val wasGlaring = glaring
        glaring = glaringNow()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadinglanternMark.CLAMPED
            }
            glaring && !wasGlaring -> {
                degraded = true
                stats = stats.copy(glaringCount = stats.glaringCount + 1)
                lastMark = ReadinglanternMark.GLARING
            }
            glaring -> {
                degraded = true
                lastMark = ReadinglanternMark.GLARING
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = ReadinglanternMark.IDEMPOTENT
            }
            else -> lastMark = ReadinglanternMark.PLAIN
        }
        // 幂等早退仍计入 successCount：合规处置每发生一次落一次成功账。
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): LanternState {
        wick = WICK_MIN
        shade = SHADE_MIN
        hasWick = false
        lastRawWick = null
        lastRawShade = null
        glaring = false
        degraded = false
        stage = ReadinglanternStage.Empty
        reason = null
        lastMark = ReadinglanternMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ReadinglanternStage.Failed) {
            return
        }
        stage = when {
            !hasWick -> ReadinglanternStage.Empty
            degraded -> ReadinglanternStage.Degraded
            else -> ReadinglanternStage.Ready
        }
    }

    private fun reject(): LanternState {
        lastMark = ReadinglanternMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(message: String): LanternState {
        stage = ReadinglanternStage.Failed
        reason = message
        lastMark = ReadinglanternMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun publish(): LanternState {
        val illuminance = computeIlluminance()
        state = LanternState(
            spec = LanternSpec(wickLumen = wick, shadeTransmittance = shade),
            illuminance = illuminance,
            glaring = glaring,
        )
        return state
    }

    /** 照度 = 灯芯亮度/500 × 灯罩透光率，钳到 [0, 1]（判据③）。 */
    private fun computeIlluminance(): Float {
        val raw = wick / WICK_MAX * shade
        return raw.coerceIn(0f, 1f)
    }

    /** 照度 > 0.8 且透光率 > 0.7 即刺目（判据④）。 */
    private fun glaringNow(): Boolean =
        computeIlluminance() > GLARE_ILLUMINANCE && shade > GLARE_SHADE
}
