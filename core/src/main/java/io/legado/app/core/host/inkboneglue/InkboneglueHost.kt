package io.legado.app.core.host.inkboneglue

import kotlin.math.min

import io.legado.app.core.host.inkboneglue.BoneglueSpec
import io.legado.app.core.host.inkboneglue.BoneglueState
import io.legado.app.core.host.inkboneglue.InkboneglueEvent
import io.legado.app.core.host.inkboneglue.InkboneglueMark
import io.legado.app.core.host.inkboneglue.InkboneglueStage
import io.legado.app.core.host.inkboneglue.InkboneglueStats

/**
 * 骨胶状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，胶份 / 水比钳制与
 * 凝滞判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① glueParts 钳到 [0, 20]，越界计 clamped。
 * - ② waterRatio 钳到 [0, 1]，越界计 clamped；NaN/Inf 落 Failed；未设胶份时先到的水比被拒。
 * - ③ tack = 胶份/20×0.7 + (1 − 水比)×0.3，取 min(1) 后钳到 [0,1]。
 * - ④ waterRatio > 0.8f 时 gelled=true，计 gelled。
 * - ⑤ 同 glue / water 重复下发幂等，计 idempotent，不改状态。
 * - ⑥ 四态 Ready / Degraded（clamped / gelled）/ Empty（未设胶份）/ Failed。
 */
class InkboneglueHost {

    private companion object {
        /** 胶份下限（判据①）。 */
        const val GLUE_MIN = 0

        /** 胶份上限（判据①）。 */
        const val GLUE_MAX = 20

        /** 胶份归一满量程：满黏结力对应胶份 20（判据③）。 */
        const val GLUE_BASE = 20f

        /** 水比下限（判据②）。 */
        const val WATER_MIN = 0f

        /** 水比上限（判据②）。 */
        const val WATER_MAX = 1f

        /** 凝滞阈值：水比严格大于此值判 gelled（判据④）。 */
        const val GELLED_ABOVE = 0.8f

        /** 胶份折合黏结力权重（判据③）。 */
        const val WEIGHT_GLUE = 0.7f

        /** 水比折合黏结力权重（判据③）。 */
        const val WEIGHT_WATER = 0.3f
    }

    /** 当前骨胶快照（不可变，外部只读）；未设胶份时规格为零值。 */
    var state: BoneglueState = BoneglueState(
        spec = BoneglueSpec(glueParts = 0, waterRatio = 0f),
        tack = 0f,
        gelled = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkboneglueStage = InkboneglueStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkboneglueMark = InkboneglueMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkboneglueStats = InkboneglueStats.Empty
        private set

    /** 当前胶份；null 表示未设胶份（Empty）。 */
    private var glue: Int? = null

    /** 当前水比（判据②）。 */
    private var water: Float = 0f

    /** 是否已设过胶份；未设落 Empty（判据⑥）。 */
    private var glueSet: Boolean = false

    /** 水比是否已设过；用于区分首次下发与同值幂等。 */
    private var waterSet: Boolean = false

    /** 降级置位：发生过 clamped / gelled 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkboneglueEvent): BoneglueState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkboneglueEvent.SetGlue -> onSetGlue(event.n)
            is InkboneglueEvent.SetWater -> onSetWater(event.v)
            is InkboneglueEvent.Reset -> onReset()
        }
    }

    private fun onSetGlue(raw: Int): BoneglueState {
        if (stage == InkboneglueStage.Failed) {
            return reject()
        }
        val stored = glue
        if (glueSet && stored != null && raw == stored) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkboneglueMark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < GLUE_MIN || raw > GLUE_MAX
        glue = raw.coerceIn(GLUE_MIN, GLUE_MAX)
        glueSet = true
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = if (clamped) InkboneglueMark.CLAMPED else InkboneglueMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetWater(raw: Float): BoneglueState {
        if (stage == InkboneglueStage.Failed) {
            return reject()
        }
        if (raw.isNaN() || raw.isInfinite()) {
            fail("水比含非有限浮点值：$raw")
            return state
        }
        if (!glueSet) {
            return reject()
        }
        if (waterSet && raw == water) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkboneglueMark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < WATER_MIN || raw > WATER_MAX
        water = raw.coerceIn(WATER_MIN, WATER_MAX)
        waterSet = true
        val gelled = water > GELLED_ABOVE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (gelled) {
            degraded = true
            stats = stats.copy(gelledCount = stats.gelledCount + 1)
        }
        lastMark = when {
            gelled -> InkboneglueMark.GELLED
            clamped -> InkboneglueMark.CLAMPED
            else -> InkboneglueMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): BoneglueState {
        glue = null
        water = 0f
        glueSet = false
        waterSet = false
        degraded = false
        reason = null
        stage = InkboneglueStage.Empty
        lastMark = InkboneglueMark.PLAIN
        return publish()
    }

    /** 黏结力：胶份/20×0.7 + (1 − 水比)×0.3，取 min(1) 后钳到 [0,1]（判据③）。 */
    private fun tackOf(): Float {
        val gluePart = (glue ?: 0) / GLUE_BASE * WEIGHT_GLUE
        val waterPart = (1f - water) * WEIGHT_WATER
        val raw = min(1f, gluePart + waterPart)
        return raw.coerceIn(0f, 1f)
    }

    /** 凝滞：水比严格大于 0.8（判据④）。 */
    private fun gelledOf(): Boolean = water > GELLED_ABOVE

    private fun refreshStage() {
        if (stage == InkboneglueStage.Failed) {
            return
        }
        stage = when {
            !glueSet -> InkboneglueStage.Empty
            degraded -> InkboneglueStage.Degraded
            else -> InkboneglueStage.Ready
        }
    }

    private fun reject(): BoneglueState {
        lastMark = InkboneglueMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = InkboneglueStage.Failed
        lastMark = InkboneglueMark.INVALID
    }

    private fun publish(): BoneglueState {
        val spec = BoneglueSpec(glueParts = glue ?: 0, waterRatio = water)
        state = BoneglueState(spec = spec, tack = tackOf(), gelled = gelledOf())
        return state
    }
}
