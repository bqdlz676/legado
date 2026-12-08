package io.legado.app.core.host.papergrain

import io.legado.app.core.host.papergrain.GrainMark
import io.legado.app.core.host.papergrain.GrainSpec
import io.legado.app.core.host.papergrain.GrainStage
import io.legado.app.core.host.papergrain.GrainState
import io.legado.app.core.host.papergrain.PaperGrainEvent
import io.legado.app.core.host.papergrain.PaperGrainStats

/**
 * 宣纸纤维纹理状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，归一规则全部
 * 收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① 纸张种类只接受 宣纸 / 绢帛 / 竹简 / 牛皮，其他回落宣纸计 invalid。
 * - ② scale 钳到 [0.5, 3.0]，越界计 clamped。
 * - ③ 纤维密度随 scale 反向映射到 [0.15, 0.85]，触及上沿计 saturated。
 * - ④ 对比度钳到 [0.1, 0.9]，被钳计 clamped。
 * - ⑤ scale ≥ 2.5 时 grainVisible 置 false，计 suppressed。
 * - ⑥ 四态 Ready / Degraded（invalid / clamped / saturated / suppressed）/ Empty(尚无被接受事件) / Failed。
 */
class PaperGrainHost {

    private companion object {
        /** scale 下限（判据②）。 */
        const val SCALE_MIN = 0.5f

        /** scale 上限（判据②）。 */
        const val SCALE_MAX = 3f

        /** 纤维密度下限（判据③）。 */
        const val DENSITY_MIN = 0.15f

        /** 纤维密度上限（判据③）。 */
        const val DENSITY_MAX = 0.85f

        /** 对比度下限（判据④）。 */
        const val CONTRAST_MIN = 0.1f

        /** 对比度上限（判据④）。 */
        const val CONTRAST_MAX = 0.9f

        /** 放大抑制门槛（判据⑤）。 */
        const val SUPPRESS_AT = 2.5f

        /** 未设置时的兜底缩放。 */
        const val DEFAULT_SCALE = 1f

        /** 非法纸张回落种类（判据①）。 */
        const val DEFAULT_PAPER = "宣纸"

        /** 接受的纸张种类白名单（判据①）。 */
        val VALID_PAPERS = setOf("宣纸", "绢帛", "竹简", "牛皮")

        /** 各纸张种类的对比度基准（表内值均落在 [0.1, 0.9]，钳制为防御支路）。 */
        val PAPER_CONTRAST = mapOf(
            "宣纸" to 0.50f,
            "绢帛" to 0.58f,
            "竹简" to 0.32f,
            "牛皮" to 0.44f,
        )
    }

    /** 当前纹理快照（不可变，外部只读）。 */
    var state: GrainState = GrainState(
        spec = GrainSpec(scale = DEFAULT_SCALE, fiberDensity = DENSITY_MAX, contrast = 0.5f),
        grainVisible = true,
        seed = 0,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: GrainStage = GrainStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: GrainMark = GrainMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: PaperGrainStats = PaperGrainStats.Empty
        private set

    /** 当前缩放；未设置为 null（Empty 判据⑥）。 */
    private var scale: Float? = null

    /** 当前纸张种类。 */
    private var paperKind: String = DEFAULT_PAPER

    /** 当前再生种子。 */
    private var seed: Int = 0

    /** 是否已有被接受落定的事件；Empty 以「尚未交互」为口径，而非缩放维度是否已设。 */
    private var interacted: Boolean = false

    /** 降级置位：发生过 invalid / clamped / saturated / suppressed 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: PaperGrainEvent): GrainState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is PaperGrainEvent.SetScale -> onSetScale(event.scale)
            is PaperGrainEvent.SetPaper -> onSetPaper(event.kind)
            is PaperGrainEvent.Regen -> onRegen(event.seed)
            is PaperGrainEvent.Reset -> onReset()
        }
    }

    private fun onSetScale(raw: Float): GrainState {
        if (stage == GrainStage.Failed) {
            return reject()
        }
        if (!raw.isNaN() && !raw.isInfinite()) {
            // 有限浮点，继续归一。
        } else {
            fail("缩放含非有限浮点值：$raw")
            return state
        }
        interacted = true

        val scaleClamped = raw < SCALE_MIN || raw > SCALE_MAX
        val nextScale = raw.coerceIn(SCALE_MIN, SCALE_MAX)

        val rawDensity = densityFor(raw)
        val saturated = rawDensity > DENSITY_MAX

        val contrastRaw = PAPER_CONTRAST.getValue(paperKind)
        val contrastClamped = contrastRaw < CONTRAST_MIN || contrastRaw > CONTRAST_MAX

        val suppressed = nextScale >= SUPPRESS_AT

        scale = nextScale
        if (scaleClamped || contrastClamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (saturated) {
            degraded = true
            stats = stats.copy(saturatedCount = stats.saturatedCount + 1)
        }
        if (suppressed) {
            degraded = true
            stats = stats.copy(suppressedCount = stats.suppressedCount + 1)
        }
        lastMark = when {
            suppressed -> GrainMark.SUPPRESSED
            saturated -> GrainMark.SATURATED
            scaleClamped || contrastClamped -> GrainMark.CLAMPED
            else -> GrainMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetPaper(kind: String): GrainState {
        if (stage == GrainStage.Failed) {
            return reject()
        }
        interacted = true
        if (kind in VALID_PAPERS) {
            paperKind = kind
            lastMark = GrainMark.PLAIN
        } else {
            paperKind = DEFAULT_PAPER
            degraded = true
            lastMark = GrainMark.INVALID
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onRegen(nextSeed: Int): GrainState {
        if (stage == GrainStage.Failed) {
            return reject()
        }
        interacted = true
        seed = nextSeed
        lastMark = GrainMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): GrainState {
        scale = null
        paperKind = DEFAULT_PAPER
        seed = 0
        interacted = false
        degraded = false
        stage = GrainStage.Empty
        reason = null
        lastMark = GrainMark.PLAIN
        return publish()
    }

    /** 密度反向映射：scale 0.5 → 0.85（最密），scale 3.0 → 0.15（最疏）（判据③）。 */
    private fun densityFor(rawScale: Float): Float {
        val span = SCALE_MAX - SCALE_MIN
        val ratio = (rawScale - SCALE_MIN) / span
        return DENSITY_MAX - ratio * (DENSITY_MAX - DENSITY_MIN)
    }

    private fun refreshStage() {
        if (stage == GrainStage.Failed) {
            return
        }
        // Empty 只表示尚无被接受事件；已交互后出现 invalid/clamped/saturated/suppressed 即落 Degraded，
        // 空态判定不得抢占降级判定。
        stage = when {
            !interacted -> GrainStage.Empty
            degraded -> GrainStage.Degraded
            else -> GrainStage.Ready
        }
    }

    private fun reject(): GrainState {
        lastMark = GrainMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = GrainStage.Failed
        lastMark = GrainMark.INVALID
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
    }

    private fun publish(): GrainState {
        val effectiveScale = scale ?: DEFAULT_SCALE
        val density = densityFor(effectiveScale).coerceIn(DENSITY_MIN, DENSITY_MAX)
        val contrast = PAPER_CONTRAST.getValue(paperKind).coerceIn(CONTRAST_MIN, CONTRAST_MAX)
        val visible = effectiveScale < SUPPRESS_AT
        state = GrainState(
            spec = GrainSpec(
                scale = effectiveScale,
                fiberDensity = density,
                contrast = contrast,
            ),
            grainVisible = visible,
            seed = seed,
        )
        return state
    }
}
