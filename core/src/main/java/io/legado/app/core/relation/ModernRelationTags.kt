package io.legado.app.core.relation

/**
 * D15 现代文关系类型标签 · 纯 JVM 规则表（无平台依赖、不做句法依存分类）。
 *
 * 规格依据：`docs/问题清单.md:144` D15 ③「同段两名字间动词（爱/恨/杀/救/追/求婚/背叛/
 * 陷害/保护/照顾）→ 关系类型标签」；路线 §4.2 标签映射表——
 *  - 爱、求婚、追（追求语境）→ 爱慕/情缘，铜色细线（同现）；
 *  - 恨、杀、背叛、陷害 → 敌对，朱砂虚线；
 *  - 救、保护、照顾 → 庇护/亲近，铜色细线；
 *  - 追（追逐/追赶语境）一期无法消歧，归敌对弱标，存疑可降铜色（F-73 留二期口）。
 *
 * 边界：本件只按两名字之间的文本子串命中动词表打标，一段多动词先命中者占先；未命中返回
 * null，由装配层回落「同现」。不查 CBDB、不锚年号、不推断亲属 / 师承谱系（路线 §4.4）。
 */

/** 边线样式口径：铜色细线（亲近 / 同现）与朱砂虚线（敌对）两档。 */
enum class RelationStyle {
    /** 铜色细线：爱慕 / 情缘、庇护 / 亲近、普通同现。 */
    CO_PRESENT,

    /** 朱砂虚线：敌对 / 陷害 / 背叛类。 */
    ADVERSARY,
}

/** 一条命中的关系标签：中文标签 + 边线样式档位。 */
data class ModernRelationLabel(
    val label: String,
    val style: RelationStyle,
)

/** 动词 → 标签 / 样式规则表；多字词（求婚）排在单字词之前，避免「求」抢先截断。 */
private val RULES: List<Triple<String, String, RelationStyle>> = listOf(
    Triple("求婚", "爱慕/情缘", RelationStyle.CO_PRESENT),
    Triple("背叛", "敌对", RelationStyle.ADVERSARY),
    Triple("陷害", "敌对", RelationStyle.ADVERSARY),
    Triple("保护", "庇护/亲近", RelationStyle.CO_PRESENT),
    Triple("照顾", "庇护/亲近", RelationStyle.CO_PRESENT),
    Triple("爱", "爱慕/情缘", RelationStyle.CO_PRESENT),
    Triple("恨", "敌对", RelationStyle.ADVERSARY),
    Triple("杀", "敌对", RelationStyle.ADVERSARY),
    Triple("救", "庇护/亲近", RelationStyle.CO_PRESENT),
    // 「追」一词两语境（追求 vs 追赶）一期无法消歧，按路线 §4.2 归敌对弱标。
    Triple("追", "追赶/敌对", RelationStyle.ADVERSARY),
)

object ModernRelationTags {

    /** 区间截取上限：只看两名字之间紧邻的一小段，避免远处同动词误挂。 */
    private const val WINDOW_CHARS: Int = 8

    /**
     * 取两名字之间的文本子串，命中动词表即返回标签；未命中返回 null。
     *
     * @param between 两名字之间的原文子串（调用方按左右名字位截取）。
     */
    fun labelOf(between: String): ModernRelationLabel? {
        val window = between.take(WINDOW_CHARS)
        for ((verb, label, style) in RULES) {
            if (window.contains(verb)) {
                return ModernRelationLabel(label, style)
            }
        }
        return null
    }
}
