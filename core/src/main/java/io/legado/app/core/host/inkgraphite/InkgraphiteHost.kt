package io.legado.app.core.host.inkgraphite

import kotlin.math.min

/**
 * 石墨墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，鳞径与压力
 * 钳制、银灰光泽折算与剥层判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① flakeMicron 钳到 [1, 80]，越界计 clamped。
 * - ② crushForceN 钳到 [0, 300]，越界计 clamped。
 * - ③ sheen = min(1, 鳞径/80×0.4 + 压力/300×0.6)，钳到 [0, 1]。
 * - ④ 钳制后压力 > 240 时 flaked=true，计 flaked。
 * - ⑤ 同鳞径同压力重复提交幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（clamped / flaked）/ Empty（未设鳞径）/ Failed。
 */
class InkgraphiteHost {

    private companion object {
        /** 鳞径下限（判据①）。 */
        const val FLAKE_MIN = 1f

        /** 鳞径上限（判据①）。 */
        const val FLAKE_MAX = 80f

        /** 压力下限（判据②）。 */
        const val CRUSH_MIN = 0f

        /** 压力上限（判据②）。 */
        const val CRUSH_MAX = 300f

        /** 鳞径折算分母：满光泽对应鳞径 80μm（判据③）。 */
        const val FLAKE_BASE = 80f

        /** 压力折算分母：满光泽对应压力 300N（判据③）。 */
        const val CRUSH_BASE = 300f

        /** 鳞径权重（判据③）。 */
        const val FLAKE_WEIGHT = 0.4f

        /** 压力权重（判据③）。 */
        const val CRUSH_WEIGHT = 0.6f

        /** 光泽归一上限（判据③）。 */
        const val SHEEN_MAX = 1f

        /** 剥层阈值：钳制后压力严格大于该值判剥层（判据④）。 */
        const val FLAKE_GATE = 240f
    }

    /** 当前石墨墨快照（不可变，外部只读）。 */
    var state: GraphiteState = GraphiteState(
        spec = GraphiteSpec(flakeMicron = FLAKE_MIN, crushForceN = CRUSH_MIN),
        sheen = 0f,
        flaked = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkgraphiteStage = InkgraphiteStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkgraphiteMark = InkgraphiteMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkgraphiteStats = InkgraphiteStats.Empty
        private set

    /** 当前鳞片径（已钳制）。 */
    private var flake: Float = FLAKE_MIN

    /** 当前碾压力（已钳制）。 */
    private var crush: Float = CRUSH_MIN

    /** 是否已设鳞片径（判据⑥ Empty 口径）。 */
    private var flakeKnown: Boolean = false

    /** 当前剥层标记（快照回读）。 */
    private var flaked: Boolean = false

    /** 当前银灰光泽（快照回读）。 */
    private var sheen: Float = 0f

    /** 上一条原始鳞片径；用于判据⑤幂等比对。 */
    private var rawFlake: Float? = null

    /** 上一条原始碾压力；用于判据⑤幂等比对。 */
    private var rawCrush: Float? = null

    /** 降级置位：发生过 clamped / flaked 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkgraphiteEvent): GraphiteState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkgraphiteEvent.SetFlake -> onSetFlake(event.f)
            is InkgraphiteEvent.SetCrush -> onSetCrush(event.c)
            InkgraphiteEvent.Reset -> onReset()
        }
    }

    private fun onSetFlake(f: Float): GraphiteState {
        if (stage == InkgraphiteStage.Failed) {
            return reject()
        }
        if (f.isNaN() || f.isInfinite()) {
            fail("鳞片径非有限值：$f")
            return state
        }

        val clamped = f < FLAKE_MIN || f > FLAKE_MAX
        flake = f.coerceIn(FLAKE_MIN, FLAKE_MAX)
        val idempotent = rawFlake != null && rawCrush != null && rawFlake == f && rawCrush == crush
        rawFlake = f
        flakeKnown = true

        recomputeSheen()
        flaked = isFlaked()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkgraphiteMark.CLAMPED
            }
            flaked -> {
                // 剥层归属压力维度：鳞径事件只回读标记，不重复累计 flakedCount。
                degraded = true
                lastMark = InkgraphiteMark.FLAKED
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = InkgraphiteMark.IDEMPOTENT
            }
            else -> lastMark = InkgraphiteMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetCrush(c: Float): GraphiteState {
        if (stage == InkgraphiteStage.Failed) {
            return reject()
        }
        // 判据⑥：未设鳞径时压力上报被拒，快照保持 Empty。
        if (!flakeKnown) {
            return reject()
        }
        if (c.isNaN() || c.isInfinite()) {
            fail("碾压力非有限值：$c")
            return state
        }

        val clamped = c < CRUSH_MIN || c > CRUSH_MAX
        crush = c.coerceIn(CRUSH_MIN, CRUSH_MAX)
        val idempotent = rawFlake != null && rawCrush != null && rawCrush == c && rawFlake == flake
        rawCrush = c

        recomputeSheen()
        flaked = isFlaked()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkgraphiteMark.CLAMPED
            }
            flaked -> {
                degraded = true
                stats = stats.copy(flakedCount = stats.flakedCount + 1)
                lastMark = InkgraphiteMark.FLAKED
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = InkgraphiteMark.IDEMPOTENT
            }
            else -> lastMark = InkgraphiteMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): GraphiteState {
        flake = FLAKE_MIN
        crush = CRUSH_MIN
        flakeKnown = false
        flaked = false
        sheen = 0f
        rawFlake = null
        rawCrush = null
        degraded = false
        stage = InkgraphiteStage.Empty
        reason = null
        lastMark = InkgraphiteMark.PLAIN
        return publish()
    }

    /** 判据③：光泽 = min(1, 鳞径/80×0.4 + 压力/300×0.6)，再钳到 [0, 1]。 */
    private fun recomputeSheen() {
        val flakeTerm = flake / FLAKE_BASE * FLAKE_WEIGHT
        val crushTerm = crush / CRUSH_BASE * CRUSH_WEIGHT
        sheen = min(SHEEN_MAX, (flakeTerm + crushTerm).coerceIn(0f, SHEEN_MAX))
    }

    /** 判据④：钳制后压力严格大于 240 判剥层。 */
    private fun isFlaked(): Boolean {
        return crush > FLAKE_GATE
    }

    private fun refreshStage() {
        if (stage == InkgraphiteStage.Failed) {
            return
        }
        stage = when {
            !flakeKnown -> InkgraphiteStage.Empty
            degraded -> InkgraphiteStage.Degraded
            else -> InkgraphiteStage.Ready
        }
    }

    private fun reject(): GraphiteState {
        lastMark = InkgraphiteMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = InkgraphiteStage.Failed
        lastMark = InkgraphiteMark.INVALID
        // INVALID 收口不计入 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
    }

    private fun publish(): GraphiteState {
        state = GraphiteState(
            spec = GraphiteSpec(flakeMicron = flake, crushForceN = crush),
            sheen = sheen,
            flaked = flaked,
        )
        return state
    }
}
