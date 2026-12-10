package io.legado.app.core.host.readinggazebo

import io.legado.app.core.host.readinggazebo.GazeboSpec
import io.legado.app.core.host.readinggazebo.GazeboState
import io.legado.app.core.host.readinggazebo.ReadinggazeboEvent
import io.legado.app.core.host.readinggazebo.ReadinggazeboMark
import io.legado.app.core.host.readinggazebo.ReadinggazeboStage
import io.legado.app.core.host.readinggazebo.ReadinggazeboStats

/**
 * 阅读凉亭状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，亭宽 / 柱距钳制、
 * 通透度折算与穿风判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① pavilionDp 钳到 [300, 1200]，越界计 clamped。
 * - ② postSpacingDp 钳到 [120, 600]，越界计 clamped。
 * - ③ openness = (pavilionDp - postSpacingDp)/pavilionDp，钳到 [0, 1]，负数钳 0。
 * - ④ openness > 0.6 时 drafty=true，计 drafty。
 * - ⑤ 同 pavilion+post 幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / drafty）/ Empty（未设亭宽）/ Failed。
 */
class ReadinggazeboHost {

    private companion object {
        /** 亭宽下限（判据①）。 */
        const val PAVILION_MIN = 300f

        /** 亭宽上限（判据①）。 */
        const val PAVILION_MAX = 1200f

        /** 柱距下限（判据②）。 */
        const val POST_MIN = 120f

        /** 柱距上限（判据②）。 */
        const val POST_MAX = 600f

        /** 穿风阈值：通透度严格大于该值判穿风（判据④）。 */
        const val DRAFTY_THRESHOLD = 0.6f
    }

    /** 当前凉亭快照（不可变，外部只读）。 */
    var state: GazeboState = GazeboState(
        spec = GazeboSpec(pavilionDp = 0f, postSpacingDp = 0f),
        openness = 0f,
        drafty = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadinggazeboStage = ReadinggazeboStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadinggazeboMark = ReadinggazeboMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadinggazeboStats = ReadinggazeboStats.Empty
        private set

    /** 当前亭宽（已钳制）。 */
    private var pavilionDp: Float = 0f

    /** 当前柱距（已钳制）。 */
    private var postSpacingDp: Float = 0f

    /** 是否已设亭宽（判据⑥ Empty 口径）。 */
    private var pavilionKnown: Boolean = false

    /** 是否已设柱距；未设前穿风标记不按默认 0 误判（次维齐套守卫）。 */
    private var postKnown: Boolean = false

    /** 当前通透度（快照回读）。 */
    private var openness: Float = 0f

    /** 当前穿风标记（快照回读）。 */
    private var drafty: Boolean = false

    /** 上一条原始亭宽；用于判据⑤幂等比对。 */
    private var rawPavilion: Float? = null

    /** 上一条原始柱距；用于判据⑤幂等比对。 */
    private var rawPost: Float? = null

    /** 降级置位：发生过 clamped / drafty 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadinggazeboEvent): GazeboState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadinggazeboEvent.SetPavilion -> onSetPavilion(event.w)
            is ReadinggazeboEvent.SetPost -> onSetPost(event.d)
            ReadinggazeboEvent.Reset -> onReset()
        }
    }

    private fun onSetPavilion(w: Float): GazeboState {
        if (stage == ReadinggazeboStage.Failed) {
            return reject()
        }
        if (w.isNaN() || w.isInfinite()) {
            fail("亭宽非有限值：$w")
            return state
        }
        pavilionKnown = true

        // 判据⑤：连续同亭宽同柱距幂等，早退不改状态，避免重复累加穿风 / 钳制计数。
        val idempotent = rawPavilion != null && rawPavilion == w && rawPost != null && rawPost == postSpacingDp
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadinggazeboMark.IDEMPOTENT
            return publish()
        }

        val clamped = w < PAVILION_MIN || w > PAVILION_MAX
        pavilionDp = w.coerceIn(PAVILION_MIN, PAVILION_MAX)
        rawPavilion = w
        rawPost = postSpacingDp

        recomputeOpenness()
        // 判据④：柱距维未上报时不按默认零值复合误判穿风；齐套后按 false→true 跃迁落账一次。
        val wasDrafty = drafty
        val draftyNow = postKnown && openness > DRAFTY_THRESHOLD
        drafty = draftyNow
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadinggazeboMark.CLAMPED
            }
            draftyNow -> {
                degraded = true
                if (!wasDrafty) {
                    stats = stats.copy(draftyCount = stats.draftyCount + 1)
                }
                lastMark = ReadinggazeboMark.DRAFTY
            }
            else -> lastMark = ReadinggazeboMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetPost(d: Float): GazeboState {
        if (stage == ReadinggazeboStage.Failed) {
            return reject()
        }
        // 判据⑥：未设亭宽时柱距上报被拒，快照保持 Empty。
        if (!pavilionKnown) {
            return reject()
        }
        if (d.isNaN() || d.isInfinite()) {
            fail("柱距非有限值：$d")
            return state
        }

        // 判据⑤：连续同柱距同亭宽幂等，早退不改状态。
        val idempotent = rawPost != null && rawPost == d && rawPavilion != null && rawPavilion == pavilionDp
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadinggazeboMark.IDEMPOTENT
            return publish()
        }

        val clamped = d < POST_MIN || d > POST_MAX
        postSpacingDp = d.coerceIn(POST_MIN, POST_MAX)
        postKnown = true
        rawPost = d

        recomputeOpenness()
        val wasDrafty = drafty
        val draftyNow = openness > DRAFTY_THRESHOLD
        drafty = draftyNow
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadinggazeboMark.CLAMPED
            }
            draftyNow -> {
                degraded = true
                if (!wasDrafty) {
                    stats = stats.copy(draftyCount = stats.draftyCount + 1)
                }
                lastMark = ReadinggazeboMark.DRAFTY
            }
            else -> lastMark = ReadinggazeboMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): GazeboState {
        pavilionDp = 0f
        postSpacingDp = 0f
        pavilionKnown = false
        postKnown = false
        openness = 0f
        drafty = false
        rawPavilion = null
        rawPost = null
        degraded = false
        stage = ReadinggazeboStage.Empty
        reason = null
        lastMark = ReadinggazeboMark.PLAIN
        return publish()
    }

    /** 判据③：openness = (亭宽 − 柱距)/亭宽，钳到 [0, 1]，负数钳 0；亭宽钳后 ≥300，不除零。 */
    private fun recomputeOpenness() {
        val rawOpenness = (pavilionDp - postSpacingDp) / pavilionDp
        openness = rawOpenness.coerceIn(0f, 1f)
    }

    private fun refreshStage() {
        if (stage == ReadinggazeboStage.Failed) {
            return
        }
        stage = when {
            !pavilionKnown -> ReadinggazeboStage.Empty
            degraded -> ReadinggazeboStage.Degraded
            else -> ReadinggazeboStage.Ready
        }
    }

    private fun reject(): GazeboState {
        lastMark = ReadinggazeboMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ReadinggazeboStage.Failed
        lastMark = ReadinggazeboMark.INVALID
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
    }

    private fun publish(): GazeboState {
        state = GazeboState(
            spec = GazeboSpec(pavilionDp = pavilionDp, postSpacingDp = postSpacingDp),
            openness = openness,
            drafty = drafty,
        )
        return state
    }
}
