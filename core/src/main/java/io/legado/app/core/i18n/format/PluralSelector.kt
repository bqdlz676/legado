package io.legado.app.core.i18n.format

/**
 * 单复数形式选择件：按语种复数规则把数量映射到 one / few / many / zero / other 形式。
 *
 * 为什么独立成件：复数规则是语种屈折口径，与读数、短单位正交；纯 JVM 纯函数，
 * 规则表集中在本件，新增语种只扩 [categoryOf]。
 *
 * 口径：只有带复数屈折的语种（en/fr、ru/uk、ar）才区分 one/few/many/zero；
 * 中文 / 日文 / 韩文 / 泰文无屈折，恒落 OTHER。缺形式时按 zero→one→other 等优先级
 * 回退；全缺落 [PluralResult.MissingForms]；负数落 [PluralResult.InvalidCount]，不抛异常。
 */
object PluralSelector {

    /** 复数类别：与 CLDR 常见类别对齐；OTHER 为兜底类别。 */
    enum class Category { ONE, FEW, MANY, ZERO, OTHER }

    /** 形式表：各类别对应文案，未提供的类别传 null；调用方按语种填齐。 */
    data class PluralForms(
        val zero: String? = null,
        val one: String? = null,
        val few: String? = null,
        val many: String? = null,
        val other: String? = null,
    )

    /** 选择结论：Selected 命中形式；MissingForms 所需类别及优先回退形式全缺；InvalidCount 数量非法。 */
    sealed interface PluralResult {

        /** 选中态：[form] 上屏文案；[category] 命中类别。 */
        data class Selected(val form: String, val category: Category) : PluralResult

        /** 缺形式态：[reason] 留痕；[category] 首选类别。 */
        data class MissingForms(val reason: String, val category: Category) : PluralResult

        /** 非法数量态：[reason] 留痕；负数不在单复数口径内。 */
        data class InvalidCount(val reason: String) : PluralResult
    }

    /**
     * 选择入口：[count] 数量；[forms] 形式表；[localeTag] 语种标签。
     * 类别先由规则算出，再按类别在形式表内回退取值；全缺带回 MissingForms。
     */
    fun select(count: Long, forms: PluralForms, localeTag: String): PluralResult {
        if (count < 0L) {
            return PluralResult.InvalidCount("数量为负：$count，不在单复数口径内")
        }
        val category = categoryOf(count, localeTag.trim().lowercase())
        val form = when (category) {
            Category.ZERO -> forms.zero ?: forms.other
            Category.ONE -> forms.one ?: forms.other
            Category.FEW -> forms.few ?: forms.one ?: forms.other
            Category.MANY -> forms.many ?: forms.other
            Category.OTHER -> forms.other
        }
        if (form == null) {
            return PluralResult.MissingForms(
                reason = "语种 $localeTag 需要 ${category.name} 形式，但形式表全部缺失",
                category = category,
            )
        }
        return PluralResult.Selected(form = form, category = category)
    }

    /** 复数规则：主段（首个 `-` 前）匹配；未收录语种按 OTHER 收口，不猜屈折。 */
    private fun categoryOf(count: Long, tag: String): Category {
        val primary = tag.substringBefore('-')
        return when (primary) {
            "en", "fr" -> if (count == 1L) Category.ONE else Category.OTHER
            "zh", "ja", "ko", "th" -> Category.OTHER
            "ru", "uk" -> when {
                count % 10L == 1L && count % 100L != 11L -> Category.ONE
                count % 10L in 2L..4L && count % 100L !in 12L..14L -> Category.FEW
                else -> Category.MANY
            }
            "ar" -> when {
                count == 0L -> Category.ZERO
                count == 1L -> Category.ONE
                count == 2L -> Category.FEW
                count % 100L in 3L..10L -> Category.FEW
                else -> Category.MANY
            }
            else -> Category.OTHER
        }
    }
}
