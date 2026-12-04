package io.legado.app.core.person.disambiguate

/**
 * 正文出现人名时的上下文线索（纯 DTO；缺线索为 null，打分层对应判据留 0 分痕）。
 *
 * @param surface 正文出现的字面（名／字／别名）。
 * @param dynastyHint 上下文可判朝代（如本纪系年、注家题署）；缺省 null。
 * @param eraYear 正文纪年换算后的公元年；缺省 null。
 * @param cooccurIds 同书／同段共现的已知人物 id；缺省 null。
 * @param bookHint 出处书名；供上层留痕，打分不直接加权。
 * @param roleHint 可选身份词线索（如 宰相／太史令）；缺省 null 时身份判据不计分。
 */
data class QueryContext(
    val surface: String?,
    val dynastyHint: String?,
    val eraYear: Int?,
    val cooccurIds: List<String>?,
    val bookHint: String?,
    val roleHint: List<String>? = null,
) {
    /** 共现 id 归一为集合：去空白、去空串。 */
    val cooccurIdSet: Set<String>
        get() = cooccurIds.orEmpty().map { it.trim() }.filter { it.isNotEmpty() }.toSet()

    /** 身份词线索归一：去空白、去空串。 */
    val roleList: List<String>
        get() = roleHint.orEmpty().map { it.trim() }.filter { it.isNotEmpty() }
}
