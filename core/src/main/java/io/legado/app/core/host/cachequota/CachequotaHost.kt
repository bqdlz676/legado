package io.legado.app.core.host.cachequota

/** 配额切分状态机（纯 JVM，可单测）；先扣下限，余量按 大小×权重 占比切分，尾差顺位补发。 */
class CachequotaHost {

    var state: QuotaState = QuotaState(false, 0, 0, emptyMap())
        private set
    var stage: QuotaStage = QuotaStage.Empty
        private set
    var reason: String = ""
        private set
    var lastMark: QuotaMark = QuotaMark.PLAIN
        private set
    var lastHint: String = ""
        private set
    var stats: QuotaStats = QuotaStats.Empty
        private set

    private var configured: Boolean = false
    private var hasInvalid: Boolean = false
    private var hasClamped: Boolean = false

    /** 事件入口：每条事件先计入总数，再按封闭集合分发；统一收口分派，外部不直接改分配表，下限与占比切分口径只此一处。 */
    fun dispatch(event: QuotaEvent): QuotaState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is QuotaEvent.Register -> onRegister(event.books, event.totalUnits, event.floorUnits, event.nowMs)
            is QuotaEvent.Fail -> onFail(event.reason)
            QuotaEvent.Reset -> onReset()
        }
    }

    private fun onRegister(raw: List<QuotaBook>, total: Int, floor: Int, nowMs: Long): QuotaState {
        if (total < 1) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = QuotaMark.INVALID
            lastHint = "non-positive-total"
            return state
        }
        val valid = mutableListOf<QuotaBook>()
        val seen = mutableSetOf<String>()
        var invalid = 0
        for (book in raw) {
            val legal = book.bookId.isNotBlank() &&
                book.sizeUnits >= 1 &&
                book.weight >= 0 &&
                seen.add(book.bookId)
            if (!legal) {
                invalid += 1
                continue
            }
            valid.add(book)
        }
        if (invalid > 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + invalid)
            hasInvalid = true
        }
        if (valid.isEmpty()) {
            lastMark = QuotaMark.INVALID
            lastHint = "no-valid-book"
            refreshStage()
            return state
        }
        if (total < valid.size) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = QuotaMark.INVALID
            lastHint = "total-below-books"
            return state
        }
        var effectiveFloor = floor
        var clamped = 0
        if (effectiveFloor < 1) { effectiveFloor = 1; clamped += 1 }
        if (valid.size * effectiveFloor > total) {
            effectiveFloor = total / valid.size
            clamped += 1
        }
        if (clamped > 0) {
            stats = stats.copy(clampedCount = stats.clampedCount + clamped)
            hasClamped = true
        }
        val n = valid.size
        val remaining = total - n * effectiveFloor
        val weights = valid.map { it.sizeUnits * it.weight }
        val totalWeight = weights.sum()
        val alloc = LinkedHashMap<String, Int>()
        if (totalWeight == 0) {
            val each = remaining / n
            val tail = remaining % n
            var leftover = tail
            valid.forEach { book ->
                val bonus = if (leftover > 0) { leftover -= 1; 1 } else { 0 }
                alloc[book.bookId] = effectiveFloor + each + bonus
            }
            stats = stats.copy(leftoverUnits = stats.leftoverUnits + tail)
        } else {
            val rawShare = weights.map { remaining * it / totalWeight }
            var leftover = remaining - rawShare.sum()
            val order = weights.indices.sortedByDescending { (remaining * weights[it]) % totalWeight }
            val bonus = IntArray(n)
            var cursor = 0
            while (leftover > 0) {
                bonus[order[cursor]] += 1
                leftover -= 1
                cursor += 1
            }
            valid.forEachIndexed { index, book ->
                alloc[book.bookId] = effectiveFloor + rawShare[index] + bonus[index]
            }
            stats = stats.copy(leftoverUnits = stats.leftoverUnits + (remaining - rawShare.sum()))
        }
        stats = stats.copy(allocatedCount = stats.allocatedCount + n)
        configured = true
        state = QuotaState(true, total, effectiveFloor, alloc)
        lastMark = QuotaMark.PLAIN
        lastHint = ""
        refreshStage()
        return state
    }

    private fun onFail(reason: String): QuotaState {
        stage = QuotaStage.Failed
        this.reason = reason
        lastMark = QuotaMark.FAILED
        lastHint = "quota-failed"
        return state
    }

    private fun onReset(): QuotaState {
        state = QuotaState(false, 0, 0, emptyMap())
        configured = false
        hasInvalid = false
        hasClamped = false
        reason = ""
        lastMark = QuotaMark.PLAIN
        lastHint = ""
        stage = QuotaStage.Empty
        return state
    }

    private fun refreshStage() {
        if (stage == QuotaStage.Failed) return
        stage = when {
            !configured || state.allocations.isEmpty() -> QuotaStage.Empty
            hasInvalid || hasClamped -> QuotaStage.Degraded
            else -> QuotaStage.Ready
        }
    }
}
