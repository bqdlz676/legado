package io.legado.app.core.reading.notes

/**
 * 注疏条目五分类。枚举顺序即 `NoteLookup.counts` 的零填充口径；新增类目必须先扩本枚举，
 * 调用方按枚举名取数，不靠源表中文串在各处散落匹配。
 *
 * 为什么 kind 串映射收口在本件：源表 `type` 列是中文标签，未来上游改字只改这一处；
 * 未登记标签不归 null（避免上层空指针分支），回落 [GLOSS] 不丢条目，是否未知由索引层计留痕。
 */
enum class NoteKind(val label: String) {
    /** 训诂：词义训释（通释、随文释义）。 */
    GLOSS("训诂"),

    /** 名物：器物、动植物、典章制度等专名解诂。 */
    OBJECT("名物"),

    /** 地理：山川州郡、方位时次等地理类条目。 */
    GEOGRAPHY("地理"),

    /** 音注：反切、拼音、直音等读音标注。 */
    PHONETIC("音注"),

    /** 异文：原文与别本异体、讹误对校记录。 */
    VARIANT("异文");

    companion object {
        /** 源表 kind 串 → 枚举；未登记串回落 [GLOSS]（条目不丢），是否未知用 [isKnown] 判。 */
        fun fromSource(raw: String): NoteKind = if (isKnown(raw)) knownEntries.getValue(raw.trim()) else GLOSS

        /** 源表串是否落在五类内；空白与未登记标签均判否。 */
        fun isKnown(raw: String): Boolean = knownEntries.containsKey(raw.trim())

        private val knownEntries: Map<String, NoteKind> = NoteKind.entries.associateBy { it.label }
    }
}
