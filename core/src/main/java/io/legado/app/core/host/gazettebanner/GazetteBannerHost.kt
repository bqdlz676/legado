package io.legado.app.core.host.gazettebanner

import io.legado.app.core.host.gazettebanner.GazetteBannerEvent
import io.legado.app.core.host.gazettebanner.GazetteBannerMark
import io.legado.app.core.host.gazettebanner.GazetteBannerStage
import io.legado.app.core.host.gazettebanner.GazetteBannerStats
import io.legado.app.core.host.gazettebanner.GazetteIssue
import io.legado.app.core.host.gazettebanner.GazetteState

/**
 * 邸报横标状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - ① number < 1 回落 1 计 invalid。
 * - ② headline 超 28 字截断并补「…」计 truncated。
 * - ③ seal 空白用「未钤」兜底计 filled。
 * - ④ marqueeOffset 在 [0,1) 回绕；delta 非有限值被拒计 rejected。
 * - ⑤ AdvanceMarquee 在 issue 为 null 时 noop 计 noop。
 * - ⑥ 四态 Ready / Degraded（有 invalid / truncated / filled）/ Empty（无期号）/ Failed。
 *
 * Host 不取系统时钟、不碰平台类型；本包事件集合内无独立失败入口，Failed 为契约对称预留。
 */
class GazetteBannerHost {

    private companion object {
        /** 标题字数上限（判据②）。 */
        const val HEADLINE_LIMIT = 28

        /** 印鉴空白兜底落款（判据③）。 */
        const val FALLBACK_SEAL = "未钤"
    }

    /** 当前横标快照（不可变，外部只读）。 */
    var state: GazetteState = GazetteState(issue = null, marqueeOffset = 0f)
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: GazetteBannerStage = GazetteBannerStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: GazetteBannerMark = GazetteBannerMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: GazetteBannerStats = GazetteBannerStats.Empty
        private set

    /** 当前期号；未载入为 null。 */
    private var issue: GazetteIssue? = null

    /** 当前跑马灯偏移。 */
    private var marqueeOffset: Float = 0f

    /** 降级置位：发生过 invalid / truncated / filled 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: GazetteBannerEvent): GazetteState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is GazetteBannerEvent.Load -> onLoad(event.issue)
            is GazetteBannerEvent.AdvanceMarquee -> onAdvanceMarquee(event.delta)
            is GazetteBannerEvent.Reset -> onReset()
        }
    }

    private fun onLoad(raw: GazetteIssue): GazetteState {
        if (stage == GazetteBannerStage.Failed) {
            return reject()
        }

        val invalidNumber = raw.number < 1
        val number = if (invalidNumber) 1 else raw.number

        val truncated = raw.headline.length > HEADLINE_LIMIT
        val headline = if (truncated) {
            raw.headline.take(HEADLINE_LIMIT) + "…"
        } else {
            raw.headline
        }

        val blankSeal = raw.seal.isBlank()
        val seal = if (blankSeal) FALLBACK_SEAL else raw.seal

        issue = GazetteIssue(number = number, seal = seal, headline = headline)

        if (invalidNumber) {
            degraded = true
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
        }
        if (truncated) {
            degraded = true
            stats = stats.copy(truncatedCount = stats.truncatedCount + 1)
        }
        if (blankSeal) {
            degraded = true
            stats = stats.copy(filledCount = stats.filledCount + 1)
        }
        lastMark = when {
            invalidNumber -> GazetteBannerMark.INVALID
            truncated -> GazetteBannerMark.TRUNCATED
            blankSeal -> GazetteBannerMark.FILLED
            else -> GazetteBannerMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onAdvanceMarquee(delta: Float): GazetteState {
        if (stage == GazetteBannerStage.Failed) {
            return reject()
        }
        if (issue == null) {
            stats = stats.copy(noopCount = stats.noopCount + 1)
            lastMark = GazetteBannerMark.NOOP
            return publish()
        }
        if (delta.isNaN() || delta.isInfinite()) {
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            lastMark = GazetteBannerMark.REJECTED
            return publish()
        }

        val rawOffset = marqueeOffset + delta
        var wrapped = rawOffset % 1f
        if (wrapped < 0f) {
            wrapped += 1f
        }
        marqueeOffset = wrapped
        lastMark = GazetteBannerMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): GazetteState {
        issue = null
        marqueeOffset = 0f
        degraded = false
        stage = GazetteBannerStage.Empty
        reason = null
        lastMark = GazetteBannerMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == GazetteBannerStage.Failed) {
            return
        }
        stage = when {
            issue == null -> GazetteBannerStage.Empty
            degraded -> GazetteBannerStage.Degraded
            else -> GazetteBannerStage.Ready
        }
    }

    private fun reject(): GazetteState {
        lastMark = GazetteBannerMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun publish(): GazetteState {
        state = GazetteState(issue = issue, marqueeOffset = marqueeOffset)
        return state
    }
}
