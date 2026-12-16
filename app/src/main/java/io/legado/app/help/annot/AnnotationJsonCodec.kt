package io.legado.app.help.annot

import com.google.gson.Gson

/**
 * 注释条目 JSON 传输结构（与规格 §8 示例逐字段对齐）。
 *
 * 〔为什么可空默认值〕assets 老条目 / 手工补录可能缺 edition 或缺 range，
 * 解析层逐条兜底而不是整表崩；取不到合法区间的条目直接丢弃。
 */
internal data class AnnotationEntryDto(
    val range: List<Int>? = null,
    val text: String? = null,
    val edition: String? = null,
)

/**
 * 注释 JSON 解析纯函数层：不碰 Context / Assets，单测可直接喂字符串夹具。
 *
 * 文件口径（规格 §8 示例）：
 * ```json
 * {
 *   "隐公元年": [
 *     { "range": [0, 120], "edition": "杜预注", "text": "惠公，鲁惠公。元妃，嫡夫人也。" }
 *   ]
 * }
 * ```
 * 注文前缀（`【杜预注】…` / `杜预注：…`）在本层拆到 [ChapterAnnotation.edition]，条体内不留重复前缀。
 */
object AnnotationJsonCodec {

    private val gson by lazy { Gson() }

    /** 形如「【注本】」的前括号前缀。 */
    private val bracketPrefix = Regex("^【([^】]{2,10})】\\s*")

    /** 形如「杜预注：」「孔颖达疏:」的冒号前缀；注本名以注 / 疏 / 集解 / 集注 / 笺 / 传 收尾。 */
    private val colonPrefix = Regex("^([一-龥]{2,8}(?:注|疏|集解|集注|笺|传))[:：]\\s*")

    /**
     * 解析指定章节的注释表。文件缺失 / JSON 坏 / 章节名无条目 → 空列表，调用方按「无注」兜底。
     */
    fun parse(json: String?, chapterTitle: String): List<ChapterAnnotation> {
        if (json.isNullOrBlank() || chapterTitle.isBlank()) return emptyList()
        @Suppress("UNCHECKED_CAST")
        val root = runCatching {
            gson.fromJson(json, Map::class.java) as? Map<String, Any?>
        }.getOrNull() ?: return emptyList()
        val entries = root[chapterTitle.trim()] as? List<*> ?: return emptyList()
        return entries.mapNotNull { item ->
            val dto = runCatching {
                gson.fromJson(gson.toJson(item), AnnotationEntryDto::class.java)
            }.getOrNull() ?: return@mapNotNull null
            val range = dto.range ?: return@mapNotNull null
            val start = range.firstOrNull() ?: return@mapNotNull null
            val end = range.getOrNull(1) ?: return@mapNotNull null
            val rawText = dto.text?.trim().orEmpty()
            if (rawText.isEmpty() || end <= start) return@mapNotNull null
            val (edition, cleanText) = splitEdition(dto.edition, rawText)
            ChapterAnnotation(start = start, end = end, text = cleanText, edition = edition)
        }
    }

    /**
     * 拆注本名与注文：显式 edition 字段优先；否则从文首括号 / 冒号前缀提取。
     * 都拆不出时注本名回落 [ANNOTATION_GENERIC_EDITION]，原文整段保留不削。
     */
    internal fun splitEdition(rawEdition: String?, rawText: String): Pair<String, String> {
        val explicit = AnnotationEdition.normalize(rawEdition)
        var text = rawText
        var fromText: String? = null
        bracketPrefix.matchAt(text, 0)?.let { match ->
            fromText = match.groupValues[1]
            text = text.removeRange(match.range)
        }
        if (fromText == null) {
            colonPrefix.matchAt(text, 0)?.let { match ->
                fromText = match.groupValues[1]
                text = text.removeRange(match.range)
            }
        }
        val edition = if (explicit != ANNOTATION_GENERIC_EDITION) {
            explicit
        } else {
            AnnotationEdition.normalize(fromText)
        }
        return edition to text.trim()
    }
}
