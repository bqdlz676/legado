package io.legado.app.core.index

import io.legado.app.core.index.PinyinKeyState.FallbackReason
import io.legado.app.core.index.PinyinKeyState.PinyinKey
import io.legado.app.core.index.PinyinKeyState.PinyinKeyEvent
import io.legado.app.core.index.PinyinKeyState.PinyinKeyResult
import io.legado.app.core.index.PinyinKeyState.RejectReason

/**
 * 拼音全拼排序键纯函数内核（纯 JVM，零平台依赖，可纯 JVM 单测）。
 *
 * 为什么归 core：词条与转写表都是接线层注入的不可变入参；「词条空白 / 超长 / 音节数超上限 /
 * 转写表空 / 表键非单字符 / 命中占少数回退原字键 / 部分未命中仍出键 / 键超长回退 / 按键字典序
 * 比较」都是封闭规则判定。本件不查字典、不读时钟、不读写存储、不起线程，不 import
 * `android.*` / `androidx.*` / `io.legado.app.ui.*`（纯度闸
 * `data_scripts/check-core-purity.py` 机械判红）。
 *
 * 〔闸门顺序，固定不变〕
 * 1. 词条空白闸：归一后为空 → [PinyinKeyResult.Rejected]（[RejectReason.EMPTY_ENTRY]）。
 * 2. 词条超长闸：归一后长度超 [PinyinKeyState.MAX_ENTRY_LENGTH] → [RejectReason.ENTRY_TOO_LONG]。
 * 3. 转写表空闸：表为空 → [RejectReason.EMPTY_TABLE]。
 * 4. 表键校验闸：任一表键归一后非单字符 → [RejectReason.NON_SINGLE_CHAR_KEY]。
 * 5. 音节数闸：词条字数超 [PinyinKeyState.MAX_SYLLABLES] → [RejectReason.OVER_SYLLABLE_LIMIT]。
 * 6. 逐字转写闸：命中占少数（未命中槽位不少于命中槽位，含全未命中）→
 *    [PinyinKeyResult.Fallback]（[FallbackReason.MISSING_TRANSLITERATION]）；命中占多数时
 *    未命中槽位保留原字，仍出键并标回退标记。
 * 7. 键长闸：全拼键长度超 [PinyinKeyState.MAX_KEY_LENGTH] →
 *    [FallbackReason.KEY_TOO_LONG]，不截断。
 * 8. 否则已生成。
 *
 * 〔纯函数约束〕不就地改动入参表与入参词条；同输入两次调用结论逐字段一致（幂等）；
 * 不抛运行时异常，非法输入一律落封闭 [PinyinKeyResult] 分支；比较序只依赖键字典序，
 * 不依赖 hash 序、不依赖输入首现序之外的任何随机序。
 */
object PinyinKeyBuilder {

    /**
     * 对单个词条生成拼音全拼排序键，返回已生成 / 已回退 / 拒绝三态之一。
     *
     * @param entry 词条原文；归一（首尾裁空白）后为空、超长均拒绝。
     * @param table 接线层注入的转写表：单字符 → 无调拼音节；本件只读不改。表为空、表键非单字符均拒绝。
     * @return 封闭 [PinyinKeyResult]；已回退态必带原字键与原因码，拒绝态必带原因码与说明。
     */
    fun build(entry: String, table: Map<String, String>): PinyinKeyResult {
        val events = mutableListOf<PinyinKeyEvent>()
        val normalizedEntry = entry.trim()

        // 闸一：词条空白 → 拒绝。
        if (normalizedEntry.isEmpty()) {
            events += PinyinKeyEvent.EntryBlank(entry)
            return PinyinKeyResult.Rejected(
                reason = RejectReason.EMPTY_ENTRY,
                message = "词条为空，无任何可转写的词条身份",
                rawEntry = entry,
                events = events.toList(),
            )
        }

        // 闸二：词条超长 → 拒绝。
        if (normalizedEntry.length > PinyinKeyState.MAX_ENTRY_LENGTH) {
            events += PinyinKeyEvent.EntryTooLong(entry, normalizedEntry.length, PinyinKeyState.MAX_ENTRY_LENGTH)
            return PinyinKeyResult.Rejected(
                reason = RejectReason.ENTRY_TOO_LONG,
                message = "词条长度 ${normalizedEntry.length} 超上限 ${PinyinKeyState.MAX_ENTRY_LENGTH}",
                rawEntry = entry,
                events = events.toList(),
            )
        }

        // 闸三：转写表为空 → 拒绝。
        if (table.isEmpty()) {
            events += PinyinKeyEvent.TableEmpty
            return PinyinKeyResult.Rejected(
                reason = RejectReason.EMPTY_TABLE,
                message = "转写表为空，无单字读音可查",
                rawEntry = entry,
                events = events.toList(),
            )
        }

        // 闸四：表键逐条校验；任一非单字符整条拒绝，非法键留痕。
        val invalidKey = table.keys.firstOrNull { it.trim().length != 1 }
        if (invalidKey != null) {
            events += PinyinKeyEvent.NonSingleCharKey(invalidKey)
            return PinyinKeyResult.Rejected(
                reason = RejectReason.NON_SINGLE_CHAR_KEY,
                message = "转写表键非单字符：「$invalidKey」",
                rawEntry = entry,
                events = events.toList(),
            )
        }

        // 闸五：音节数超上限 → 拒绝（一字一音节，音节数等于词条字数）。
        val syllableCount = normalizedEntry.length
        if (syllableCount > PinyinKeyState.MAX_SYLLABLES) {
            events += PinyinKeyEvent.OverSyllableLimit(normalizedEntry, syllableCount, PinyinKeyState.MAX_SYLLABLES)
            return PinyinKeyResult.Rejected(
                reason = RejectReason.OVER_SYLLABLE_LIMIT,
                message = "音节数 $syllableCount 超上限 ${PinyinKeyState.MAX_SYLLABLES}",
                rawEntry = entry,
                events = events.toList(),
            )
        }

        // 逐字查表：命中取归一音节，未命中槽位保留原字并记录。
        val slots = mutableListOf<String>()
        val misses = mutableListOf<String>()
        normalizedEntry.forEach { ch ->
            val syllable = normalizeSyllable(table[ch.toString()])
            if (syllable == null) {
                misses += ch.toString()
                slots += ch.toString()
            } else {
                slots += syllable
            }
        }

        val hitCount = syllableCount - misses.size

        // 闸六：命中占少数（含全未命中）→ 整体退回原字键，不挑命中槽位拼半截键。
        if (misses.isNotEmpty() && hitCount <= misses.size) {
            events += PinyinKeyEvent.TransliterationMiss(normalizedEntry, misses.toList(), normalizedEntry)
            return PinyinKeyResult.Fallback(
                entry = normalizedEntry,
                rawKey = normalizedEntry,
                reason = FallbackReason.MISSING_TRANSLITERATION,
                events = events.toList(),
            )
        }

        val key = slots.joinToString(PinyinKeyState.SYLLABLE_SEPARATOR)
        val partialMiss = misses.isNotEmpty()

        // 闸七：键超长 → 不截断，退回原字键。
        if (key.length > PinyinKeyState.MAX_KEY_LENGTH) {
            events += PinyinKeyEvent.KeyTooLong(normalizedEntry, key.length, PinyinKeyState.MAX_KEY_LENGTH, normalizedEntry)
            return PinyinKeyResult.Fallback(
                entry = normalizedEntry,
                rawKey = normalizedEntry,
                reason = FallbackReason.KEY_TOO_LONG,
                events = events.toList(),
            )
        }

        // 已生成：部分未命中时回退标记为 true，未命中槽位在键内保留原字。
        events += PinyinKeyEvent.Generated(normalizedEntry, key, syllableCount, partialMiss)
        val model = PinyinKey(
            entry = normalizedEntry,
            key = key,
            syllableCount = syllableCount,
            fallback = partialMiss,
        )
        return PinyinKeyResult.Generated(model, events.toList())
    }

    /**
     * 排序键比较序：按有效键字典序升序（[String.compareTo]，确定性字符序，不依赖 hash 序）。
     * 已生成态用全拼键，已回退态用原字键；拒绝态按原始词条兜底——拒绝条目应由调用方先筛除，
     * 不进入正式排序集合。
     *
     * @return 负数 / 零 / 正数，分别对应 [a] 小于 / 等于 / 大于 [b]。
     */
    fun compare(a: PinyinKeyResult, b: PinyinKeyResult): Int =
        effectiveKey(a).compareTo(effectiveKey(b))

    /**
     * 取各态参与比较的有效键：已生成取全拼键，已回退取原字键，拒绝态取原始词条。
     */
    private fun effectiveKey(result: PinyinKeyResult): String = when (result) {
        is PinyinKeyResult.Generated -> result.keyModel.key
        is PinyinKeyResult.Fallback -> result.rawKey
        is PinyinKeyResult.Rejected -> result.rawEntry
    }

    /**
     * 音节归一：首尾裁空白、ASCII 简单小写折叠；归一后为空串视为未命中。
     * 确定性：不走区域性大小写规则，不改写表内音节原文之外的字符。
     */
    private fun normalizeSyllable(raw: String?): String? {
        if (raw == null) return null
        val folded = raw.trim().lowercase()
        return folded.ifEmpty { null }
    }
}
