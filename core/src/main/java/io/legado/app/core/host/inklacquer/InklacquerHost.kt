package io.legado.app.core.host.inklacquer

import io.legado.app.core.host.inklacquer.InklacquerEvent
import io.legado.app.core.host.inklacquer.InklacquerMark
import io.legado.app.core.host.inklacquer.InklacquerStage
import io.legado.app.core.host.inklacquer.InklacquerStats
import io.legado.app.core.host.inklacquer.LacquerSpec
import io.legado.app.core.host.inklacquer.LacquerState

/**
 * 墨漆面状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，面光 / 再磨
 * 公式与钳制回落规则收口在本类，接线侧只能发事件不能就地改状态；适用条件：不
 * 依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① coatCount 钳到 [0,9]，越界计 clamped。
 * - ② polishTurns 钳到 [0,200]，越界计 clamped。
 * - ③ sheen = min(1, 涂层×0.12 + 水磨/200×0.4)，钳到 [0,1]。
 * - ④ coatCount > 0 且 sheen < 0.75 时 polishAgain = true，计 polishAgain。
 * - ⑤ 同一 (coatCount, polishTurns) 幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（有 clamped / polishAgain）/ Empty（未设涂层）/ Failed。
 */
class InklacquerHost {

    private companion object {
        /** 涂层下限（判据①）。 */
        const val COAT_MIN = 0

        /** 涂层上限（判据①）。 */
        const val COAT_MAX = 9

        /** 水磨下限（判据②）。 */
        const val POLISH_MIN = 0

        /** 水磨上限（判据②）。 */
        const val POLISH_MAX = 200

        /** 单涂层面光系数（判据③）。 */
        const val COAT_FACTOR = 0.12f

        /** 水磨折算分母（判据③）。 */
        const val POLISH_DIV = 200f

        /** 水磨权重（判据③）。 */
        const val POLISH_WEIGHT = 0.4f

        /** 面光归一上限（判据③）。 */
        const val SHEEN_MAX = 1f

        /** 再磨判定面光阈值（判据④）。 */
        const val POLISH_AGAIN_THRESHOLD = 0.75f
    }

    /** 当前漆面快照（不可变，外部只读）。 */
    var state: LacquerState = LacquerState(
        spec = LacquerSpec(coatCount = 0, polishTurns = 0),
        sheen = 0f,
        polishAgain = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InklacquerStage = InklacquerStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InklacquerMark = InklacquerMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InklacquerStats = InklacquerStats.Empty
        private set

    /** 涂层是否已设置；未设置落 Empty（判据⑥）。 */
    private var coatSet: Boolean = false

    /** 水磨是否已上报；再磨判定需两维齐套（判据④）。 */
    private var polishSet: Boolean = false

    /** 当前归一后的涂层数。 */
    private var coat: Int = 0

    /** 当前归一后的水磨次数。 */
    private var polish: Int = 0

    /** 当前面光。 */
    private var sheen: Float = 0f

    /** 当前是否需再磨。 */
    private var polishAgain: Boolean = false

    /** 降级置位：发生过 clamped / polishAgain 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InklacquerEvent): LacquerState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InklacquerEvent.SetCoat -> onSetCoat(event.n)
            is InklacquerEvent.SetPolish -> onSetPolish(event.n)
            InklacquerEvent.Reset -> onReset()
        }
    }

    private fun onSetCoat(n: Int): LacquerState {
        if (stage == InklacquerStage.Failed) {
            return reject()
        }

        val clamped = n < COAT_MIN || n > COAT_MAX
        val coatClamped = n.coerceIn(COAT_MIN, COAT_MAX)
        // 判据⑤：本维已设且归一后与当前规格相同才幂等；守卫排在钳制判定之后，
        // 幂等标记不得顶掉 clamped / polishAgain。
        if (coatSet && coat == coatClamped) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InklacquerMark.IDEMPOTENT
            return publish()
        }

        coat = coatClamped
        coatSet = true
        // 判据④：水磨未上报时不据默认零值判再磨；齐套后按 false→true 跃迁落账一次。
        val wasPolish = polishAgain
        recompute()
        val polishNow = polishSet && coat > COAT_MIN && sheen < POLISH_AGAIN_THRESHOLD
        polishAgain = polishNow
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (polishNow) {
            degraded = true
            if (!wasPolish) {
                stats = stats.copy(polishAgainCount = stats.polishAgainCount + 1)
            }
        }
        lastMark = when {
            clamped -> InklacquerMark.CLAMPED
            polishNow -> InklacquerMark.POLISH_AGAIN
            else -> InklacquerMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetPolish(n: Int): LacquerState {
        if (stage == InklacquerStage.Failed) {
            return reject()
        }
        // 判据⑥：未设涂层时水磨动作被拒，快照保持空态。
        if (!coatSet) {
            return reject()
        }

        val clamped = n < POLISH_MIN || n > POLISH_MAX
        val polishClamped = n.coerceIn(POLISH_MIN, POLISH_MAX)
        // 判据⑤：本维已设（polishSet）且归一后规格相同才幂等；缺 polishSet 时
        // 默认零值会把首次水磨 / 再次钳制误判成幂等，吞掉坏账与钳制计数。
        if (polishSet && polish == polishClamped) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InklacquerMark.IDEMPOTENT
            return publish()
        }

        polish = polishClamped
        polishSet = true
        // 判据④：只在 false→true 跃迁时落一次坏账，重复落定事件不重复累计。
        val wasPolish = polishAgain
        recompute()
        val polishNow = coat > COAT_MIN && sheen < POLISH_AGAIN_THRESHOLD
        polishAgain = polishNow
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (polishNow) {
            degraded = true
            if (!wasPolish) {
                stats = stats.copy(polishAgainCount = stats.polishAgainCount + 1)
            }
        }
        lastMark = when {
            clamped -> InklacquerMark.CLAMPED
            polishNow -> InklacquerMark.POLISH_AGAIN
            else -> InklacquerMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 面光 = 涂层×0.12 + 水磨/200×0.4，钳到 [0,1]（判据③）；再磨判定在两个 setter 内按齐套守卫落账（判据④）。 */
    private fun recompute() {
        val coatPart = coat.toFloat() * COAT_FACTOR
        val polishPart = polish.toFloat() / POLISH_DIV * POLISH_WEIGHT
        sheen = (coatPart + polishPart).coerceIn(0f, SHEEN_MAX)
    }

    private fun onReset(): LacquerState {
        coatSet = false
        polishSet = false
        coat = 0
        polish = 0
        sheen = 0f
        polishAgain = false
        degraded = false
        stage = InklacquerStage.Empty
        reason = null
        lastMark = InklacquerMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == InklacquerStage.Failed) {
            return
        }
        stage = when {
            !coatSet -> InklacquerStage.Empty
            degraded -> InklacquerStage.Degraded
            else -> InklacquerStage.Ready
        }
    }

    private fun reject(): LacquerState {
        lastMark = InklacquerMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = InklacquerStage.Failed
        lastMark = InklacquerMark.FAILED_INPUT
        stats = stats.copy(failedCount = stats.failedCount + 1)
    }

    private fun publish(): LacquerState {
        state = LacquerState(
            spec = LacquerSpec(coatCount = coat, polishTurns = polish),
            sheen = sheen,
            polishAgain = polishAgain,
        )
        return state
    }
}
