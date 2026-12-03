package io.legado.app.core.text.match

import io.legado.app.core.lang.ScriptVariantMapper

/**
 * 词条装载与简繁折叠、去重（纯 JVM，只调 [ScriptVariantMapper] 公开 API，不改其源码）。
 *
 * 为什么需要这一层：TSV 台账里同一专名可能繁简并收、异体混排；直接按原词建 Trie 会把
 * 「國 / 国」当成两条。装载时统一折叠到简体正体再入键，命中口径前后一致。折叠只调公开
 * `map(...TRADITIONAL_TO_SIMPLIFIED)`，不传词级覆盖表，故逐字等长，原文与折叠文下标
 * 一一对应（长度漂移的边界处理见报告 §反例边界）。
 *
 * 〔去重口径〕键 = 折叠词形 + kind；同键只留首个 id，后续同键条目不静默丢弃，全部登记进
 * [conflicts] 交上层复核；kind 无法识别的条目同样进冲突清单并注明原因，不进有效词条集。
 */
object TermDictionary {

    /**
     * 词条类别；[priority] 越小裁决越优先（典故 > 人物 > 地名 > 名物 > 度量）。
     * [wire] 同时收中文台账名与英文别名，避免两套台账各写各的。
     */
    enum class TermKind(val wire: String, val alias: String, val priority: Int) {
        ALLUSION("典故", "allusion", 0),
        PERSON("人物", "person", 1),
        PLACE("地名", "place", 2),
        OBJECT("名物", "object", 3),
        MEASURE("度量", "measure", 4);

        companion object {
            fun fromWire(raw: String): TermKind? {
                val key = raw.trim()
                return entries.firstOrNull { it.wire == key || it.alias.equals(key, ignoreCase = true) }
            }
        }
    }

    /** 一条已落词典条目：[term] 保留原写法供回显，[folded] 是入 Trie 的规范形。 */
    data class ResolvedTerm(
        val termId: String,
        val term: String,
        val folded: String,
        val kind: TermKind,
    )

    /** 同键冲突：[retainedId] 留用，[discardedIds] 被压下；[reason] 记裁决依据。 */
    data class TermConflict(
        val foldedTerm: String,
        val kind: TermKind?,
        val retainedId: String,
        val discardedIds: List<String>,
        val reason: String,
    )

    /** 装载结果：[entries] 为有效词条（保序），[conflicts] 为去重与弃置留痕。 */
    data class Dictionary(
        val entries: List<ResolvedTerm>,
        val conflicts: List<TermConflict>,
        val maxTermLength: Int,
    )

    /**
     * 折叠入口：繁 → 简正体；空串 / 空白原样返回（映射器对空输入给 Unacceptable，这里兜底）。
     * 未传词级覆盖表，逐字映射等长，折叠文下标与原文对齐。
     */
    fun fold(raw: String): String {
        if (raw.isEmpty()) return raw
        val outcome = ScriptVariantMapper.map(
            source = raw,
            direction = ScriptVariantMapper.Direction.TRADITIONAL_TO_SIMPLIFIED,
        )
        return when (outcome) {
            is ScriptVariantMapper.MapResult.Converted -> outcome.text
            is ScriptVariantMapper.MapResult.PartialUnmapped -> outcome.text
            is ScriptVariantMapper.MapResult.AllUnmapped -> outcome.text
            is ScriptVariantMapper.MapResult.Unacceptable -> raw
        }
    }

    /** 解析整段 TSV 文本；行格式 `termId\tterm\tkind`，`#` 开头为注释行，空行跳过。 */
    fun parseTsv(text: String): Dictionary = parseTsv(text.lines())

    /** 按行列表装载；列数不足、kind 未识别都进 [TermConflict]，不抛异常。 */
    fun parseTsv(lines: List<String>): Dictionary {
        val entries = mutableListOf<ResolvedTerm>()
        val conflicts = mutableListOf<TermConflict>()
        val indexByKey = mutableMapOf<String, Int>()

        for (rawLine in lines) {
            val line = rawLine.trimEnd('\r')
            if (line.isBlank() || line.trimStart().startsWith("#")) continue
            val columns = line.split("\t")
            if (columns.size < 3) {
                conflicts.add(
                    TermConflict(
                        foldedTerm = line,
                        kind = null,
                        retainedId = "",
                        discardedIds = emptyList(),
                        reason = "列数不足 3（termId/term/kind），未入词典",
                    ),
                )
                continue
            }
            val termId = columns[0].trim()
            val term = columns[1].trim()
            val kind = TermKind.fromWire(columns[2])
            if (termId.isEmpty() || term.isEmpty()) {
                conflicts.add(
                    TermConflict(
                        foldedTerm = term,
                        kind = kind,
                        retainedId = "",
                        discardedIds = listOf(termId),
                        reason = "termId 或 term 为空，未入词典",
                    ),
                )
                continue
            }
            if (kind == null) {
                conflicts.add(
                    TermConflict(
                        foldedTerm = term,
                        kind = null,
                        retainedId = "",
                        discardedIds = listOf(termId),
                        reason = "kind「${columns[2].trim()}」未识别，未入词典",
                    ),
                )
                continue
            }

            val folded = fold(term)
            val key = folded + "\u0000" + kind.wire
            val existing = indexByKey[key]
            if (existing == null) {
                indexByKey[key] = entries.size
                entries.add(ResolvedTerm(termId, term, folded, kind))
            } else {
                val retained = entries[existing]
                val merged = conflicts.firstOrNull { it.foldedTerm == folded && it.kind == kind }
                if (merged == null) {
                    conflicts.add(
                        TermConflict(
                            foldedTerm = folded,
                            kind = kind,
                            retainedId = retained.termId,
                            discardedIds = listOf(termId),
                            reason = "同折叠词形同类别，仅保留首个 id",
                        ),
                    )
                } else {
                    conflicts.remove(merged)
                    conflicts.add(
                        merged.copy(discardedIds = merged.discardedIds + termId),
                    )
                }
            }
        }

        val maxLength = entries.maxOfOrNull { it.folded.length } ?: 0
        return Dictionary(entries, conflicts.toList(), maxLength)
    }
}
