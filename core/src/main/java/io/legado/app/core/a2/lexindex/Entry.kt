package io.legado.app.core.a2.lexindex

/**
 * 词条缺失标记：缺项以显式枚举留痕，禁止用空串或零值静默抹平，便于统计层区分「本来就没有」与「装载丢失」。
 */
enum class EntryFlag {

    /** 拼音缺失：词头仍可被汉字精确 / 前缀支路检索，只是不走拼音首字母支路。 */
    NO_PINYIN,

    /** 书证行号缺失：行号原值（≤0）保留备查，禁止回填一个看起来合法的正行号冒充锚点。 */
    NO_ANCHOR,
}

/**
 * 词典词条纯数据快照。
 *
 * 为什么不持有来源文档句柄：本层只服务检索命中后的摘要展示，跳转回源归上层锚点层；
 * 句柄一旦下沉内核，纯 JVM 复用就要连带拖入存储模型，依赖边界会反向漏穿。
 *
 * @param headword 词头（汉字词形；空白词头在入索引处判 invalid 跳过，不进本表）
 * @param pinyin 拼音，音节以空格分隔（如 "chun qiu"）；null 与空白串同判缺拼音
 * @param summary 释义摘要（截断后的短文本；长释义不进索引，避免桶内膨胀）
 * @param sourceLine 书证行号；≤0 记为无锚，原值保留留痕
 * @param weight 检索权重，越大越靠前；本层不规定取值区间，只按数值降序合并
 */
data class LexEntry(
    val headword: String,
    val pinyin: String?,
    val summary: String,
    val sourceLine: Int,
    val weight: Double,
) {

    /** 拼音是否可用：空白串与 null 同判缺失，堵住上游用空串冒充有拼音的口径漏洞。 */
    val hasPinyin: Boolean = !pinyin.isNullOrBlank()

    /** 书证锚点是否可用：只有正行号才算有效锚点，零与负数都不回源。 */
    val hasAnchor: Boolean = sourceLine > 0

    /** 本词条悬挂的缺失标记；无缺失为空集，供统计层逐项计数。 */
    val flags: Set<EntryFlag> = buildSet {
        if (!hasPinyin) add(EntryFlag.NO_PINYIN)
        if (!hasAnchor) add(EntryFlag.NO_ANCHOR)
    }

    /**
     * 拼音首字母串（小写音节首字母拼接）；无拼音返回 null。
     * 为什么按音节切分后取首字母：连写串无法区分音节，首字母会拼错，空格切分是词典拼音的既有口径。
     */
    val pinyinInitials: String? = pinyin?.takeIf { it.isNotBlank() }
        ?.trim()
        ?.split(Regex("\\s+"))
        ?.mapNotNull { it.firstOrNull()?.lowercaseChar()?.toString() }
        ?.joinToString("")
}
