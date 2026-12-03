package io.legado.app.core.index

import io.legado.app.core.index.PolyphoneState.InitialCandidate
import io.legado.app.core.index.PolyphoneState.PendingReason
import io.legado.app.core.index.PolyphoneState.PolyphoneEvent
import io.legado.app.core.index.PolyphoneState.PolyphoneResult
import io.legado.app.core.index.PolyphoneState.RejectReason

/**
 * 多音字首字母消歧纯函数内核（纯 JVM，零平台依赖，可纯 JVM 单测）。
 *
 * 为什么归 core：词条、候选与读音表都是接线层注入的不可变入参；「词条空白 / 超长 / 候选集空 /
 * 候选超上限 / 首字母非单字母 / 读音表唯一命中定首字母 / 无表或无解进待定 / 命中多值拒绝」
 * 都是封闭规则判定。本件不查字典、不读时钟、不读写存储、不起线程，不 import
 * `android.*` / `androidx.*` / `io.legado.app.ui.*`（纯度闸
 * `data_scripts/check-core-purity.py` 机械判红）。
 *
 * 〔闸门顺序，固定不变〕
 * 1. 词条空白闸：归一后为空 → [PolyphoneResult.Rejected]（[RejectReason.EMPTY_ENTRY]）。
 * 2. 词条超长闸：归一后长度超 [PolyphoneState.MAX_ENTRY_LENGTH] → [RejectReason.ENTRY_TOO_LONG]。
 * 3. 候选集空闸：候选表为空 → [RejectReason.EMPTY_CANDIDATES]。
 * 4. 候选上限闸：候选条数超 [PolyphoneState.MAX_CANDIDATES] → [RejectReason.OVER_CANDIDATE_LIMIT]。
 * 5. 首字母校验闸：任一候选首字母归一后非单一 A–Z 字母 → [RejectReason.INVALID_LETTER]。
 * 6. 读音表闸：查无记录（含空读音清单）→ [PendingReason.TABLE_MISS] 待定；命中多值 →
 *    [RejectReason.MULTI_TABLE_HITS] 拒绝；唯一读音落到唯一候选 → 已消歧；落不到唯一候选 →
 *    [PendingReason.UNRESOLVED] 待定。
 *
 * 〔纯函数约束〕不就地改动入参表与入参候选；同输入两次调用结论逐字段一致（幂等）；
 * 不抛运行时异常，非法输入一律落封闭 [PolyphoneResult] 分支；输出顺序只依赖确定性比较键，
 * 不依赖 hash 序。
 */
object PolyphoneDispatcher {

    /**
     * 对单个词条的一批首字母候选做读音消歧，返回已消歧 / 待定 / 拒绝三态之一。
     *
     * @param entry 词条原文；归一（首尾裁空白）后为空、超长均拒绝。
     * @param candidates 候选清单；每项携带首字母、读音、来源；空集、超上限、首字母非法均拒绝。
     * @param readingTable 接线层注入的词条读音表：归一词条 → 读音清单；本件只读不改。
     * @return 封闭 [PolyphoneResult]；待定态必带候选清单，拒绝态必带原因码与说明。
     */
    fun dispatch(
        entry: String,
        candidates: List<InitialCandidate>,
        readingTable: Map<String, List<String>>,
    ): PolyphoneResult {
        val events = mutableListOf<PolyphoneEvent>()
        val normalizedEntry = entry.trim()

        // 闸一：词条空白 → 拒绝。
        if (normalizedEntry.isEmpty()) {
            events += PolyphoneEvent.EntryBlank(entry)
            return PolyphoneResult.Rejected(
                reason = RejectReason.EMPTY_ENTRY,
                message = "词条为空，无任何可消歧的词条身份",
                rawEntry = entry,
                candidates = candidates.toList(),
                events = events.toList(),
            )
        }

        // 闸二：词条超长 → 拒绝。
        if (normalizedEntry.length > PolyphoneState.MAX_ENTRY_LENGTH) {
            events += PolyphoneEvent.EntryTooLong(entry, normalizedEntry.length, PolyphoneState.MAX_ENTRY_LENGTH)
            return PolyphoneResult.Rejected(
                reason = RejectReason.ENTRY_TOO_LONG,
                message = "词条长度 ${normalizedEntry.length} 超上限 ${PolyphoneState.MAX_ENTRY_LENGTH}",
                rawEntry = entry,
                candidates = candidates.toList(),
                events = events.toList(),
            )
        }

        // 闸三：候选集为空 → 拒绝。
        if (candidates.isEmpty()) {
            events += PolyphoneEvent.CandidatesEmpty(normalizedEntry)
            return PolyphoneResult.Rejected(
                reason = RejectReason.EMPTY_CANDIDATES,
                message = "候选集为空，无首字母候选可列入待定或裁决",
                rawEntry = entry,
                candidates = emptyList(),
                events = events.toList(),
            )
        }

        // 闸四：候选条数超上限 → 拒绝，不静默截断。
        if (candidates.size > PolyphoneState.MAX_CANDIDATES) {
            events += PolyphoneEvent.OverCandidateLimit(candidates.size, PolyphoneState.MAX_CANDIDATES)
            return PolyphoneResult.Rejected(
                reason = RejectReason.OVER_CANDIDATE_LIMIT,
                message = "候选条数 ${candidates.size} 超上限 ${PolyphoneState.MAX_CANDIDATES}",
                rawEntry = entry,
                candidates = candidates.toList(),
                events = events.toList(),
            )
        }

        // 闸五：首字母逐条校验；任一非法整条拒绝，非法候选留痕。
        val invalid = candidates.filter { normalizeInitial(it.initial) == null }
        if (invalid.isNotEmpty()) {
            invalid.forEach { events += PolyphoneEvent.InvalidLetter(it) }
            return PolyphoneResult.Rejected(
                reason = RejectReason.INVALID_LETTER,
                message = "候选首字母归一后非单一 A–Z 字母：${invalid.joinToString { it.initial }}",
                rawEntry = entry,
                candidates = candidates.toList(),
                events = events.toList(),
            )
        }

        // 闸六：读音表裁决。表内无记录或读音清单为空 → 无表命中待定。
        val tableReadings = readingTable[normalizedEntry].orEmpty()
        if (tableReadings.isEmpty()) {
            events += PolyphoneEvent.TableMiss(normalizedEntry)
            return PolyphoneResult.Pending(
                entry = normalizedEntry,
                reason = PendingReason.TABLE_MISS,
                candidates = sortedCandidates(candidates),
                events = events.toList(),
            )
        }

        // 命中多值 → 拒绝（不猜其中之一）。
        if (tableReadings.size > 1) {
            events += PolyphoneEvent.MultiTableHit(normalizedEntry, tableReadings.toList())
            return PolyphoneResult.Rejected(
                reason = RejectReason.MULTI_TABLE_HITS,
                message = "读音表命中 ${tableReadings.size} 个读音，多值命中不猜",
                rawEntry = entry,
                candidates = candidates.toList(),
                events = events.toList(),
            )
        }

        // 唯一读音：按归一读音匹配候选；匹配不到唯一候选 → 无解待定。
        val soleReading = tableReadings.first()
        val matches = candidates.filter { normalizeReading(it.reading) == normalizeReading(soleReading) }
        if (matches.size != 1) {
            events += PolyphoneEvent.Unresolved(normalizedEntry, soleReading)
            return PolyphoneResult.Pending(
                entry = normalizedEntry,
                reason = PendingReason.UNRESOLVED,
                candidates = sortedCandidates(candidates),
                events = events.toList(),
            )
        }

        // 唯一命中 → 定首字母；首字母归一为大写，依据读音与来源取自命中候选。
        val hit = matches.first()
        val initial = normalizeInitial(hit.initial)!!
        events += PolyphoneEvent.Disambiguated(normalizedEntry, initial, hit.reading.trim())
        return PolyphoneResult.Disambiguated(
            entry = normalizedEntry,
            initial = initial,
            reading = hit.reading.trim(),
            source = hit.source,
            events = events.toList(),
        )
    }

    /**
     * 候选固定序：首字母大写升序 → 归一读音升序 → 来源升序；同键保首现序（稳定排序），
     * 不依赖 hash 序。
     */
    private fun sortedCandidates(candidates: List<InitialCandidate>): List<InitialCandidate> =
        candidates.sortedWith(
            compareBy(
                { normalizeInitial(it.initial) ?: it.initial.trim() },
                { normalizeReading(it.reading) },
                { it.source.trim() },
            ),
        )

    /**
     * 首字母归一：首尾裁空白、ASCII 简单小写折叠后必须恰一单字符且落在 a–z；
     * 合法返大写字母，否则返 `null` 交拒绝分支。确定性：不走区域性大小写规则。
     */
    private fun normalizeInitial(raw: String): String? {
        val folded = raw.trim().lowercase()
        if (folded.length != 1) return null
        val c = folded[0]
        return if (c in 'a'..'z') c.uppercaseChar().toString() else null
    }

    /**
     * 读音归一：首尾裁空白、ASCII 简单小写折叠；只用于相等比较，不改写候选原文。
     */
    private fun normalizeReading(raw: String): String = raw.trim().lowercase()
}
