package io.legado.app.core.dict

/**
 * 词典查询缓存 LRU 纯函数策略内核：在不可变 [DictCacheSnapshot] 上做写入 / 命中提位 /
 * 超容逐出 / 同键覆盖 / 键归一，收成 [DictCacheState] 五态结论。
 *
 * 为什么存在：查词链路重复回查同一词条时，上层若每次都重查词典，既费请求又晃展示；
 * 本件把「缓存几条、谁最近用过、满了踢谁」这套 LRU 规则收成无平台依赖的纯函数：
 * 同输入两次调用结论逐字段一致；不联网、不读系统时钟、不就地改旧快照，可并发调用。
 *
 * 〔策略口径〕
 * 1. 容量闸：合法区间 [DictCacheLimits.MIN_CAPACITY]..[DictCacheLimits.MAX_CAPACITY]；
 *    容量 0 与越界一律落 [DictCacheState.Rejected]，不静默钳制、不猜默认容量。
 * 2. 键归一：全角数字 / 字母 / 全角空格转半角 → 去首尾空白 → 内部连续空白压一 →
 *    大小写折叠；归一后相同即视为同键（空白、全半角、大小写差异不另立词条）。
 * 3. 命中提位：查询命中既有词条，命中次数累加并提到最近使用位（序位 0）；未命中不改内容与次序。
 * 4. 同键重写：覆盖旧摘要，条数不增，条目同时提到最近使用位；命中次数不累加。
 * 5. 超容逐出：缓存已满再入新词条，按最久未用序逐出一名；被逐键与原因显式留痕，不静默丢。
 * 6. 稳定次序：条目序列按最近使用度排列；同生序并列逐出时按键字典序兜底，禁依赖 hash 序。
 *
 * 〔分工边界〕本件只做缓存决策与留痕；不查词典、不解析释义展开、不持久化缓存（落盘归端口
 * 另单）、不接查词链路与历史栈（ui/dict 侧）。
 */
object DictCachePolicy {

    /**
     * 建初始缓存快照：容量合法返回 [DictCacheState.Empty]（0 条目）；容量非法返回
     * [DictCacheState.Rejected]，不带可用快照。
     *
     * @param capacity 缓存容量（条目数）；合法区间 [DictCacheLimits.MIN_CAPACITY]..[DictCacheLimits.MAX_CAPACITY]
     * @return [DictCacheState.Empty] 或 [DictCacheState.Rejected]
     */
    fun initial(capacity: Int): DictCacheState {
        val offense = validateCapacity(capacity)
        if (offense != null) {
            return reject(offense, snapshot = null)
        }
        val snapshot = DictCacheSnapshot(
            capacity = capacity,
            entries = emptyList(),
            nextSeq = INITIAL_SEQ,
        )
        return DictCacheState.Empty(
            reason = "缓存容量 $capacity 合法，尚无词条条目",
            snapshot = snapshot,
        )
    }

    /**
     * 写入一条词条释义摘要：新键入缓存；同键覆盖旧值不增条数并提到最近位；已满则先按
     * LRU 逐出一名再回填。非法输入（空键 / 超长键 / 容量非法）整案拒绝，不改旧快照。
     *
     * @param snapshot 写入前的缓存快照
     * @param term 词条原始写法；归一后为空 / 超长落 [DictCacheState.Rejected]
     * @param summary 释义摘要文本；长释义裁剪归上层，本件只存摘要串
     * @return [DictCacheState.Populated] / [DictCacheState.Evicted] / [DictCacheState.Rejected]
     */
    fun put(
        snapshot: DictCacheSnapshot,
        term: String,
        summary: String,
    ): DictCacheState {
        val capOffense = validateCapacity(snapshot.capacity)
        if (capOffense != null) return reject(capOffense, snapshot)

        val norm = normalizeKey(term)
        val keyOffense = validateKey(term, norm)
        if (keyOffense != null) return reject(keyOffense, snapshot)

        val events = mutableListOf<DictCacheEvent>()
        val ordered = snapshot.entries.toMutableList()
        val existing = ordered.firstOrNull { it.key == norm }

        // 同键重写：覆盖摘要、保留原命中次数，提到最近使用位；条数不增。
        if (existing != null) {
            ordered.remove(existing)
            val updated = existing.copy(rawTerm = term.trim(), summary = summary)
            ordered.add(0, updated)
            events += DictCacheEvent.Overwritten(norm)
            return populated(
                snapshot = snapshot.copy(entries = ordered.toList()),
                entries = ordered.toList(),
                events = events.toList(),
            )
        }

        // 超容量：先逐出最久未用一名，逐出键与原因显式留痕。
        var evictedKey: String? = null
        var evictReason: String? = null
        if (ordered.size >= snapshot.capacity) {
            val victim = victimOf(ordered)
            ordered.remove(victim)
            evictedKey = victim.key
            evictReason = "LRU 逐出：缓存容量 ${snapshot.capacity} 已满，按最久未用序逐出「${victim.rawTerm}」" +
                "后回填「${term.trim()}」；被逐条目下次查询会再次回填，不报错"
            events += DictCacheEvent.EvictedEntry(victim.key, evictReason)
        }

        val entry = DictCacheEntry(
            key = norm,
            rawTerm = term.trim(),
            summary = summary,
            hitCount = 0,
            insertedAt = snapshot.nextSeq,
        )
        ordered.add(0, entry)
        events += DictCacheEvent.Stored(norm, term.trim())

        val nextSnapshot = snapshot.copy(
            entries = ordered.toList(),
            nextSeq = snapshot.nextSeq + 1,
        )
        val entries = ordered.toList()
        return if (evictedKey != null && evictReason != null) {
            DictCacheState.Evicted(
                evictedKey = evictedKey,
                reason = evictReason,
                entryCount = entries.size,
                capacity = nextSnapshot.capacity,
                entries = entries,
                snapshot = nextSnapshot,
                events = events.toList(),
            )
        } else {
            populated(nextSnapshot, entries, events.toList())
        }
    }

    /**
     * 查询一条词条：命中则累加命中次数并提到最近使用位，落 [DictCacheState.Promoted]；
     * 未命中不改内容与次序，落 [DictCacheState.Populated] 并带 [DictCacheEvent.Miss]。
     * 非法键整案拒绝，不改旧快照。
     *
     * @param snapshot 查询前的缓存快照
     * @param term 待查词条原始写法；归一后为空 / 超长落 [DictCacheState.Rejected]
     * @return [DictCacheState.Promoted] / [DictCacheState.Populated] / [DictCacheState.Rejected]
     */
    fun query(
        snapshot: DictCacheSnapshot,
        term: String,
    ): DictCacheState {
        val capOffense = validateCapacity(snapshot.capacity)
        if (capOffense != null) return reject(capOffense, snapshot)

        val norm = normalizeKey(term)
        val keyOffense = validateKey(term, norm)
        if (keyOffense != null) return reject(keyOffense, snapshot)

        val events = mutableListOf<DictCacheEvent>()
        val ordered = snapshot.entries.toMutableList()
        val existing = ordered.firstOrNull { it.key == norm }

        if (existing == null) {
            events += DictCacheEvent.Miss(norm)
            return populated(snapshot, ordered.toList(), events.toList())
        }

        ordered.remove(existing)
        val promoted = existing.copy(hitCount = existing.hitCount + 1)
        ordered.add(0, promoted)
        events += DictCacheEvent.Promoted(norm, newRank = 0)

        val nextSnapshot = snapshot.copy(entries = ordered.toList())
        val entries = ordered.toList()
        return DictCacheState.Promoted(
            key = norm,
            newRank = 0,
            entryCount = entries.size,
            capacity = nextSnapshot.capacity,
            entries = entries,
            snapshot = nextSnapshot,
            events = events.toList(),
        )
    }

    // ---- 内部实现 ----

    /** 容量校验：合法返回 `null`；非法返回逐条 offense，校验顺序固定便于回源定位。 */
    private fun validateCapacity(capacity: Int): DictCacheOffense? = when {
        capacity == 0 -> DictCacheOffense(
            reason = DictCacheRejectionReason.CapacityZero,
            rawTerm = null,
            detail = "容量为 0，无法容纳任何条目；须上层回传正容量",
        )

        capacity < DictCacheLimits.MIN_CAPACITY || capacity > DictCacheLimits.MAX_CAPACITY ->
            DictCacheOffense(
                reason = DictCacheRejectionReason.CapacityOutOfRange,
                rawTerm = null,
                detail = "容量 $capacity 越界（合法区间 " +
                    "${DictCacheLimits.MIN_CAPACITY}..${DictCacheLimits.MAX_CAPACITY}）；" +
                    "不静默钳制，须上层回传合法容量",
            )

        else -> null
    }

    /** 键校验：归一后为空 / 超长判非法；合法返回 `null`。超长按归一后长度判。 */
    private fun validateKey(raw: String, norm: String): DictCacheOffense? {
        if (norm.isEmpty()) {
            return DictCacheOffense(
                reason = DictCacheRejectionReason.KeyBlank,
                rawTerm = raw,
                detail = "空键：词条归一后为空白，无法定位缓存条目",
            )
        }
        if (norm.length > DictCacheLimits.MAX_KEY_LENGTH) {
            return DictCacheOffense(
                reason = DictCacheRejectionReason.KeyTooLong,
                rawTerm = raw,
                detail = "键超长：归一后 ${norm.length} 字符，超上限 ${DictCacheLimits.MAX_KEY_LENGTH}",
            )
        }
        return null
    }

    /**
     * 词名归一：全角数字 / 字母 / 全角空格转半角 → 去首尾空白 → 内部连续空白压一 →
     * 大小写折叠。归一结果即缓存键；不改写字义、不做繁简 / 异体裁决（那是检索层职责）。
     */
    private fun normalizeKey(raw: String): String {
        val half = buildString(raw.length) {
            raw.forEach { ch -> append(halfWidth(ch) ?: ch) }
        }
        return half.trim().replace(Regex("\\s+"), " ").lowercase()
    }

    /** 全角字符 → 半角：全角空格 U+3000 → 半角空格；全角 ASCII 区减固定偏移；其余原样。 */
    private fun halfWidth(ch: Char): Char? {
        val code = ch.toInt()
        return when (code) {
            0x3000 -> ' '
            in 0xFF10..0xFF19, in 0xFF21..0xFF3A, in 0xFF41..0xFF5A -> Char(code - 0xFEE0)
            else -> null
        }
    }

    /**
     * 逐出对象选取：条目序列尾 = 最久未用；同生序（[DictCacheEntry.insertedAt] 相同）
     * 并列时按键字典序兜底，禁依赖 hash 序。调用处已保证序列非空。
     */
    private fun victimOf(entries: List<DictCacheEntry>): DictCacheEntry {
        val eldestSeq = entries.last().insertedAt
        val sameSeq = entries.filter { it.insertedAt == eldestSeq }
        return sameSeq.minByOrNull { it.key } ?: entries.last()
    }

    /** 组装有缓存态：条数与序列长度一致，容量透传快照。 */
    private fun populated(
        snapshot: DictCacheSnapshot,
        entries: List<DictCacheEntry>,
        events: List<DictCacheEvent>,
    ): DictCacheState.Populated = DictCacheState.Populated(
        entryCount = entries.size,
        capacity = snapshot.capacity,
        entries = entries,
        snapshot = snapshot,
        events = events,
    )

    /** 组装拒绝态：事件清单带逐条 [DictCacheEvent.Rejected]，旧快照原样回传供回查。 */
    private fun reject(
        offense: DictCacheOffense,
        snapshot: DictCacheSnapshot?,
    ): DictCacheState.Rejected = DictCacheState.Rejected(
        reason = offense.detail,
        offense = offense,
        snapshot = snapshot,
        events = listOf(DictCacheEvent.Rejected(offense.reason, offense.rawTerm)),
    )

    /** 初始逻辑时序号；第一条入缓存条目占此序号，逐出不回退。 */
    private const val INITIAL_SEQ: Long = 0L
}
