package io.legado.app.core.a2.timer2

/**
 * 时间轮内核：分槽落位、到期批量取出、跨轮迁移、空槽跳过。
 *
 * 纯计算：无 IO、无线程、不做调度触发；轮内只维护槽位、轮次与回执，真正的定时
 * 触发与回调归上层接线。实例内可变槽表只服务本对象，不跨实例共享。
 */
class TimerWheel2(requestedSpan: Int) {

    private val span: Int
    private val spanClamped: Boolean
    private val buckets: Array<MutableList<TimerTask2>>
    private var cursor = 0
    private var currentRound = 0L

    init {
        if (requestedSpan <= 0) {
            span = SlotCursor2.FALLBACK_SPAN
            spanClamped = true
        } else {
            span = requestedSpan
            spanClamped = false
        }
        buckets = Array(span) { ArrayList() }
    }

    /** 轮宽形态回执：生效槽数与是否兜底夹回。 */
    fun shape(): WheelShape2 = WheelShape2(span, spanClamped)

    /** 当前游标槽号（只读供对账）。 */
    fun cursor(): Int = cursor

    /** 当前轮次（只读供对账）。 */
    fun currentRound(): Long = currentRound

    /** 在轮任务总数（含待迁移）。 */
    fun pendingCount(): Int = buckets.sumOf { it.size }

    /** 按编号在轮内查找任务（只读对账用；找不到回 null）。 */
    fun inspect(id: Int): TimerTask2? =
        buckets.firstOrNull { bucket -> bucket.any { it.id == id } }
            ?.firstOrNull { it.id == id }

    /**
     * 任务入轮。
     *
     * - 编号 <0 或截止时刻 <0：标 INVALID，不入轮。
     * - 截止早于当前时刻（逾期）：标 ASSUMED，落当前槽、轮次 -1，下次出轮即取。
     * - 其余：按延时取槽；轮次 = 延时 / 轮宽；轮宽兜底时回执标 CLAMPED。
     */
    fun place(id: Int, deadline: Long, now: Long): TimerTask2 {
        if (id < 0 || deadline < 0) {
            return TimerTask2(-1, deadline, -1, -1, WheelMark2.INVALID)
        }
        val delay = deadline - now
        if (delay < 0) {
            val task = TimerTask2(id, deadline, cursor, -1L, WheelMark2.ASSUMED)
            buckets[cursor].add(task)
            return task
        }
        val slot = SlotCursor2.slotOf(delay, span)
        val round = SlotCursor2.roundOf(delay, span)
        val mark = if (spanClamped) WheelMark2.CLAMPED else WheelMark2.PLAIN
        val task = TimerTask2(id, deadline, slot, round, mark)
        buckets[slot].add(task)
        return task
    }

    /**
     * 出当前游标槽：轮次 ≤ 当前轮次的任务到期取出；其余跨轮迁移，轮次减 1 留槽。
     * 空槽记一次跳过并直接推进；出轮后游标推进一格，整轮回绕时轮次 +1。
     */
    fun drain(): Drain2 {
        val bucket = buckets[cursor]
        if (bucket.isEmpty()) {
            advance()
            val mark = if (spanClamped) WheelMark2.CLAMPED else WheelMark2.PLAIN
            return Drain2(emptyList(), emptyList(), 1, currentRound, mark)
        }
        val taken = ArrayList<Int>()
        val migrated = ArrayList<Int>()
        val survivors = ArrayList<TimerTask2>()
        var assumedTaken = false
        for (task in bucket) {
            if (task.round <= currentRound) {
                taken.add(task.id)
                if (task.mark == WheelMark2.ASSUMED) assumedTaken = true
            } else {
                migrated.add(task.id)
                survivors.add(task.copy(round = task.round - 1))
            }
        }
        bucket.clear()
        bucket.addAll(survivors)
        val mark = when {
            spanClamped -> WheelMark2.CLAMPED
            assumedTaken -> WheelMark2.ASSUMED
            else -> WheelMark2.PLAIN
        }
        advance()
        return Drain2(taken, migrated, 0, currentRound, mark)
    }

    /** 游标推进；回绕到 0 时整轮 +1。 */
    private fun advance() {
        val next = SlotCursor2.step(cursor, span)
        if (SlotCursor2.wrapped(cursor, next)) currentRound++
        cursor = next
    }
}
