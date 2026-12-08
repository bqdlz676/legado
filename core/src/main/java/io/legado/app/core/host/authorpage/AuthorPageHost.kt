package io.legado.app.core.host.authorpage

import io.legado.app.core.host.authorpage.AuthorEvent
import io.legado.app.core.host.authorpage.AuthorInfo
import io.legado.app.core.host.authorpage.AuthorMark
import io.legado.app.core.host.authorpage.AuthorPageStats
import io.legado.app.core.host.authorpage.AuthorStage
import io.legado.app.core.host.authorpage.AuthorState
import io.legado.app.core.host.authorpage.BIO_PLACEHOLDER
import io.legado.app.core.host.authorpage.FOLLOW_FOLLOWING
import io.legado.app.core.host.authorpage.FOLLOW_NONE

/**
 * 作者主页迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - followState 只允许 NONE / FOLLOWING，其他回落 NONE，计 invalid；
 * - ToggleFollow 在 NONE 与 FOLLOWING 间切换，计 toggled；
 * - bookCount 与实际 books 数量不一致时以 books.size 为准，计 reconciled；
 * - bio 为 null 用 [BIO_PLACEHOLDER] 占位，计 fallback；
 * - Retry 只在 DataMissing 之后有效，否则 rejected；
 * - Ready / Degraded（有 invalid / reconciled）/ Empty（无作者）/ Failed 显式落态。
 */
class AuthorPageHost {

    /** 当前主页状态（不可变，外部只读）。 */
    var state: AuthorState = AuthorState(info = null, books = emptyList(), loading = false)
        private set

    /** 宿主显式状态。 */
    var stage: AuthorStage = AuthorStage.Empty
        private set

    /** Failed / 拒绝携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: AuthorMark = AuthorMark.PLAIN
        private set

    /** 最近一次可读提示码（无则 null）。 */
    var lastHint: String? = null
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: AuthorPageStats = AuthorPageStats.Empty
        private set

    /** 重试资格：仅在最近一次 DataMissing 后置位，消费一次即清。 */
    private var retryEligible: Boolean = false

    /** 事件入口：装载、缺失、切换关注、重试、复位统一在此分派到私有迁移，外部不直接改内部主页状态，保证关注态与对账口径收口一处。 */
    fun dispatch(event: AuthorEvent): AuthorState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is AuthorEvent.DataReady -> onDataReady(event.info, event.books)
            is AuthorEvent.DataMissing -> onDataMissing(event.reason)
            is AuthorEvent.ToggleFollow -> onToggleFollow()
            is AuthorEvent.Retry -> onRetry()
            is AuthorEvent.Reset -> onReset()
        }
    }

    private fun onDataReady(info: AuthorInfo, books: List<String>): AuthorState {
        val invalid = info.followState != FOLLOW_FOLLOWING && info.followState != FOLLOW_NONE
        val follow = if (info.followState == FOLLOW_FOLLOWING) FOLLOW_FOLLOWING else FOLLOW_NONE
        val reconciled = info.bookCount != books.size
        val bio = info.bio ?: BIO_PLACEHOLDER
        val fallback = info.bio == null
        val normalized = AuthorInfo(
            name = info.name,
            bio = bio,
            bookCount = books.size,
            followState = follow,
        )
        stats = stats.copy(
            invalidCount = stats.invalidCount + if (invalid) 1 else 0,
            reconciledCount = stats.reconciledCount + if (reconciled) 1 else 0,
            fallbackCount = stats.fallbackCount + if (fallback) 1 else 0,
        )
        state = AuthorState(info = normalized, books = books, loading = false)
        retryEligible = false
        reason = null
        lastHint = null
        when {
            invalid || reconciled -> stage = AuthorStage.Degraded
            else -> stage = AuthorStage.Ready
        }
        lastMark = when {
            invalid -> AuthorMark.INVALID
            reconciled -> AuthorMark.RECONCILED
            fallback -> AuthorMark.FALLBACK
            else -> AuthorMark.PLAIN
        }
        return state
    }

    private fun onDataMissing(reason: String): AuthorState {
        retryEligible = true
        lastHint = "DATA_MISSING"
        stage = if (state.info == null) AuthorStage.Empty else AuthorStage.Failed
        this.reason = reason
        state = state.copy(loading = false)
        lastMark = AuthorMark.PLAIN
        return state
    }

    private fun onToggleFollow(): AuthorState {
        val current = state.info
        if (current == null) {
            reject("NO_AUTHOR", "toggle follow without author")
            return state
        }
        val next = if (current.followState == FOLLOW_FOLLOWING) FOLLOW_NONE else FOLLOW_FOLLOWING
        state = state.copy(info = current.copy(followState = next))
        stats = stats.copy(toggledCount = stats.toggledCount + 1)
        lastMark = AuthorMark.TOGGLED
        lastHint = null
        reason = null
        return state
    }

    private fun onRetry(): AuthorState {
        if (!retryEligible) {
            reject("RETRY_NOT_ELIGIBLE", "retry without prior data missing")
            return state
        }
        retryEligible = false
        state = state.copy(loading = true)
        lastMark = AuthorMark.PLAIN
        lastHint = "RETRY"
        reason = null
        return state
    }

    private fun onReset(): AuthorState {
        state = AuthorState(info = null, books = emptyList(), loading = false)
        retryEligible = false
        stage = AuthorStage.Empty
        reason = null
        lastMark = AuthorMark.PLAIN
        lastHint = null
        return state
    }

    private fun reject(hint: String, why: String) {
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        lastMark = AuthorMark.REJECTED
        lastHint = hint
        reason = why
    }
}
