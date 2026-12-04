package io.legado.app.core.text.layout.readpos

/**
 * 记账回执：一次 [Ledger.record] 写入的归宿与淘汰情况。
 *
 * @property ledger 记账后的台账；非法输入时原样返回，null 输入返空台账。
 * @property appended 新 bookKey 追加入册。
 * @property replaced 同 bookKey 旧条目被新位置顶替。
 * @property evictedSlots 本次被淘汰出局的槽（超上限按 stampMs 最小者先踢）。
 * @property invalid 台账为 null 或槽非法：未写入任何条目。
 */
data class RecordResult(
    val ledger: Ledger,
    val appended: Boolean,
    val replaced: Boolean,
    val evictedSlots: List<Slot>,
    val invalid: Boolean,
)

/**
 * 上次读到位置台账：一本书只记一条「上次读到」，按 bookKey 归属。
 *
 * 为什么一本书只留一条：同书多留历史会让台账随翻页无界增长；新位置覆盖旧位置，
 * 相同时间戳取后写入者（本次调用即后写入）。条目数超上限时淘汰 stampMs 最小者，
 * 淘汰必须可数（[RecordResult.evictedSlots] 回带、统计层单独计数），不许静默丢进度。
 */
class Ledger private constructor(entries: List<Slot>) {

    private val _entries: MutableList<Slot> = entries.toMutableList()

    /** 当前在册槽，按入册顺序。 */
    val entries: List<Slot> get() = _entries.toList()

    /** 台账条目数。 */
    val size: Int get() = _entries.size

    /** 按书号取槽；未入册返 null。 */
    fun slotFor(bookKey: String): Slot? = _entries.firstOrNull { it.bookKey == bookKey }

    companion object {
        /** 空台账。 */
        val EMPTY: Ledger = Ledger(emptyList())

        /** 默认在册上限：超出后淘汰最旧（stampMs 最小）的槽。 */
        const val DEFAULT_CAP: Int = 200

        /**
         * 记一条阅读位置。
         *
         * @param ledger 既有台账；null 判非法返空台账。
         * @param slot 待记槽；[Slot.invalid] 判非法跳过。
         * @param cap 在册上限；≤0 回落 [DEFAULT_CAP]。
         * @param stats 可选统计记账；传入则回带各次归宿与淘汰计数。
         */
        fun record(
            ledger: Ledger?,
            slot: Slot,
            cap: Int = DEFAULT_CAP,
            stats: ReadPosStats? = null,
        ): RecordResult {
            if (ledger == null) {
                stats?.recordInvalid()
                return RecordResult(
                    ledger = EMPTY,
                    appended = false,
                    replaced = false,
                    evictedSlots = emptyList(),
                    invalid = true,
                )
            }
            if (slot.invalid) {
                stats?.recordInvalid()
                return RecordResult(
                    ledger = ledger,
                    appended = false,
                    replaced = false,
                    evictedSlots = emptyList(),
                    invalid = true,
                )
            }

            val effectiveCap = if (cap > 0) cap else DEFAULT_CAP
            val next = ledger._entries.toMutableList()
            val existingIndex = next.indexOfFirst { it.bookKey == slot.bookKey }

            var appended = false
            var replaced = false
            if (existingIndex >= 0) {
                // 同书只留一条：后写入者顶替；同时间戳亦以后写入为准。
                next[existingIndex] = slot
                replaced = true
            } else {
                next += slot
                appended = true
            }

            val evicted = mutableListOf<Slot>()
            while (next.size > effectiveCap) {
                // stampMs 最小者先淘汰；同时间戳按 bookKey 字典序兜底，保证结果确定可复现。
                val victimIndex = next.indices.minWithOrNull(
                    compareBy({ next[it].stampMs }, { next[it].bookKey })
                ) ?: break
                evicted += next.removeAt(victimIndex)
            }

            stats?.let {
                if (appended) it.recordAppended()
                if (replaced) it.recordReplaced()
                it.recordSlot(slot)
                evicted.forEach { evictedSlot -> it.recordEvicted(evictedSlot.bookKey) }
                it.sampleEntries(next.size)
            }

            return RecordResult(
                ledger = Ledger(next),
                appended = appended,
                replaced = replaced,
                evictedSlots = evicted,
                invalid = false,
            )
        }
    }
}
