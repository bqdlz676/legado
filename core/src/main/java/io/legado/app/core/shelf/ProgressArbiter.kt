package io.legado.app.core.shelf

/**
 * 阅读进度多端冲突仲裁器（纯函数，归功能侧 core）。
 *
 * 〔职责〕把两份（或单份）[ProgressSnapshot] 按确定性比较链裁成 [ProgressConflictState]：
 * 时间戳新者胜 → 同刻比章下标 → 同章比章内位置 → 仍并列取来源标识字典序小者；时序 / 位置
 * 倒挂的悬置 [ProgressConflictState.Pending]；坏数据落 [ProgressConflictState.Rejected]。
 *
 * 〔为什么归 core/shelf〕比较规则是零 android / 零 ui 依赖的纯 JVM 规则，与同包
 * [ShelfBatchMachine] 同类，可纯 JVM 单测；不读时钟、不读网络、不持有视图状态，不就地改
 * 入参；持久化落库、同步协议、UI 提示归接线层。
 *
 * 〔确定性承诺〕同一输入两次裁决结果逐位一致；无 IO、无 clock、无随机、无可变全局；交换
 * 双候选入参，终态（胜者 / 待裁理由 / 拒绝原因）一致，仅 [ProgressConflictState.Pending]
 * 的左右槽位保留原始入参顺序以便回源核对。
 *
 * 〔比较链口径〕
 * 1. 时间戳不同：新者胜（规格 `docs/落文-规格切片/落文-原文-03-阅读进度云同步.md:22`：
 *    「最后修改时间戳，晚的覆盖早的」）。
 * 2. 时间戳相同：章下标大者胜；下标相同：章内位置大者胜；仍相同：来源标识字典序小者胜。
 * 3. 悬置（不静默取舍）：更新者回到更早章节；或落后者时间戳落后超
 *    [ProgressConflictThresholds.TIMESTAMP_DRIFT_THRESHOLD_MS] 且位置明显更靠后
 *    （跨章更靠后，或同章位置差达 [ProgressConflictThresholds.FAR_AHEAD_POSITION_DELTA]）。
 * 4. 拒绝：时间戳非正、章下标非法、章内位置越界、来源标识空白；分支原因码见 [RejectReason]。
 */
object ProgressArbiter {

    /** 首帧状态：无候选可裁。 */
    fun initial(): ProgressConflictState = ProgressConflictState.NoConflict

    /**
     * 状态迁移主入口：当前状态 + 事件 + 章长表 → 下一状态（纯函数，不改写入参）。
     *
     * @param chapterLengths 各章字符长度表，下标即章下标；null 表示章长未知，只拦负位置，
     *        不判章长越界；条目为该章字符码元数。
     */
    fun reduce(
        state: ProgressConflictState,
        event: ProgressConflictEvent,
        chapterLengths: List<Long>? = null,
    ): ProgressConflictState = when (event) {
        is ProgressConflictEvent.Offer -> arbitrate(event.snapshot, null, chapterLengths)
        is ProgressConflictEvent.Compare -> arbitrate(event.a, event.b, chapterLengths)
        ProgressConflictEvent.Clear -> ProgressConflictState.NoConflict
    }

    /**
     * 双候选（或单候选）裁决主入口。
     *
     * @param a 第一份候选；null 表示本端无进度。
     * @param b 第二份候选；null 表示对端无进度；两侧皆 null 落 [ProgressConflictState.NoConflict]。
     * @param chapterLengths 各章字符长度表；口径见 [reduce]。
     */
    fun arbitrate(
        a: ProgressSnapshot?,
        b: ProgressSnapshot?,
        chapterLengths: List<Long>? = null,
    ): ProgressConflictState {
        if (a == null && b == null) {
            return ProgressConflictState.NoConflict
        }
        if (b == null) {
            return adoptSingle(a!!, chapterLengths)
        }
        if (a == null) {
            return adoptSingle(b, chapterLengths)
        }

        validate(a, chapterLengths)?.let { return it }
        validate(b, chapterLengths)?.let { return it }

        if (a == b) {
            return ProgressConflictState.Adopted(a, AdoptReason.IDENTICAL_DUPLICATE)
        }
        return comparePair(a, b)
    }

    /** 单候选入口：校验通过即采纳；坏数据拒绝。 */
    private fun adoptSingle(
        snapshot: ProgressSnapshot,
        chapterLengths: List<Long>?,
    ): ProgressConflictState {
        validate(snapshot, chapterLengths)?.let { return it }
        return ProgressConflictState.Adopted(snapshot, AdoptReason.SINGLE_CANDIDATE)
    }

    /** 逐字段校验：来源 → 时间戳 → 章下标 → 位置；命中即返回拒绝态，不进比较链。 */
    private fun validate(
        snapshot: ProgressSnapshot,
        chapterLengths: List<Long>?,
    ): ProgressConflictState.Rejected? {
        if (snapshot.source.isBlank()) {
            return ProgressConflictState.Rejected(
                reason = RejectReason.SOURCE_UNKNOWN,
                detail = "来源端标识为空白：无法区分两端，不参与仲裁",
                snapshot = snapshot,
            )
        }
        if (snapshot.timestamp <= 0L) {
            return ProgressConflictState.Rejected(
                reason = RejectReason.TIMESTAMP_INVALID,
                detail = "时间戳 ${snapshot.timestamp} 非正：epoch 毫秒必须 > 0（零视为未取到时钟）",
                snapshot = snapshot,
            )
        }
        if (snapshot.chapterIndex < 0) {
            return ProgressConflictState.Rejected(
                reason = RejectReason.CHAPTER_INDEX_INVALID,
                detail = "章下标 ${snapshot.chapterIndex} 为负：章下标必须 ≥ 0",
                snapshot = snapshot,
            )
        }
        if (chapterLengths != null && snapshot.chapterIndex >= chapterLengths.size) {
            return ProgressConflictState.Rejected(
                reason = RejectReason.CHAPTER_INDEX_INVALID,
                detail = "章下标 ${snapshot.chapterIndex} 越界：共 ${chapterLengths.size} 章，合法区间 0..${chapterLengths.lastIndex}",
                snapshot = snapshot,
            )
        }
        val length = chapterLengths?.getOrNull(snapshot.chapterIndex)
        if (snapshot.position < 0L) {
            return ProgressConflictState.Rejected(
                reason = RejectReason.POSITION_OUT_OF_BOUNDS,
                detail = "章内位置 ${snapshot.position} 为负：偏移必须 ≥ 0",
                snapshot = snapshot,
            )
        }
        if (length != null && snapshot.position >= length) {
            return ProgressConflictState.Rejected(
                reason = RejectReason.POSITION_OUT_OF_BOUNDS,
                detail = "章内位置 ${snapshot.position} ≥ 第 ${snapshot.chapterIndex} 章长度 $length：越界",
                snapshot = snapshot,
            )
        }
        return null
    }

    /**
     * 双候选比较链：先按时间戳分边，再查悬置，最后落胜者；同刻走平局链式裁决。
     * 入参顺序原样保留到 [ProgressConflictState.Pending] 槽位。
     */
    private fun comparePair(x: ProgressSnapshot, y: ProgressSnapshot): ProgressConflictState {
        val newer: ProgressSnapshot
        val older: ProgressSnapshot
        when {
            x.timestamp > y.timestamp -> {
                newer = x
                older = y
            }
            y.timestamp > x.timestamp -> {
                newer = y
                older = x
            }
            else -> return tieBreak(x, y)
        }

        // 回退：时间戳更新的一份反而回到更早章节，悬置待裁，不静默采纳新端。
        if (newer.chapterIndex < older.chapterIndex) {
            return ProgressConflictState.Pending(x, y, PendingReason.ROLLBACK_EARLIER_CHAPTER)
        }

        val lag = newer.timestamp - older.timestamp
        // 落后超漂移容差、且落后方位置明显更靠后：时钟与位置倒挂，悬置待裁。
        if (lag > ProgressConflictThresholds.TIMESTAMP_DRIFT_THRESHOLD_MS && isFarther(older, newer)) {
            return ProgressConflictState.Pending(x, y, PendingReason.STALE_BUT_FARTHER)
        }

        return ProgressConflictState.Adopted(newer, AdoptReason.NEWER_TIMESTAMP)
    }

    /**
     * 同刻平局链：章下标大者胜 → 同章位置大者胜 → 仍并列取来源字典序小者。
     * 字典序比较由 [String.compareTo] 给出，纯字典序、确定性，禁随机。
     */
    private fun tieBreak(x: ProgressSnapshot, y: ProgressSnapshot): ProgressConflictState {
        when {
            x.chapterIndex > y.chapterIndex ->
                return ProgressConflictState.Adopted(x, AdoptReason.LARGER_CHAPTER)
            y.chapterIndex > x.chapterIndex ->
                return ProgressConflictState.Adopted(y, AdoptReason.LARGER_CHAPTER)
        }
        when {
            x.position > y.position ->
                return ProgressConflictState.Adopted(x, AdoptReason.LARGER_POSITION)
            y.position > x.position ->
                return ProgressConflictState.Adopted(y, AdoptReason.LARGER_POSITION)
        }
        val winner = if (x.source <= y.source) x else y
        return ProgressConflictState.Adopted(winner, AdoptReason.SOURCE_LEXICOGRAPHIC)
    }

    /**
     * 位置是否明显更靠后：跨章更靠后即算；同章须位置差达到
     * [ProgressConflictThresholds.FAR_AHEAD_POSITION_DELTA]。
     */
    private fun isFarther(candidate: ProgressSnapshot, reference: ProgressSnapshot): Boolean {
        if (candidate.chapterIndex > reference.chapterIndex) return true
        if (candidate.chapterIndex == reference.chapterIndex &&
            candidate.position - reference.position >=
                ProgressConflictThresholds.FAR_AHEAD_POSITION_DELTA
        ) {
            return true
        }
        return false
    }
}
