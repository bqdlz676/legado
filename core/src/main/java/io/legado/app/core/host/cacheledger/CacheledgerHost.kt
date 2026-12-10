package io.legado.app.core.host.cacheledger

/** 缓存账状态机（纯 JVM，可单测）；命中率 = 命中/(命中+淘汰) 整数百分比，四舍五入。 */
class CacheledgerHost {

    var state: LedgerState = LedgerState(false, 0, 0, 0)
        private set
    var stage: LedgerStage = LedgerStage.Empty
        private set
    var reason: String = ""
        private set
    var lastMark: LedgerMark = LedgerMark.PLAIN
        private set
    var lastHint: String = ""
        private set
    var stats: LedgerStats = LedgerStats.Empty
        private set

    private var configured: Boolean = false
    private var hasInvalid: Boolean = false

    /** 事件入口：每条事件先计入总数，再按封闭集合分发；统一收口分派，外部不直接改账本计数，命中率与负数口径只此一处。 */
    fun dispatch(event: LedgerEvent): LedgerState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is LedgerEvent.Hit -> onHit(event.chapterNo, event.nowMs)
            is LedgerEvent.Evict -> onEvict(event.chapterNo, event.nowMs)
            is LedgerEvent.Record -> onRecord(event.hits, event.evictions, event.nowMs)
            is LedgerEvent.Fail -> onFail(event.reason)
            LedgerEvent.Reset -> onReset()
        }
    }

    private fun onHit(chapter: Int, nowMs: Long): LedgerState {
        if (chapter < 1) {
            markInvalid("chapter-invalid")
            return state
        }
        val hit = state.hitCount + 1
        configured = true
        state = state.copy(hitCount = hit, hitRate = rate(hit, state.evictCount))
        val sHit = stats.hitCount + 1
        stats = stats.copy(hitCount = sHit, hitRate = rate(sHit, stats.evictCount))
        lastMark = LedgerMark.PLAIN
        lastHint = ""
        refreshStage()
        return state
    }

    private fun onEvict(chapter: Int, nowMs: Long): LedgerState {
        if (chapter < 1) {
            markInvalid("chapter-invalid")
            return state
        }
        val evict = state.evictCount + 1
        configured = true
        state = state.copy(evictCount = evict, hitRate = rate(state.hitCount, evict))
        val sEvict = stats.evictCount + 1
        stats = stats.copy(evictCount = sEvict, hitRate = rate(stats.hitCount, sEvict))
        lastMark = LedgerMark.PLAIN
        lastHint = ""
        refreshStage()
        return state
    }

    private fun onRecord(hits: Int, evictions: Int, nowMs: Long): LedgerState {
        if (hits < 0 || evictions < 0) {
            markInvalid("negative-count")
            return state
        }
        val hit = state.hitCount + hits
        val evict = state.evictCount + evictions
        configured = true
        state = state.copy(hitCount = hit, evictCount = evict, hitRate = rate(hit, evict))
        val sHit = stats.hitCount + hits
        val sEvict = stats.evictCount + evictions
        stats = stats.copy(hitCount = sHit, evictCount = sEvict, hitRate = rate(sHit, sEvict))
        lastMark = LedgerMark.PLAIN
        lastHint = ""
        refreshStage()
        return state
    }

    private fun onFail(reason: String): LedgerState {
        stage = LedgerStage.Failed
        this.reason = reason
        lastMark = LedgerMark.FAILED
        lastHint = "ledger-failed"
        return state
    }

    private fun onReset(): LedgerState {
        state = LedgerState(false, 0, 0, 0)
        configured = false
        hasInvalid = false
        reason = ""
        lastMark = LedgerMark.PLAIN
        lastHint = ""
        stage = LedgerStage.Empty
        return state
    }

    private fun markInvalid(hint: String) {
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
        // T2-a：非法事件已构成一次交互，不得再被空态门控压回 Empty；Degraded 优先于空态。
        configured = true
        hasInvalid = true
        lastMark = LedgerMark.INVALID
        lastHint = hint
        refreshStage()
    }

    private fun rate(hit: Int, evict: Int): Int {
        val total = hit + evict
        if (total == 0) return 0
        return (hit * 100 + total / 2) / total
    }

    private fun refreshStage() {
        if (stage == LedgerStage.Failed) return
        stage = when {
            !configured -> LedgerStage.Empty
            hasInvalid -> LedgerStage.Degraded
            else -> LedgerStage.Ready
        }
    }
}
