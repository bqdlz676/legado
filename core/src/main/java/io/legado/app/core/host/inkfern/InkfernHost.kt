package io.legado.app.core.host.inkfern

import io.legado.app.core.host.inkfern.FernSpec
import io.legado.app.core.host.inkfern.FernState
import io.legado.app.core.host.inkfern.InkfernEvent
import io.legado.app.core.host.inkfern.InkfernMark
import io.legado.app.core.host.inkfern.InkfernStage
import io.legado.app.core.host.inkfern.InkfernStats

/**
 * 墨蕨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，羽片数 / 墨绿浓淡钳制
 * 与团蹙判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① frondCount 钳到 [3, 15]，越界计 clamped。
 * - ② inkDepth 钳到 [0, 1]，越界计 clamped。
 * - ③ spread = min(1, 羽片数/15 × 0.6 + (1 − 墨绿浓淡) × 0.4)，钳到 [0, 1]。
 * - ④ spread < 0.3 时 curled=true，计 curled。
 * - ⑤ 同羽片同浓淡重复提交幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（clamped / curled）/ Empty（未设羽片）/ Failed。
 */
class InkfernHost {

    private companion object {
        /** 羽片数下限（判据①）。 */
        const val FROND_MIN = 3

        /** 羽片数上限（判据①）。 */
        const val FROND_MAX = 15

        /** 墨绿浓淡下限（判据②）。 */
        const val DEPTH_MIN = 0f

        /** 墨绿浓淡上限（判据②）。 */
        const val DEPTH_MAX = 1f

        /** 团蹙舒展度阈值（判据④）：严格小于才团蹙。 */
        const val CURL_SPREAD = 0.3f
    }

    /** 当前墨蕨快照（不可变，外部只读）。 */
    var state: FernState = FernState(
        spec = FernSpec(frondCount = FROND_MIN, inkDepth = DEPTH_MIN),
        spread = 0f,
        curled = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkfernStage = InkfernStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkfernMark = InkfernMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkfernStats = InkfernStats.Empty
        private set

    /** 羽片是否已设置；未设置落 Empty（判据⑥）。 */
    private var hasFronds: Boolean = false

    /** 当前羽片数（钳制后）。 */
    private var fronds: Int = FROND_MIN

    /** 当前墨绿浓淡（钳制后）。 */
    private var depth: Float = DEPTH_MIN

    /** 上一条原始羽片数；用于判据⑤幂等比对。 */
    private var lastRawFronds: Int? = null

    /** 上一条原始墨绿浓淡；用于判据⑤幂等比对。 */
    private var lastRawDepth: Float? = null

    /** 当前团蹙标记（快照回读）。 */
    private var curled: Boolean = false

    /** 上一帧团蹙状态：用于 false→true 边沿触发，避免同一记录被两个 setter 重复计次。 */
    private var wasCurled: Boolean = false

    /** 降级置位：发生过 clamped / curled 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkfernEvent): FernState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkfernEvent.SetFronds -> onSetFronds(event.n)
            is InkfernEvent.SetDepth -> onSetDepth(event.d)
            InkfernEvent.Reset -> onReset()
        }
    }

    private fun onSetFronds(n: Int): FernState {
        if (stage == InkfernStage.Failed) {
            return reject()
        }

        val clamped = n < FROND_MIN || n > FROND_MAX
        fronds = n.coerceIn(FROND_MIN, FROND_MAX)
        hasFronds = true
        val idempotent = lastRawFronds != null && lastRawDepth != null &&
            lastRawFronds == n && lastRawDepth == depth
        lastRawFronds = n
        lastRawDepth = depth

        refreshCurled()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkfernMark.CLAMPED
            }
            curled -> lastMark = InkfernMark.CURLED
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = InkfernMark.IDEMPOTENT
            }
            else -> lastMark = InkfernMark.PLAIN
        }
        if (!idempotent) {
            stats = stats.copy(successCount = stats.successCount + 1)
        }
        refreshStage()
        return publish()
    }

    private fun onSetDepth(d: Float): FernState {
        if (stage == InkfernStage.Failed) {
            return reject()
        }
        // 判据⑥：未设羽片时浓淡动作被拒，快照保持空态。
        if (!hasFronds) {
            return reject()
        }
        if (!d.isFinite()) {
            return fail("墨绿浓淡非有限值：$d")
        }

        val clamped = d < DEPTH_MIN || d > DEPTH_MAX
        depth = d.coerceIn(DEPTH_MIN, DEPTH_MAX)
        val idempotent = lastRawFronds != null && lastRawDepth != null &&
            lastRawFronds == fronds && lastRawDepth == d
        lastRawFronds = fronds
        lastRawDepth = d

        refreshCurled()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkfernMark.CLAMPED
            }
            curled -> lastMark = InkfernMark.CURLED
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = InkfernMark.IDEMPOTENT
            }
            else -> lastMark = InkfernMark.PLAIN
        }
        if (!idempotent) {
            stats = stats.copy(successCount = stats.successCount + 1)
        }
        refreshStage()
        return publish()
    }

    private fun onReset(): FernState {
        fronds = FROND_MIN
        depth = DEPTH_MIN
        hasFronds = false
        curled = false
        wasCurled = false
        lastRawFronds = null
        lastRawDepth = null
        degraded = false
        stage = InkfernStage.Empty
        reason = null
        lastMark = InkfernMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == InkfernStage.Failed) {
            return
        }
        stage = when {
            !hasFronds -> InkfernStage.Empty
            degraded -> InkfernStage.Degraded
            else -> InkfernStage.Ready
        }
    }

    private fun reject(): FernState {
        lastMark = InkfernMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(message: String): FernState {
        stage = InkfernStage.Failed
        reason = message
        lastMark = InkfernMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun publish(): FernState {
        if (!hasFronds) {
            state = FernState(
                spec = FernSpec(frondCount = FROND_MIN, inkDepth = DEPTH_MIN),
                spread = 0f,
                curled = false,
            )
            return state
        }
        val spread = computeSpread()
        state = FernState(
            spec = FernSpec(frondCount = fronds, inkDepth = depth),
            spread = spread,
            curled = curled,
        )
        return state
    }

    /** 舒展度 = 羽片数/15 × 0.6 + (1 − 墨绿浓淡) × 0.4，钳到 [0, 1]（判据③）。 */
    private fun computeSpread(): Float {
        val raw = fronds / FROND_MAX.toFloat() * 0.6f + (1f - depth) * 0.4f
        return raw.coerceIn(0f, 1f)
    }

    /** 舒展度 < 0.3 即团蹙（判据④）。 */
    private fun curledNow(): Boolean = computeSpread() < CURL_SPREAD

    /** 合取从属标记：只在 false→true 边沿累计，两个 setter 共用本段判定，同一条记录不双计。 */
    private fun refreshCurled() {
        val next = curledNow()
        if (next && !wasCurled) {
            degraded = true
            stats = stats.copy(curledCount = stats.curledCount + 1)
        }
        wasCurled = next
        curled = next
    }
}
