package io.legado.app.core.person.disambiguate

/**
 * 待消歧人物候选（纯 DTO，全字段可空；null = 该线索未提供，不按空字符串硬比）。
 *
 * 为什么全可空：候选来自多源交叉（person.txt 名/字/生卒/朝代/身份、别名表、关系表），
 * 任一源缺列都常见；打分层只在字段非空时启用对应判据，缺线索留痕而不是猜一个空值。
 *
 * @param id 稳定人物 id；未登记为 null。
 * @param name 本名列（person.txt 第一列）。
 * @param zi 字（person.txt 第二列）。
 * @param dynasty 朝代（宋／东汉…）。
 * @param birth 生年（公元纪年；未知 null）。
 * @param death 卒年（公元纪年；未知 null）。
 * @param roles 身份词表（如 天文家／宰执）；null 按空表处置。
 * @param aliases 别名表；null 按空表处置。
 */
data class PersonCandidate(
    val id: String?,
    val name: String?,
    val zi: String?,
    val dynasty: String?,
    val birth: Int?,
    val death: Int?,
    val roles: List<String>?,
    val aliases: List<String>?,
) {
    /** 身份词归一：null → 空表，去空白条目。 */
    val roleList: List<String>
        get() = roles.orEmpty().map { it.trim() }.filter { it.isNotEmpty() }

    /** 别名归一：null → 空表，去空白条目。 */
    val aliasList: List<String>
        get() = aliases.orEmpty().map { it.trim() }.filter { it.isNotEmpty() }
}
